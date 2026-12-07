package com.bastion.kiosk.policy

/** The only door to device-owner policy (constitution IV; contracts/kiosk-policy.md). */
interface KioskPolicy {
    fun isDeviceOwner(): Boolean
    fun setLockTaskPackages(packages: List<String>)
    fun setLockTaskFeatures(flags: Int)
    fun setStatusBarDisabled(disabled: Boolean): Boolean
    fun setUserRestriction(key: String, enabled: Boolean)
    fun setCameraDisabled(disabled: Boolean)
    fun setStayOnWhilePluggedIn(enabled: Boolean)
    /**
     * [enabled] routes Home to Bastion. Otherwise Home goes to [launcher] (`pkg/activity`) if set,
     * or Bastion's rule is just removed.
     */
    fun setPersistentHome(enabled: Boolean, launcher: String?)
    /**
     * [granted] true grants every runtime permission [pkg] requests and locks it; false hands
     * them back to the user without revoking anything.
     */
    fun setAppPermissionsGranted(pkg: String, granted: Boolean)

    /**
     * Grants one runtime [permission] to [pkg] (009 research R3: Bastion's own notifications).
     * Narrower than [setAppPermissionsGranted]. Returns false if Android refused.
     */
    fun grantPermission(pkg: String, permission: String): Boolean

    /** True if [key] is currently set on this user (004 research R8: installs need it clear). */
    fun hasUserRestriction(key: String): Boolean

    /**
     * Gives up device owner (004 research R10). Android then drops every policy Bastion set.
     * Returns false if Android refused.
     */
    fun clearDeviceOwner(): Boolean

    /** Packages of the active device admins; 006 never quiets them (research R8). Read-only. */
    fun activeAdminPackages(): List<String>
}
