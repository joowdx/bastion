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
    fun setPersistentHome(enabled: Boolean)
    /**
     * [granted] true grants every runtime permission [pkg] requests and locks it; false hands
     * them back to the user without revoking anything.
     */
    fun setAppPermissionsGranted(pkg: String, granted: Boolean)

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
