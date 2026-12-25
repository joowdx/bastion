package com.bastion.kiosk.config

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.boot.AppStart
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.schedule.KioskHours
import com.bastion.kiosk.schedule.ScheduleHold
import com.bastion.kiosk.schedule.ScheduleState
import com.bastion.kiosk.schedule.SkippedStart
import java.io.IOException
import java.time.DayOfWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * A damaged file becomes an empty one: no settings, no PIN, kiosk off. Otherwise every read throws
 * and neither the PIN nor recovery works (001 research R10). `KioskController.onAppStart` lifts the
 * policies that were on.
 */
internal val emptyWhenDamaged = ReplaceFileCorruptionHandler { emptyPreferences() }

private val Context.dataStore: DataStore<Preferences> by
    preferencesDataStore(name = "bastion", corruptionHandler = emptyWhenDamaged)

/** All Bastion data in one Preferences DataStore (data-model.md). */
class KioskConfigStore internal constructor(private val ds: DataStore<Preferences>) {
    constructor(context: Context) : this(context.dataStore)

    /** When kiosk was turned off, if that couldn't be written; null once a later write works. */
    private val unsavedOff = MutableStateFlow<Long?>(null)

    /** The hold of a manual switch, or its end, if that couldn't be written; null once a later write works. */
    private val unsavedHold = MutableStateFlow<UnsavedHold?>(null)
    private class UnsavedHold(val hold: ScheduleHold?)

    val config: Flow<KioskConfig> = ds.data.map { it.toConfig() }
    val state: Flow<KioskState> = combine(ds.data, unsavedOff) { p, off ->
        p.toState().let { if (off == null) it else it.copy(active = false, changedAt = off) }
    }
    val knoxLicense: Flow<KnoxLicense> = ds.data.map { it.toKnox() }
    val hasPin: Flow<Boolean> = ds.data.map { it[K.PIN_HASH] != null }
    val updateState: Flow<UpdateState> = ds.data.map { it.toUpdateState() }
    /** 009 kiosk hours hold and skipped start; never part of [exportBundle] (FR-022). */
    val scheduleState: Flow<ScheduleState> = combine(ds.data, unsavedHold) { p, unsaved ->
        p.toScheduleState().let { if (unsaved == null) it else it.copy(hold = unsaved.hold) }
    }

    suspend fun config(): KioskConfig = config.first()
    suspend fun state(): KioskState = state.first()

    suspend fun updateConfig(transform: (KioskConfig) -> KioskConfig) {
        ds.edit { p -> p.putConfig(transform(p.toConfig())) }
    }

    /**
     * Awaited before any policy change so "restore previous" sees the last state (FR-011). Returns
     * whether kiosk may go to [active]; a write that fails, as on full storage, never throws.
     *
     * Off is always accepted: if it can't be saved, [state] says off from memory, so nothing locks
     * the device again while Bastion's process lives. On is refused unless the file already says on,
     * as at boot: after a restart nothing would know that kiosk was running.
     */
    suspend fun setActive(active: Boolean, now: Long = System.currentTimeMillis()): Boolean {
        if (writeActive(active, now) || writeActive(active, now) || savedActive() == active) {
            unsavedOff.value = null
            return true
        }
        if (!active) unsavedOff.value = now
        return !active
    }

    private suspend fun writeActive(active: Boolean, now: Long): Boolean = try {
        ds.edit {
            it[K.ACTIVE] = active
            it[K.CHANGED_AT] = now
        }
        true
    } catch (e: IOException) {
        Log.w(TAG, "active=$active not saved", e)
        false
    }

    /** What the file says, or null when it can't be read. */
    private suspend fun savedActive(): Boolean? = try {
        ds.data.first().toState().active
    } catch (e: IOException) {
        Log.w(TAG, "state not readable", e)
        null
    }

    suspend fun setPreviousLauncher(component: String?) {
        ds.edit { if (component == null) it.remove(K.PREV_LAUNCHER) else it[K.PREV_LAUNCHER] = component }
    }

    /** The last boot whose decision was made, or [AppStart.NEVER]. */
    suspend fun handledBootCount(): Int = ds.data.first()[K.HANDLED_BOOT] ?: AppStart.NEVER
    suspend fun setHandledBootCount(count: Int) { ds.edit { it[K.HANDLED_BOOT] = count } }

    /** Apps whose permissions a kiosk plan granted and hasn't released yet; never exported. */
    suspend fun grantedApps(): Set<String> = ds.data.first()[K.GRANTED_APPS].orEmpty()
    suspend fun setGrantedApps(apps: Set<String>) { ds.edit { it[K.GRANTED_APPS] = apps } }

    // --- Admin credential (data-model.md AdminCredential) ---

    suspend fun setPin(pin: String) {
        require(PinGate.isValidPin(pin))
        val h = withContext(Dispatchers.Default) { PinHasher.hash(pin) } // slow on purpose
        ds.edit {
            it[K.PIN_HASH] = h.hash
            it[K.PIN_SALT] = h.salt
            it[K.FAILED] = 0
            it[K.LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun clearPin() {
        ds.edit {
            it.remove(K.PIN_HASH); it.remove(K.PIN_SALT)
            it[K.FAILED] = 0; it[K.LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun pinHash(): PinHasher.Hashed? {
        val p = ds.data.first()
        val hash = p[K.PIN_HASH] ?: return null
        val salt = p[K.PIN_SALT] ?: return null
        return PinHasher.Hashed(hash, salt)
    }

    suspend fun attempts(): PinGate.Attempts {
        val p = ds.data.first()
        return PinGate.Attempts(p[K.FAILED] ?: 0, p[K.LOCKOUT_UNTIL] ?: 0L)
    }

    suspend fun setAttempts(a: PinGate.Attempts) {
        ds.edit { it[K.FAILED] = a.failed; it[K.LOCKOUT_UNTIL] = a.lockoutUntil }
    }

    // --- Export / import (002 data-model.md ConfigBundle) ---

    suspend fun exportBundle(): ConfigBundle = ConfigBundle(config(), pinHash())

    /**
     * Replaces every kiosk setting and, when [pin] is given, the admin PIN in one edit so a
     * failed write leaves nothing half-imported (002 FR-007, FR-010, research R5).
     */
    suspend fun importConfig(config: KioskConfig, pin: PinHasher.Hashed?) {
        ds.edit { p ->
            p.putConfig(config)
            if (pin != null) {
                p[K.PIN_HASH] = pin.hash
                p[K.PIN_SALT] = pin.salt
                p[K.FAILED] = 0
                p[K.LOCKOUT_UNTIL] = 0L
            }
        }
    }

    // --- Updates (004 data-model.md UpdateState; never exported) ---

    suspend fun updateState(): UpdateState = updateState.first()

    suspend fun setLastAutoCheck(now: Long) { ds.edit { it[K.U_LAST_AUTO] = now } }

    /** Stores the newest release seen, or clears it with null. */
    suspend fun setLatestRelease(version: String?, notes: String?) {
        ds.edit {
            if (version == null) { it.remove(K.U_LATEST); it.remove(K.U_NOTES); return@edit }
            it[K.U_LATEST] = version
            it[K.U_NOTES] = notes ?: ""
        }
    }

    suspend fun setPendingUpdate(version: String?) {
        ds.edit { if (version == null) it.remove(K.U_PENDING) else it[K.U_PENDING] = version }
    }

    suspend fun setUpdateError(message: String?) {
        ds.edit { if (message == null) it.remove(K.U_ERROR) else it[K.U_ERROR] = message }
    }

    private fun Preferences.toUpdateState() = UpdateState(
        lastAutoCheck = this[K.U_LAST_AUTO] ?: 0L,
        latestVersion = this[K.U_LATEST],
        latestNotes = this[K.U_NOTES],
        pendingTo = this[K.U_PENDING],
        lastError = this[K.U_ERROR],
    )

    // --- Kiosk hours (009 data-model.md ScheduleState; never exported) ---

    suspend fun scheduleState(): ScheduleState = scheduleState.first()

    /**
     * A failed write never throws: [scheduleState] then has the hold from memory, so kiosk hours
     * don't undo a manual switch while Bastion's process lives.
     */
    suspend fun setScheduleHold(hold: ScheduleHold?) {
        unsavedHold.value = try {
            ds.edit {
                if (hold == null) {
                    it.remove(K.S_HOLD_ACTIVE); it.remove(K.S_HOLD_UNTIL)
                } else {
                    it[K.S_HOLD_ACTIVE] = hold.active
                    it[K.S_HOLD_UNTIL] = hold.until
                }
            }
            null
        } catch (e: IOException) {
            Log.w(TAG, "hold not saved", e)
            UnsavedHold(hold)
        }
    }

    suspend fun setSkippedStart(skipped: SkippedStart?) {
        ds.edit {
            if (skipped == null) {
                it.remove(K.S_SKIPPED_AT); it.remove(K.S_SKIPPED_PROBLEMS)
            } else {
                it[K.S_SKIPPED_AT] = skipped.at
                it[K.S_SKIPPED_PROBLEMS] = skipped.problems.joinToString(",") { p -> p.name }
            }
        }
    }

    private fun Preferences.toScheduleState(): ScheduleState {
        val holdActive = this[K.S_HOLD_ACTIVE]
        val holdUntil = this[K.S_HOLD_UNTIL]
        val skippedAt = this[K.S_SKIPPED_AT]
        return ScheduleState(
            hold = if (holdActive != null && holdUntil != null) ScheduleHold(holdActive, holdUntil) else null,
            skipped = skippedAt?.let { at ->
                // Names no longer in StartProblem (a renamed problem) are dropped.
                val problems = this[K.S_SKIPPED_PROBLEMS].orEmpty().split(',')
                    .mapNotNull { n -> StartProblem.entries.firstOrNull { it.name == n } }
                SkippedStart(at, problems)
            },
        )
    }

    // --- Knox license (data-model.md KnoxLicense) ---

    suspend fun setKnoxLicense(key: String?, status: KnoxStatus, error: String? = null) {
        ds.edit {
            if (key != null) it[K.KNOX_KEY] = key
            it[K.KNOX_STATUS] = status.name
            if (error == null) it.remove(K.KNOX_ERROR) else it[K.KNOX_ERROR] = error
        }
    }

    private fun Preferences.toConfig() = KioskConfig(
        mode = enumOr(this[K.MODE], KioskMode.SINGLE_APP),
        allowedPackages = this[K.APPS]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
        fullScreen = this[K.FULL_SCREEN] ?: true,
        statusBar = this[K.STATUS_BAR] ?: false,
        bootBehavior = enumOr(this[K.BOOT], BootBehavior.RESTORE_PREVIOUS),
        hardening = Hardening(
            blockSafeBoot = this[K.H_SAFE_BOOT] ?: true,
            blockFactoryReset = this[K.H_FACTORY_RESET] ?: true,
            keepScreenOn = this[K.H_SCREEN_ON] ?: true,
            lockVolume = this[K.H_VOLUME] ?: false,
            blockUsbTransfer = this[K.H_USB] ?: false,
            blockAppInstalls = this[K.H_INSTALLS] ?: false,
            disableCamera = this[K.H_CAMERA] ?: false,
            blockWifiBluetoothChanges = this[K.H_WIFI_BT] ?: false,
            grantAppPermissions = this[K.H_GRANT_PERMS] ?: false,
            quietOtherApps = this[K.H_QUIET_OTHER_APPS] ?: false,
            noAnimations = this[K.H_NO_ANIMATIONS] ?: false,
        ),
        knox = KnoxOptions(
            hideSystemBars = this[K.X_BARS] ?: true,
            blockMultiWindow = this[K.X_MULTI] ?: true,
            blockEdgeAndTaskManager = this[K.X_EDGE] ?: true,
            blockPowerOff = this[K.X_POWER] ?: false,
        ),
        appearance = enumOr(this[K.APPEARANCE], Appearance.SYSTEM),
        shadeExit = this[K.SHADE_EXIT] ?: false,
        kioskHours = toKioskHours(),
    )

    /** Falls back to the defaults if the stored schedule is somehow invalid (data-model.md). */
    private fun Preferences.toKioskHours(): KioskHours {
        val d = KioskHours()
        val days = this[K.HOURS_DAYS]?.split(',')
            ?.mapNotNull { n -> DayOfWeek.entries.firstOrNull { it.name == n } }?.toSet()
        val hours = KioskHours(
            enabled = this[K.HOURS_ON] ?: d.enabled,
            start = this[K.HOURS_START] ?: d.start,
            end = this[K.HOURS_END] ?: d.end,
            days = days ?: d.days,
        )
        return if (hours.isValid()) hours else d.copy(enabled = false)
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.putConfig(c: KioskConfig) {
        this[K.MODE] = c.mode.name
        this[K.APPS] = c.allowedPackages.joinToString("\n")
        this[K.FULL_SCREEN] = c.fullScreen
        this[K.STATUS_BAR] = c.statusBar
        this[K.BOOT] = c.bootBehavior.name
        this[K.APPEARANCE] = c.appearance.name
        this[K.SHADE_EXIT] = c.shadeExit
        this[K.HOURS_ON] = c.kioskHours.enabled
        this[K.HOURS_START] = c.kioskHours.start
        this[K.HOURS_END] = c.kioskHours.end
        this[K.HOURS_DAYS] = c.kioskHours.days.sorted().joinToString(",") { it.name }
        with(c.hardening) {
            this@putConfig[K.H_SAFE_BOOT] = blockSafeBoot
            this@putConfig[K.H_FACTORY_RESET] = blockFactoryReset
            this@putConfig[K.H_SCREEN_ON] = keepScreenOn
            this@putConfig[K.H_VOLUME] = lockVolume
            this@putConfig[K.H_USB] = blockUsbTransfer
            this@putConfig[K.H_INSTALLS] = blockAppInstalls
            this@putConfig[K.H_CAMERA] = disableCamera
            this@putConfig[K.H_WIFI_BT] = blockWifiBluetoothChanges
            this@putConfig[K.H_GRANT_PERMS] = grantAppPermissions
            this@putConfig[K.H_QUIET_OTHER_APPS] = quietOtherApps
            this@putConfig[K.H_NO_ANIMATIONS] = noAnimations
        }
        with(c.knox) {
            this@putConfig[K.X_BARS] = hideSystemBars
            this@putConfig[K.X_MULTI] = blockMultiWindow
            this@putConfig[K.X_EDGE] = blockEdgeAndTaskManager
            this@putConfig[K.X_POWER] = blockPowerOff
        }
    }

    private fun Preferences.toState() = KioskState(
        active = this[K.ACTIVE] ?: false,
        changedAt = this[K.CHANGED_AT] ?: 0L,
        previousLauncher = this[K.PREV_LAUNCHER],
    )

    private fun Preferences.toKnox() = KnoxLicense(
        hasKey = this[K.KNOX_KEY] != null,
        status = enumOr(this[K.KNOX_STATUS], KnoxStatus.NOT_ACTIVATED),
        lastError = this[K.KNOX_ERROR],
    )

    suspend fun knoxKey(): String? = ds.data.first()[K.KNOX_KEY]

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

    private companion object {
        const val TAG = "Bastion.Store"
    }

    private object K {
        val MODE = stringPreferencesKey("mode")
        val APPS = stringPreferencesKey("allowed_packages")
        val FULL_SCREEN = booleanPreferencesKey("full_screen")
        val STATUS_BAR = booleanPreferencesKey("status_bar")
        val BOOT = stringPreferencesKey("boot_behavior")
        val APPEARANCE = stringPreferencesKey("appearance")
        val SHADE_EXIT = booleanPreferencesKey("shade_exit")
        val HOURS_ON = booleanPreferencesKey("kiosk_hours_enabled")
        val HOURS_START = intPreferencesKey("kiosk_hours_start")
        val HOURS_END = intPreferencesKey("kiosk_hours_end")
        val HOURS_DAYS = stringPreferencesKey("kiosk_hours_days")
        val H_SAFE_BOOT = booleanPreferencesKey("h_safe_boot")
        val H_FACTORY_RESET = booleanPreferencesKey("h_factory_reset")
        val H_SCREEN_ON = booleanPreferencesKey("h_keep_screen_on")
        val H_VOLUME = booleanPreferencesKey("h_lock_volume")
        val H_USB = booleanPreferencesKey("h_usb_transfer")
        val H_INSTALLS = booleanPreferencesKey("h_app_installs")
        val H_CAMERA = booleanPreferencesKey("h_camera")
        val H_WIFI_BT = booleanPreferencesKey("h_wifi_bt")
        val H_GRANT_PERMS = booleanPreferencesKey("h_grant_perms")
        val H_QUIET_OTHER_APPS = booleanPreferencesKey("h_quiet_other_apps")
        val H_NO_ANIMATIONS = booleanPreferencesKey("h_no_animations")
        val X_BARS = booleanPreferencesKey("knox_hide_bars")
        val X_MULTI = booleanPreferencesKey("knox_multi_window")
        val X_EDGE = booleanPreferencesKey("knox_edge_task")
        val X_POWER = booleanPreferencesKey("knox_power_off")
        val ACTIVE = booleanPreferencesKey("active")
        val CHANGED_AT = longPreferencesKey("changed_at")
        val PREV_LAUNCHER = stringPreferencesKey("previous_launcher")
        val HANDLED_BOOT = intPreferencesKey("handled_boot_count")
        val GRANTED_APPS = stringSetPreferencesKey("granted_apps")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val FAILED = intPreferencesKey("failed_attempts")
        val LOCKOUT_UNTIL = longPreferencesKey("lockout_until")
        val KNOX_KEY = stringPreferencesKey("knox_license_key")
        val KNOX_STATUS = stringPreferencesKey("knox_status")
        val KNOX_ERROR = stringPreferencesKey("knox_error")
        val U_LAST_AUTO = longPreferencesKey("update_last_auto_check")
        val U_LATEST = stringPreferencesKey("update_latest_version")
        val U_NOTES = stringPreferencesKey("update_latest_notes")
        val U_PENDING = stringPreferencesKey("update_pending_to")
        val U_ERROR = stringPreferencesKey("update_last_error")
        val S_HOLD_ACTIVE = booleanPreferencesKey("schedule_hold_active")
        val S_HOLD_UNTIL = longPreferencesKey("schedule_hold_until")
        val S_SKIPPED_AT = longPreferencesKey("schedule_skipped_at")
        val S_SKIPPED_PROBLEMS = stringPreferencesKey("schedule_skipped_problems")
    }
}

data class KnoxLicense(val hasKey: Boolean, val status: KnoxStatus, val lastError: String?)

/** Update bookkeeping (004 data-model.md UpdateState). */
data class UpdateState(
    val lastAutoCheck: Long = 0L,
    val latestVersion: String? = null,
    val latestNotes: String? = null,
    val pendingTo: String? = null,
    val lastError: String? = null,
)
