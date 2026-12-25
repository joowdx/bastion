package com.bastion.kiosk.update

import android.content.Context
import android.util.Log
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.config.orOnIoError
import com.bastion.kiosk.policy.KioskController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface CheckResult {
    data object UpToDate : CheckResult
    data class Available(val version: AppVersion) : CheckResult
    data class Failed(val message: String) : CheckResult
    /** Not allowed now (kiosk on, too soon), or dropped because kiosk started meanwhile. */
    data object Skipped : CheckResult
}

/** Admin-screen update flow states (004 data-model.md "Update flow states"). */
sealed interface InstallState {
    data class Downloading(val percent: Int) : InstallState
    data object Verifying : InstallState
    data object Installing : InstallState
    data class Failed(val message: String) : InstallState
}

/**
 * Checks for and installs releases. Every step asks [UpdatePolicy] first and re-reads the kiosk
 * state, so nothing touches the network or installs while kiosk is on (FR-009a).
 */
class UpdateManager(
    private val context: Context,
    private val store: KioskConfigStore,
    private val controller: KioskController,
    private val client: UpdateClient = HttpsUpdateClient(),
    private val installed: AppVersion? = AppVersion.installed(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private suspend fun kioskActive() = store.state().active

    /** True if an automatic check is due; callers then run [check] with auto = true. */
    suspend fun autoCheckDue(): Boolean =
        UpdatePolicy.mayAutoCheck(kioskActive(), now(), store.updateState().lastAutoCheck)

    /**
     * An automatic check records its start first and never reports errors (spec: automatic checks
     * fail silently). A manual check returns a result for the screen.
     */
    suspend fun check(auto: Boolean): CheckResult {
        if (auto) {
            if (!autoCheckDue()) return CheckResult.Skipped
            store.setLastAutoCheck(now())
        } else if (!UpdatePolicy.mayManualCheck(kioskActive())) {
            return CheckResult.Skipped
        }

        val feed = client.latest()
        // A result that arrives after kiosk started is dropped, never stored or shown.
        UpdatePolicy.deliver(feed, kioskActive()) ?: return CheckResult.Skipped

        val failure = when (feed) {
            is FeedResult.Ok -> null
            FeedResult.NoReleases -> "No releases published yet"
            FeedResult.RateLimited -> "GitHub is busy. Try again later."
            FeedResult.Unreachable -> "Couldn't reach GitHub. Check the connection."
        }
        if (failure != null) return if (auto) CheckResult.Skipped else CheckResult.Failed(failure)

        val release = ReleaseFeed.parse((feed as FeedResult.Ok).json)
        if (release == null) Log.w(TAG, "latest release is not installable; ignoring it")
        if (!auto) store.setUpdateError(null)
        return if (release != null && AppVersion.isNewer(release.version, installed)) {
            store.setLatestRelease(release.version.toString(), release.notes)
            CheckResult.Available(release.version)
        } else {
            store.setLatestRelease(null, null)
            CheckResult.UpToDate
        }
    }

    /**
     * Fetches the latest release again (its asset URLs are not stored), then downloads, verifies
     * and installs it. Returns true once the install session is committed; Android then replaces
     * Bastion. On failure the file is deleted and `update_last_error` set.
     */
    suspend fun install(onState: (InstallState) -> Unit): Boolean {
        val apk = UpdateInstaller.apkFile(context)
        val sum = UpdateInstaller.sumFile(context)
        fun fail(message: String): Boolean {
            apk.delete()
            sum.delete()
            onState(InstallState.Failed(message))
            return false
        }
        suspend fun failStored(message: String): Boolean {
            fail(message) // first: it frees the space that storing the message may need
            orOnIoError(Unit, TAG, "update error") { store.setUpdateError(message) }
            return false
        }

        if (kioskActive()) return fail(KIOSK_ON)
        onState(InstallState.Downloading(0))
        val release = when (val feed = client.latest()) {
            is FeedResult.Ok -> ReleaseFeed.parse(feed.json)
            else -> null
        } ?: return failStored("Couldn't get the release from GitHub. Try again.")
        if (!UpdatePolicy.mayInstall(kioskActive(), release.version, installed)) {
            store.setLatestRelease(null, null)
            return fail(if (kioskActive()) KIOSK_ON else "Bastion is already up to date.")
        }

        val expected = when (client.download(release.sha256Url, sum, MAX_SUM_BYTES)) {
            is DownloadResult.Ok -> withContext(Dispatchers.IO) { UpdateVerifier.expectedDigest(sum.readText()) }
            DownloadResult.NoSpace -> return failStored(NO_SPACE)
            else -> null
        } ?: return failStored(DOWNLOAD_FAILED)

        if (kioskActive()) return fail(KIOSK_ON)
        val actual = when (val r = client.download(release.apkUrl, apk, MAX_APK_BYTES) { onState(InstallState.Downloading(it)) }) {
            is DownloadResult.Ok -> r.sha256
            DownloadResult.TooLarge -> return failStored("The download is too large.")
            DownloadResult.NoSpace -> return failStored(NO_SPACE)
            DownloadResult.Failed -> return failStored(DOWNLOAD_FAILED)
        }

        onState(InstallState.Verifying)
        // Reading the certificates parses the whole package, too slow for the main thread.
        val verification = withContext(Dispatchers.IO) {
            UpdateVerifier.verify(UpdateVerifier.read(context, apk, expected, actual))
        }
        if (verification != Verification.Ok) return failStored(verification.message)

        if (kioskActive()) return fail(KIOSK_ON)
        onState(InstallState.Installing)
        orOnIoError(Unit, TAG, "update error") { store.setUpdateError(null) }
        if (!UpdateInstaller(context, store, controller).install(apk, release.version.toString())) {
            controller.reapply()
            return failStored("Android could not start the install. Try again.")
        }
        return true
    }

    private companion object {
        const val TAG = "UpdateManager"
        const val MAX_APK_BYTES = 50L * 1024 * 1024
        const val MAX_SUM_BYTES = 4L * 1024
        const val KIOSK_ON = "Stop kiosk mode before updating."
        const val NO_SPACE = "Not enough free space to download the update. Free up some space and try again."
        const val DOWNLOAD_FAILED = "The download failed. Check the connection and try again."
    }
}
