package com.bastion.kiosk.ui.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class LaunchableApp(val packageName: String, val label: String, val icon: ImageBitmap)

/** An app without its icon, which is loaded from [info]; null when the app isn't installed. */
data class AppEntry(val packageName: String, val label: String, val info: ActivityInfo?) {
    val installed get() = info != null
}

/** The launcher entry of each app, Bastion excluded. */
private fun launcherEntries(context: Context): List<ActivityInfo> {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return context.packageManager.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
        .map { it.activityInfo }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
}

/** Every app with a launcher entry, sorted by label; icons come later through [loadIcon]. */
fun loadLaunchableApps(context: Context): List<AppEntry> =
    launcherEntries(context)
        .map { AppEntry(it.packageName, it.loadLabel(context.packageManager).toString(), it) }
        .sortedBy { it.label.lowercase() }

/** The app's icon, [px] pixels square: the size it is shown at. */
fun loadIcon(context: Context, info: ActivityInfo, px: Int): ImageBitmap =
    info.loadIcon(context.packageManager).toBitmap(px, px).asImageBitmap()

/** Loads just the given packages, in the given order; missing ones are skipped. */
fun loadApps(context: Context, packages: List<String>, iconPx: Int): List<LaunchableApp> =
    inOrder(packages, launcherEntries(context)) { it.packageName }.map {
        LaunchableApp(it.packageName, it.loadLabel(context.packageManager).toString(), loadIcon(context, it, iconPx))
    }

/** The [apps] named in [packages], in that order, each once. Pure. */
internal fun <T> inOrder(packages: List<String>, apps: List<T>, packageName: (T) -> String): List<T> {
    val byPackage = apps.associateBy(packageName)
    return packages.distinct().mapNotNull { byPackage[it] }
}

/** What a grid of [packages] can show before it has loaded, or null for nothing. Pure. */
internal fun <T> startWith(packages: List<String>, last: List<T>, packageName: (T) -> String): List<T>? =
    inOrder(packages, last, packageName).ifEmpty { null }

/**
 * The picker's rows: the [selected] apps that aren't installed first, so they can be unticked, then
 * the [installed] ones. Pure.
 */
internal fun pickerRows(installed: List<AppEntry>, selected: List<String>, self: String): List<AppEntry> {
    val known = installed.mapTo(mutableSetOf(self)) { it.packageName }
    return selected.distinct().filter { it.isNotBlank() && it !in known }.map { AppEntry(it, it, null) } + installed
}

/** The grid's last loaded apps, shown at once after a rotation while the grid loads them again. */
object GridApps {
    @Volatile private var last: List<LaunchableApp> = emptyList()

    fun startWith(packages: List<String>): List<LaunchableApp>? = startWith(packages, last) { it.packageName }

    fun load(context: Context, packages: List<String>, iconPx: Int): List<LaunchableApp> =
        loadApps(context, packages, iconPx).also { last = it }
}

/**
 * App labels for the admin screens, read straight from the package manager (no icons, so it's
 * quick enough to do while composing) and kept until the app is updated. Showing the label on
 * the first frame avoids the package name flashing before the label (v0.6.0 feedback).
 */
object AppLabels {
    /** [source] is the APK's path, which every update changes. */
    private class Cached(val source: String?, val label: String)

    private val cache = java.util.concurrent.ConcurrentHashMap<String, Cached>()

    /** The app's label, or [packageName] itself if the app isn't installed. */
    fun get(context: Context, packageName: String): String {
        val pm = context.packageManager
        val info = try {
            pm.getApplicationInfo(packageName, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            return packageName // not cached: it may be installed later
        }
        cache[packageName]?.takeIf { it.source == info.sourceDir }?.let { return it.label }
        return pm.getApplicationLabel(info).toString().also { cache[packageName] = Cached(info.sourceDir, it) }
    }
}
