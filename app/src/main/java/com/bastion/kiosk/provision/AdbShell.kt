package com.bastion.kiosk.provision

import com.bastion.kiosk.appcontrol.AppBatch
import com.bastion.kiosk.appcontrol.AppCommand
import java.io.IOException

/**
 * A command that may reach the device's shell (006 contracts/adb-commands.md). Only
 * [AllowedCommand] and [com.bastion.kiosk.appcontrol.AppCommand] count: Kotlin keeps sealed
 * subtypes in one package, so [checkedShell] enforces the list before any socket I/O instead.
 */
interface ShellCommand {
    val shell: String
}

/** A [ShellCommand] outside the reviewed list; thrown before anything is sent (constitution III). */
class RefusedCommand : IllegalArgumentException("Command is not on Bastion's command list")

/** The shell text of a reviewed command; anything else is refused. */
fun ShellCommand.checkedShell(): String = when (this) {
    is AllowedCommand -> shell
    is AppCommand -> shell
    else -> throw RefusedCommand()
}

/**
 * The seam between self-provisioning / app control logic and the adb client (data-model.md
 * `AdbShell`). There is deliberately no host parameter: the real implementation always talks to
 * 127.0.0.1 (research R4, FR-006).
 */
interface AdbShell {
    /** Pairs with the Wireless debugging pairing service on [port]. Throws [PairingRejected]. */
    suspend fun pair(port: Int, code: String)

    /**
     * Connects to the Wireless debugging connect service on [port]. Throws [Unauthorised] when
     * adbd doesn't accept the key, else [ConnectionLost].
     */
    suspend fun connect(port: Int)

    /** Runs [command] and returns its combined output. Throws [ConnectionLost]. */
    suspend fun run(command: ShellCommand): String

    /**
     * Runs [batch] as one shell stream and returns one result per command (006 research R6).
     * Throws [ConnectionLost] if the stream fails.
     */
    suspend fun runBatch(batch: AppBatch): List<Result<String>>

    /** Closes any open connection. Safe to call more than once. */
    fun close()
}

/** The pairing service refused the code (wrong or expired). */
class PairingRejected(cause: Throwable? = null) : IOException("Pairing code not accepted", cause)

/** No connection, or the connection dropped (Wi-Fi change, Wireless debugging off). */
class ConnectionLost(cause: Throwable? = null) : IOException("Connection to Wireless debugging lost", cause)

/** adbd no longer accepts Bastion's key (authorisations revoked); setup must be redone (006). */
class Unauthorised(cause: Throwable? = null) : IOException("Key not authorised", cause)
