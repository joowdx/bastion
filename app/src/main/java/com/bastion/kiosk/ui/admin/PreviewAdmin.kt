package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.config.KioskState
import com.bastion.kiosk.config.KnoxLicense
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.policy.KioskSwitch

/** Sample admin state for previews only (T060). */
internal object PreviewAdmin {
    val off = AdminUi(
        config = KioskConfig(mode = KioskMode.MULTI_APP, allowedPackages = listOf("com.shop.menu", "com.shop.pay")),
        state = KioskState(active = false),
        hasPin = true,
        knox = KnoxLicense(hasKey = false, status = KnoxStatus.NOT_ACTIVATED, lastError = null),
        knoxAvailable = true,
        deviceOwner = true,
        comboOn = true,
        selfPackage = "com.bastion.kiosk",
        update = UpdateUi(latestVersion = "9.9.0", latestNotes = "Faster start\nNew icon"),
        transferMessage = null,
        pendingImport = null,
        ownerMessage = null,
    )
    val on = off.copy(state = KioskState(active = true))
    val notOwner = off.copy(deviceOwner = false, hasPin = false)
    /** Mid-switch states (007 contracts/admin-ui.md); stop has already written active = false. */
    val starting = off.copy(switching = KioskSwitch.STARTING)
    val stopping = off.copy(switching = KioskSwitch.STOPPING)

    val actions = object : AdminActions {
        override fun change(transform: (KioskConfig) -> KioskConfig) = Unit
        override fun setPin(pin: String) = Unit
        override fun openAccessibility() = Unit
        override fun openSelfProvision() = Unit
        override fun start() = Unit
        override fun stop() = Unit
        override fun backToKiosk() = Unit
        override fun export() = Unit
        override fun import() = Unit
        override fun confirmImport() = Unit
        override fun cancelImport() = Unit
        override suspend fun verifyPin(pin: String) = PinGate.Result.Ok
        override fun checkUpdates() = Unit
        override fun install() = Unit
        override fun removeOwner() = Unit
        override fun activateKnox(key: String) = Unit
    }
}
