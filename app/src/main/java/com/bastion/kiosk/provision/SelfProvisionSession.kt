package com.bastion.kiosk.provision

import android.content.Context
import com.bastion.kiosk.appcontrol.DataStoreRestrictionStore
import com.bastion.kiosk.appcontrol.GlobalSecureSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow

/**
 * One setup attempt, held for the life of the process (data-model.md `SelfProvisionSession`).
 *
 * 006 research R3 reverses 003 R6: the key is Bastion's one stored key ([StoredAdbKey]), made on
 * first use and kept after the attempt, so quiet and restore runs can connect unattended.
 * [close] only closes the connection.
 */
class SelfProvisionSession private constructor(context: Context, val mode: SetupMode) {

    val ports = AdbPortFinder(context)
    private val keys = StoredAdbKey(context)
    private val shell = LibAdbShell { keys.loadOrCreate() }
    val provisioner = SelfProvisioner(
        shell,
        mode = mode,
        settings = GlobalSecureSettings(context),
        records = DataStoreRestrictionStore(context),
    )
    val state: StateFlow<SetupState> get() = provisioner.state

    /** Work that should outlive an activity (connect, checks, dpm); cancelled by [close]. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun shutdown() {
        provisioner.close()
        scope.cancel()
    }

    companion object {
        @Volatile private var current: SelfProvisionSession? = null

        /**
         * The open session, or a new one if none is open, the last one has finished, or it runs
         * another [mode]. [mode] null keeps whatever is open (the pairing-code receiver).
         */
        @Synchronized
        fun open(context: Context, mode: SetupMode? = null): SelfProvisionSession {
            current?.let {
                if (!it.state.value.step.terminal && (mode == null || mode == it.mode)) return it else it.shutdown()
            }
            return SelfProvisionSession(context.applicationContext, mode ?: SetupMode.OWNER).also { current = it }
        }

        /** Closes the connection and removes the notification (FR-011). The stored key stays. */
        @Synchronized
        fun close(context: Context) {
            current?.shutdown()
            current = null
            PairingNotification.cancel(context)
        }
    }
}
