package com.bastion.kiosk.provision

import java.io.IOException

/**
 * The seam between self-provisioning logic and the adb client (data-model.md `AdbShell`).
 * There is deliberately no host parameter: the real implementation always talks to
 * 127.0.0.1 (research R4, FR-006).
 */
interface AdbShell {
    /** Pairs with the Wireless debugging pairing service on [port]. Throws [PairingRejected]. */
    suspend fun pair(port: Int, code: String)

    /** Connects to the Wireless debugging connect service on [port]. Throws [ConnectionLost]. */
    suspend fun connect(port: Int)

    /** Runs [command] and returns its combined output. Throws [ConnectionLost]. */
    suspend fun run(command: AllowedCommand): String

    /** Closes any open connection. Safe to call more than once. */
    fun close()
}

/** The pairing service refused the code (wrong or expired). */
class PairingRejected(cause: Throwable? = null) : IOException("Pairing code not accepted", cause)

/** No connection, or the connection dropped (Wi-Fi change, Wireless debugging off, key unknown). */
class ConnectionLost(cause: Throwable? = null) : IOException("Connection to Wireless debugging lost", cause)
