package com.bastion.kiosk.provision

/** Result of `dpm set-device-owner` (contracts/adb-commands.md). */
sealed interface SetOwnerResult {
    data object Provisioned : SetOwnerResult
    /** Accounts block it; the caller re-reads account types with [AllowedCommand.ACCOUNTS]. */
    data object AccountsBlocked : SetOwnerResult
    data class Failed(val failure: SetupFailure) : SetOwnerResult
}

/**
 * Pure parsers for the output of [AllowedCommand]s (contracts/adb-commands.md). Account names
 * are never returned (data-model.md `SetupFailure.AccountsPresent.types`,
 * `SetupFailure.Unknown.systemMessage`).
 */
object DeviceChecks {
    private val accountsHeader = Regex("""^\s*Accounts: \d+\s*$""")
    private val accountLine = Regex("""^\s*Account \{.*?\btype=([^,}]+)\}""")
    private val ownerAdmin = Regex("""admin=([^/,\s]+)/""")
    private val nameValue = Regex("""\bname=[^,}]*""")

    /** Distinct account types across every user's `Accounts:` block; empty when none. */
    fun parseAccountTypes(output: String): List<String> {
        val types = linkedSetOf<String>()
        var inBlock = false
        for (line in output.lineSequence()) {
            if (accountsHeader.matches(line)) { inBlock = true; continue }
            if (!inBlock) continue
            val match = accountLine.find(line)
            if (match != null) types += match.groupValues[1].trim() else inBlock = false
        }
        return types.toList()
    }

    /** Number of users, including work profiles. */
    fun parseUserCount(output: String): Int = Regex("""UserInfo\{""").findAll(output).count()

    /** Package of the current device owner, or null if there is none (or the output is unknown). */
    fun parseDeviceOwner(output: String): String? =
        output.lineSequence().firstOrNull { "DeviceOwner" in it }?.let { ownerAdmin.find(it)?.groupValues?.get(1) }

    fun parseSetOwner(output: String): SetOwnerResult = when {
        "Success: Device owner set" in output -> SetOwnerResult.Provisioned
        "already some accounts" in output -> SetOwnerResult.AccountsBlocked
        "already several users" in output -> SetOwnerResult.Failed(SetupFailure.MultipleUsers(2))
        "device owner" in output && "is already set" in output ->
            SetOwnerResult.Failed(SetupFailure.OtherDeviceOwner(otherOwner(output)))
        else -> SetOwnerResult.Failed(SetupFailure.Unknown(systemMessage(output)))
    }

    /** Removes account names from any text shown to the admin. */
    fun redactNames(text: String): String = nameValue.replace(text, "name=…")

    /** The exception line from a failed shell command, names redacted; falls back to the whole output. */
    fun systemMessage(output: String): String {
        val line = output.lineSequence().map { it.trim() }
            .firstOrNull { it.contains("Exception:") || it.startsWith("Error") }
            ?: output.trim()
        return redactNames(line.ifEmpty { "No output" }).take(300)
    }

    private fun otherOwner(output: String): String? =
        Regex("""device owner \(ComponentInfo\{([^/}]+)/""").find(output)?.groupValues?.get(1)
}
