package com.bastion.kiosk.ui.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class LaunchableApp(val packageName: String, val label: String, val icon: ImageBitmap)

/** Apps with a launcher entry, Bastion excluded, sorted by label. */
fun loadLaunchableApps(context: Context): List<LaunchableApp> {
    val pm = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
        .map { it.activityInfo }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .map { info ->
            LaunchableApp(
                packageName = info.packageName,
                label = info.loadLabel(pm).toString(),
                icon = info.loadIcon(pm).toBitmap(96, 96).asImageBitmap(),
            )
        }
        .sortedBy { it.label.lowercase() }
}

/** Loads just the given packages, in the given order; missing ones are skipped. */
fun loadApps(context: Context, packages: List<String>): List<LaunchableApp> {
    val all = loadLaunchableApps(context).associateBy { it.packageName }
    return packages.mapNotNull { all[it] }
}
