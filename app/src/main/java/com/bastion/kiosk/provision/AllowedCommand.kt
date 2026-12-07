package com.bastion.kiosk.provision

/**
 * The fixed shell commands Bastion may run (FR-007, 003 and 006 contracts/adb-commands.md).
 * Together with [com.bastion.kiosk.appcontrol.AppCommand] this is the whole list; see
 * [checkedShell].
 */
enum class AllowedCommand(override val shell: String, val readOnly: Boolean) : ShellCommand {
    ACCOUNTS("dumpsys account", true),
    USERS("pm list users", true),
    OWNERS("dpm list-owners", true),
    SET_OWNER("dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver", false),
    GRANT_EXIT_INFO("pm grant com.bastion.kiosk android.permission.DUMP", false),
    /** 006: lets Bastion toggle Wireless debugging and the animation scales (research R11). */
    GRANT_SECURE_SETTINGS("pm grant com.bastion.kiosk android.permission.WRITE_SECURE_SETTINGS", false),
    /** 006: running processes for quiet runs (research R5). */
    LIST_PROCESSES("ps -A -o NAME", true),
}
