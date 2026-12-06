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
}
