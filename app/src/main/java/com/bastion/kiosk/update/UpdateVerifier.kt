package com.bastion.kiosk.update

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.util.Log
import java.io.File
import java.security.MessageDigest

/** Outcome of checking a download before install (004 data-model.md "Verification result"). */
sealed interface Verification {
    val message: String

    data object Ok : Verification { override val message = "" }
    data object ChecksumMismatch : Verification { override val message = "The download was damaged. Try again." }
    data object WrongPackage : Verification { override val message = "This file is not Bastion." }
    data object WrongSigner : Verification {
        override val message = "This package is not signed by the Bastion release key."
    }
    data class NotNewer(val installed: String, val offered: String) : Verification {
        override val message get() = "Version $offered is not newer than the installed $installed."
    }
}

/** Checks a downloaded package (research R7). The comparisons are pure; [read] is the adapter. */
object UpdateVerifier {
    private const val TAG = "UpdateVerifier"
    private val DIGEST = Regex("""^([0-9a-fA-F]{64})(\s|$)""")

    /**
     * Android 9, 10 and early builds of 13 collect an archive's certificates only when
     * GET_SIGNATURES is asked for; without it `signingInfo` is null and every update looks unsigned.
     * With both flags they fill `signingInfo`, the only field judged here: `signatures` holds just
     * the oldest certificate once the key has been rotated.
     */
    @Suppress("DEPRECATION")
    @SuppressLint("PackageManagerGetSignatures")
    internal const val ARCHIVE_FLAGS = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES

    data class Input(
        val expectedSha256: String,
        val actualSha256: String,
        val packageName: String?,
        val expectedPackage: String,
        val signers: Set<String>,
        val installedSigners: Set<String>,
        val versionCode: Long,
        val installedVersionCode: Long,
        val versionName: String,
        val installedVersionName: String,
    )

    fun verify(i: Input): Verification = when {
        !i.expectedSha256.equals(i.actualSha256, ignoreCase = true) -> Verification.ChecksumMismatch
        i.packageName != i.expectedPackage -> Verification.WrongPackage
        i.signers.isEmpty() || i.signers != i.installedSigners -> Verification.WrongSigner
        i.versionCode <= i.installedVersionCode -> Verification.NotNewer(i.installedVersionName, i.versionName)
        else -> Verification.Ok
    }

    /** The digest from a `sha256sum` line: its first 64 hex characters, lowercased. */
    fun expectedDigest(sha256File: String): String? =
        DIGEST.find(sha256File.trim())?.groupValues?.get(1)?.lowercase()

    /** Reads [apk] and the installed Bastion through PackageManager and builds the [Input]. */
    fun read(context: Context, apk: File, expectedSha256: String, actualSha256: String): Input {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(apk.path, ARCHIVE_FLAGS)
        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        if (archive == null) Log.w(TAG, "could not read the downloaded package")
        return Input(
            expectedSha256 = expectedSha256,
            actualSha256 = actualSha256,
            packageName = archive?.packageName,
            expectedPackage = context.packageName,
            signers = archive?.let(::signers).orEmpty(),
            installedSigners = signers(installed),
            versionCode = archive?.longVersionCode ?: -1,
            installedVersionCode = installed.longVersionCode,
            versionName = archive?.versionName ?: "?",
            installedVersionName = installed.versionName ?: "?",
        )
    }

    private fun signers(info: PackageInfo): Set<String> {
        val signing = info.signingInfo ?: return emptySet()
        val certs: Array<Signature> = (if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory)
            ?: return emptySet()
        // With key rotation the history ends in the current signer; compare current signers only.
        val current = if (signing.hasMultipleSigners()) certs.toList() else listOfNotNull(certs.lastOrNull())
        return current.map { sha256(it.toByteArray()) }.toSet()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
