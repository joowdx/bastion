package com.bastion.kiosk.policy

/** Records the device state a real DPM would end up in, plus the call order. */
class FakeKioskPolicy(var deviceOwner: Boolean = true) : KioskPolicy {
    val calls = mutableListOf<String>()
    var allowlist = emptyList<String>()
    var features = 0
    var statusBar = false
    val restrictions = mutableSetOf<String>()
    var camera = false
    var stayOn = false
    var home = false
    var launcherHome: String? = null
    val grantedApps = mutableSetOf<String>()

    override fun isDeviceOwner() = deviceOwner
    override fun setLockTaskPackages(packages: List<String>) { calls += "packages"; allowlist = packages }
    override fun setLockTaskFeatures(flags: Int) { calls += "features"; features = flags }
    override fun setStatusBarDisabled(disabled: Boolean): Boolean { calls += "statusBar"; statusBar = disabled; return true }
    override fun setUserRestriction(key: String, enabled: Boolean) {
        calls += "restriction"
        if (enabled) restrictions += key else restrictions -= key
    }
    override fun setCameraDisabled(disabled: Boolean) { calls += "camera"; camera = disabled }
    override fun setStayOnWhilePluggedIn(enabled: Boolean) { calls += "stayOn"; stayOn = enabled }
    override fun setPersistentHome(enabled: Boolean, launcher: String?) {
        calls += "home"; home = enabled; launcherHome = launcher.takeUnless { enabled }
    }
    override fun setAppPermissionsGranted(pkg: String, granted: Boolean) {
        calls += "permissions"
        if (granted) grantedApps += pkg else grantedApps -= pkg
    }
    val grantedPermissions = mutableSetOf<Pair<String, String>>()
    override fun grantPermission(pkg: String, permission: String): Boolean {
        calls += "grant"
        grantedPermissions += pkg to permission
        return true
    }
    override fun hasUserRestriction(key: String) = key in restrictions
    override fun clearDeviceOwner(): Boolean { calls += "clearOwner"; deviceOwner = false; return true }
    var admins = listOf("com.bastion.kiosk")
    override fun activeAdminPackages() = admins
}
