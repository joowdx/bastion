package com.bastion.kiosk

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import com.bastion.kiosk.appcontrol.AppControl
import com.bastion.kiosk.auth.PinAttempts
import com.bastion.kiosk.config.Appearance
import com.bastion.kiosk.ui.theme.AppearanceSync
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.config.orOnIoError
import com.bastion.kiosk.config.untilReadable
import com.bastion.kiosk.exit.AndroidExitNotifier
import com.bastion.kiosk.exit.ExitNotifier
import com.bastion.kiosk.knox.KnoxPolicy
import com.bastion.kiosk.knox.KnoxPolicyFactory
import com.bastion.kiosk.policy.DpmKioskPolicy
import com.bastion.kiosk.policy.KioskController
import com.bastion.kiosk.schedule.AlarmScheduler
import com.bastion.kiosk.schedule.AndroidAlarmScheduler
import com.bastion.kiosk.schedule.ControllerSwitcher
import com.bastion.kiosk.schedule.KioskSchedule
import com.bastion.kiosk.schedule.StoreScheduleStore
import com.bastion.kiosk.update.UpdateManager
import java.io.IOException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.bastion.kiosk.policy.VolumeLock

/** Manual wiring; no DI framework (constitution VI). */
class BastionApp : Application() {
    /**
     * A storage error ends the piece of work it happened in, not the process: Bastion is Home during
     * kiosk, so a crash there comes straight back. Everything else still crashes.
     */
    val storageErrors = CoroutineExceptionHandler { _, e ->
        if (e is IOException) Log.w(TAG, "storage", e) else throw e
    }

    /** Work that outlives a screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + storageErrors)
    val store by lazy { KioskConfigStore(this) }

    /** Shared by the PIN screen and the PIN dialogs, so wrong tries that weren't saved count in both. */
    val pinAttempts by lazy { PinAttempts(store::attempts, store::setAttempts) }
    val knox: KnoxPolicy by lazy { KnoxPolicyFactory.create(this) }
    val controller: KioskController by lazy {
        KioskController(
            this, store, DpmKioskPolicy(this), knox, Dispatchers.IO,
            appControl = { appControl }, exitNotifier = { exitNotifier }, schedule = { schedule },
        )
    }

    /** 009: the shade exit notification and the kiosk hours warning. */
    val exitNotifier: ExitNotifier by lazy { AndroidExitNotifier(this) }

    /** 009 kiosk hours (research R5, R7). */
    val alarms: AlarmScheduler by lazy { AndroidAlarmScheduler(this) }
    val schedule: KioskSchedule by lazy {
        KioskSchedule(StoreScheduleStore(store), ControllerSwitcher(controller, store), alarms, exitNotifier, Dispatchers.IO)
    }

    /** 006: quiet other apps and animations during kiosk (research R7). */
    val appControl: AppControl by lazy { AppControl(this, store, controller, scope) }
    val updates by lazy { UpdateManager(this, store, controller) }

    /** Bastion's appearance choice, shared by every screen's theme (data-model.md KioskConfig.appearance). */
    val appearance: StateFlow<Appearance> by lazy {
        store.config.untilReadable(TAG).map { it.appearance }.distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, Appearance.SYSTEM)
    }

    override fun onCreate() {
        super.onCreate()
        AppearanceSync.start(this)
        startAppControl()
        startKioskHours()
        startVolumeLock()
    }

    private val volumeLock by lazy { VolumeLock(this) }

    /** Lock volume holds the levels while kiosk runs, without muting (see [VolumeLock]). */
    private fun startVolumeLock() {
        scope.launch {
            combine(store.state, store.config) { state, config -> state.active && config.hardening.lockVolume }
                .untilReadable(TAG)
                .distinctUntilChanged()
                .collect { volumeLock.hold(it) }
        }
    }

    /**
     * 009 T035: reconcile whenever the kiosk hours change, including turning them off, which
     * clears the hold and any skipped start. The first value is dropped; the start of the process
     * has its own rule ([KioskController.onAppStart]), which leaves an undecided boot alone.
     */
    private fun startKioskHours() {
        scope.launch { controller.onAppStart() }
        scope.launch {
            store.config.untilReadable(TAG).map { it.kioskHours }.distinctUntilChanged().drop(1)
                .collect { schedule.reconcile() }
        }
    }

    /** What the scheduling collector watches (research R7). */
    private data class AppControlKey(
        val active: Boolean,
        val kioskPackages: List<String>,
        val quiet: Boolean,
        val noAnimations: Boolean,
    )

    /**
     * 006 T030. Kiosk start and stop never wait on app control: they write `active`, and this
     * collector schedules the Wi-Fi-gated job (FR-008, SC-002). Every way out ends in
     * `store.setActive(false)`, including `BastionAdminReceiver.onDisabled`, so it covers them all.
     */
    private fun startAppControl() {
        if (Build.VERSION.SDK_INT < 30) return // No Wireless debugging (plan Target Platform).
        scope.launch {
            appControl.debuggingOffIfOwed() // research R9: a crash or reboot mid-run
            if (restoreOwed() || store.state().active) appControl.schedule("app start")
        }
        scope.launch {
            var last: AppControlKey? = null
            combine(store.state, store.config) { state, config ->
                AppControlKey(state.active, config.cleanPackages(packageName), config.hardening.quietOtherApps, config.hardening.noAnimations)
            }.untilReadable(TAG).distinctUntilChanged().collect { key ->
                val before = last
                last = key
                if (before == null) return@collect
                if (key.quiet || before.quiet || restoreOwed()) appControl.schedule("state changed")
                if (key.active && !before.active && key.quiet) appControl.scheduleResweep() // spec SC-001
            }
        }
        // research R5: a re-sweep at every Wi-Fi reconnect during kiosk.
        val wifi = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        runCatching {
            getSystemService(ConnectivityManager::class.java).registerNetworkCallback(
                wifi,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        scope.launch {
                            appControl.onWifiConnected()
                            val config = store.config()
                            if (store.state().active && config.hardening.quietOtherApps) appControl.schedule("wifi")
                        }
                    }
                },
            )
        }
    }

    /** Whether apps are still restricted; unreadable counts as yes, and the run finds out. */
    private suspend fun restoreOwed(): Boolean =
        orOnIoError(true, TAG, "restrictions") { appControl.records.restricted().isNotEmpty() }

    companion object {
        private const val TAG = "Bastion.App"

        fun from(context: Context) = context.applicationContext as BastionApp
    }
}
