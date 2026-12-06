package com.bastion.kiosk.provision

/**
 * The complete set of shell commands self-provisioning may run (FR-007,
 * contracts/adb-commands.md). [AdbShell.run] only accepts this type, so no other string can
 * reach the device's shell.
 */
enum class AllowedCommand(val shell: String, val readOnly: Boolean) {
    ACCOUNTS("dumpsys account", true),
    USERS("pm list users", true),
    OWNERS("dpm list-owners", true),
    SET_OWNER("dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver", false),
    GRANT_EXIT_INFO("pm grant com.bastion.kiosk android.permission.DUMP", false),
}
