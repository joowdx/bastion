package com.bastion.kiosk.provision

import android.content.Context
import android.content.Intent
import com.bastion.kiosk.R

/** Settings pages the Failed screen and Prepare checklist can open (FR-002, FR-008). */
enum class SettingsShortcut {
    Accounts, Wifi, Developer, Notifications, Settings;

    fun intent(context: Context): Intent = when (this) {
        Accounts -> Intent(android.provider.Settings.ACTION_SYNC_SETTINGS)
        Wifi -> Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
        Developer -> Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        Notifications -> Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
        Settings -> Intent(android.provider.Settings.ACTION_SETTINGS)
    }
}

/** Plain-language text for one [SetupFailure] (data-model.md `SetupFailure`, SC-003). */
data class FailureText(val title: String, val body: String, val shortcut: SettingsShortcut?)

fun SetupFailure.text(context: Context): FailureText {
    fun t(title: Int, body: String, shortcut: SettingsShortcut?) = FailureText(context.getString(title), body, shortcut)
    return when (this) {
        is SetupFailure.AccountsPresent -> t(
            R.string.setup_fail_accounts_title,
            context.getString(R.string.setup_fail_accounts_body, types.joinToString(", ")),
            SettingsShortcut.Accounts,
        )
        is SetupFailure.MultipleUsers ->
            t(R.string.setup_fail_users_title, context.getString(R.string.setup_fail_users_body), SettingsShortcut.Settings)
        is SetupFailure.OtherDeviceOwner -> t(
            R.string.setup_fail_owner_title,
            context.getString(R.string.setup_fail_owner_body, pkg ?: context.getString(R.string.setup_fail_owner_unknown)),
            null,
        )
        SetupFailure.NoWifi ->
            t(R.string.setup_fail_wifi_title, context.getString(R.string.setup_fail_wifi_body), SettingsShortcut.Wifi)
        SetupFailure.PairingServiceNotFound ->
            t(R.string.setup_fail_pairing_title, context.getString(R.string.setup_fail_pairing_body), SettingsShortcut.Developer)
        SetupFailure.WrongCode ->
            t(R.string.setup_fail_code_title, context.getString(R.string.setup_fail_code_body), null)
        SetupFailure.WirelessDebuggingOff ->
            t(R.string.setup_fail_adb_off_title, context.getString(R.string.setup_fail_adb_off_body), SettingsShortcut.Developer)
        SetupFailure.ConnectionLost ->
            t(R.string.setup_fail_lost_title, context.getString(R.string.setup_fail_lost_body), SettingsShortcut.Developer)
        SetupFailure.NotificationsDenied -> t(
            R.string.setup_fail_notifications_title,
            context.getString(R.string.setup_fail_notifications_body),
            SettingsShortcut.Notifications,
        )
        SetupFailure.GrantFailed ->
            t(R.string.setup_fail_grant_title, context.getString(R.string.setup_fail_grant_body), SettingsShortcut.Developer)
        is SetupFailure.Unknown ->
            t(R.string.setup_fail_unknown_title, context.getString(R.string.setup_fail_unknown_body, systemMessage), null)
    }
}
