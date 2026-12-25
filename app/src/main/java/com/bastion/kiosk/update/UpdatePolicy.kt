package com.bastion.kiosk.update

/**
 * When Bastion may touch the network or install anything (004 data-model.md "UpdatePolicy
 * decisions", research R6). Pure, so every kiosk-on guarantee (FR-009a) is tested in one place.
 */
object UpdatePolicy {
    const val AUTO_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    /** Automatic check on admin-screen resume: kiosk off and 24 h since the last attempt. */
    fun mayAutoCheck(kioskActive: Boolean, now: Long, lastAutoCheck: Long): Boolean {
        if (kioskActive) return false
        if (now < lastAutoCheck) return true // clock set back: don't wait for it to catch up
        return now - lastAutoCheck >= AUTO_CHECK_INTERVAL_MS
    }

    fun mayManualCheck(kioskActive: Boolean): Boolean = !kioskActive

    /** Install only with kiosk off, and only something newer than what runs now (FR-010). */
    fun mayInstall(kioskActive: Boolean, offered: AppVersion, installed: AppVersion?): Boolean =
        !kioskActive && AppVersion.isNewer(offered, installed)

    /**
     * Room for a download of [downloadBytes] and the second copy the install session keeps. A
     * negative size means the server sent none, so there is nothing to check.
     */
    fun hasSpace(downloadBytes: Long, freeBytes: Long): Boolean =
        downloadBytes < 0 || freeBytes >= downloadBytes * 2

    fun mayRemoveOwner(kioskActive: Boolean): Boolean = !kioskActive

    /** A result that arrives after kiosk started is dropped, never stored or shown. */
    fun <T> deliver(result: T, kioskActiveNow: Boolean): T? = if (kioskActiveNow) null else result
}
