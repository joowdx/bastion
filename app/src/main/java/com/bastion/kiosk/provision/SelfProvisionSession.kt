package com.bastion.kiosk.provision

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow

/**
 * One setup attempt, held for the life of the process (data-model.md `SelfProvisionSession`).
 * Its key pair is generated on first use and lives only in memory (research R6); [close]
 * drops it, so the next [open] needs a fresh pairing code (SC-005).
 */
class SelfProvisionSession private constructor(context: Context) {

    val ports = AdbPortFinder(context)
    private val shell = LibAdbShell { AdbKeys.generate() }
    val provisioner = SelfProvisioner(shell)
    val state: StateFlow<SetupState> get() = provisioner.state

    /** Work that should outlive an activity (connect, checks, dpm); cancelled by [close]. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun shutdown() {
        provisioner.close()
        scope.cancel()
    }

    companion object {
        @Volatile private var current: SelfProvisionSession? = null

        /** The open session, or a new one if none is open or the last one has finished. */
        @Synchronized
        fun open(context: Context): SelfProvisionSession {
            current?.let { if (!it.state.value.step.terminal) return it else it.shutdown() }
            return SelfProvisionSession(context.applicationContext).also { current = it }
        }

        /** Closes the connection, forgets the key and removes the notification (FR-011). */
        @Synchronized
        fun close(context: Context) {
            current?.shutdown()
            current = null
            PairingNotification.cancel(context)
        }
    }
}
