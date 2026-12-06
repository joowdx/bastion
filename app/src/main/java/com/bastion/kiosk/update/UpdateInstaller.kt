package com.bastion.kiosk.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.UserManager
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.policy.KioskController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Installs a verified Bastion package as device owner, with no user prompt (004 research R8).
 * Android replaces Bastion on success; [UpdateInstallReceiver] handles failures.
 */
class UpdateInstaller(
    private val context: Context,
    private val store: KioskConfigStore,
    private val controller: KioskController,
) {
    /** Commits the session; returns false if it could not be started. */
    suspend fun install(apk: File, version: String): Boolean = withContext(Dispatchers.IO) {
        // DISALLOW_INSTALL_APPS blocks device owners too. Kiosk is off here, so the planner should
        // already have lifted it; if not, lift it for this session (reapply restores it).
        if (controller.hasUserRestriction(UserManager.DISALLOW_INSTALL_APPS)) {
            controller.setUserRestriction(UserManager.DISALLOW_INSTALL_APPS, false)
        }

        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = try {
            installer.createSession(params)
        } catch (_: Exception) {
            return@withContext false
        }
        try {
            installer.openSession(id).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("bastion.apk", 0, apk.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                store.setPendingUpdate(version)
                session.commit(statusReceiver().intentSender)
            }
            true
        } catch (_: Exception) {
            runCatching { installer.abandonSession(id) }
            store.setPendingUpdate(null)
            false
        }
    }

    private fun statusReceiver(): PendingIntent {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
    }

    companion object {
        fun apkFile(context: Context) = File(context.cacheDir, "update/bastion.apk")
        fun sumFile(context: Context) = File(context.cacheDir, "update/bastion.apk.sha256")
    }
}
