package com.bastion.kiosk.appcontrol

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bastion.kiosk.config.emptyWhenDamaged
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Which kind of run (data-model.md RunStatus.phase `kind`). */
enum class RunKind { SETUP, QUIET, RESTORE }

/** A whole-run failure (data-model.md RunStatus.failure). */
enum class RunFailure {
    NO_WIFI, SETUP_NEEDED, UNAUTHORISED, DEBUGGING_DID_NOT_START, NETWORK_NOT_TRUSTED, TIMEOUT, CONNECTION_LOST,
}

/** Earlier animation scales; null means the setting was unset (data-model.md AnimationScales). */
data class AnimationScales(val window: String?, val transition: String?, val animator: String?) {
    fun asList() = listOf(window, transition, animator)
}

/** A saved setting value; [value] null means it was unset. */
data class SavedValue(val value: String?)

/** The stored part of data-model.md RunStatus. */
data class StoredStatus(
    val lastKind: RunKind? = null,
    val lastFinishedAt: Long = 0L,
    val closed: Int = 0,
    val restricted: Int = 0,
    val released: Int = 0,
    val owed: Int = 0,
    val failedApps: List<String> = emptyList(),
    val failure: RunFailure? = null,
)

/**
 * What Bastion changed and must undo (data-model.md RestrictionRecord), plus the last run's
 * status. Every record entry is written or removed on its own, so a crash never loses one.
 */
interface RestrictionStore {
    /** Package → its mode before Bastion set `ignore` (only `ALLOW` or `DEFAULT`). */
    suspend fun restricted(): Map<String, AppOpMode>
    suspend fun record(pkg: String, previous: AppOpMode)
    suspend fun forget(pkg: String)

    suspend fun animationScales(): AnimationScales?
    suspend fun setAnimationScales(scales: AnimationScales?)

    /** The timeout before setup set it to 0, or null when nothing is saved. */
    suspend fun previousConnectionTime(): SavedValue?
    suspend fun setPreviousConnectionTime(saved: SavedValue?)

    suspend fun debuggingOnSince(): Long?
    suspend fun setDebuggingOnSince(time: Long?)

    val status: Flow<StoredStatus>
    suspend fun status(): StoredStatus = status.first()
    suspend fun saveStatus(status: StoredStatus)

    /** Clears a stored whole-run failure (after setup is redone). */
    suspend fun clearFailure() = saveStatus(status().copy(failure = null))
}

/** A damaged file can't say which apps to restore either way; an empty one lets app control run again. */
private val Context.appControlStore: DataStore<Preferences> by
    preferencesDataStore(name = "bastion_app_control", corruptionHandler = emptyWhenDamaged)

/** [RestrictionStore] in the `bastion_app_control` DataStore. */
class DataStoreRestrictionStore(context: Context) : RestrictionStore {
    private val ds = context.applicationContext.appControlStore

    override suspend fun restricted(): Map<String, AppOpMode> = ds.data.first().asMap().mapNotNull { (key, value) ->
        val pkg = key.name.removePrefix(RESTRICTED_PREFIX).takeIf { key.name.startsWith(RESTRICTED_PREFIX) }
        val mode = AppOpMode.entries.firstOrNull { it.shell == value } ?: return@mapNotNull null
        if (pkg == null || mode == AppOpMode.IGNORE) null else pkg to mode
    }.toMap()

    override suspend fun record(pkg: String, previous: AppOpMode) {
        require(previous != AppOpMode.IGNORE) { "Apps already at ignore are never recorded" }
        ds.edit { it[restrictedKey(pkg)] = previous.shell }
    }

    override suspend fun forget(pkg: String) {
        ds.edit { it.remove(restrictedKey(pkg)) }
    }

    override suspend fun animationScales(): AnimationScales? {
        val p = ds.data.first()
        if (p[ANIM_SAVED] != true) return null
        return AnimationScales(p[ANIM_WINDOW], p[ANIM_TRANSITION], p[ANIM_ANIMATOR])
    }

    override suspend fun setAnimationScales(scales: AnimationScales?) {
        ds.edit {
            it.remove(ANIM_WINDOW); it.remove(ANIM_TRANSITION); it.remove(ANIM_ANIMATOR)
            if (scales == null) {
                it.remove(ANIM_SAVED)
            } else {
                scales.window?.let { v -> it[ANIM_WINDOW] = v }
                scales.transition?.let { v -> it[ANIM_TRANSITION] = v }
                scales.animator?.let { v -> it[ANIM_ANIMATOR] = v }
                it[ANIM_SAVED] = true
            }
        }
    }

    override suspend fun previousConnectionTime(): SavedValue? {
        val p = ds.data.first()
        return if (p[CONN_SAVED] == true) SavedValue(p[CONN_VALUE]) else null
    }

    override suspend fun setPreviousConnectionTime(saved: SavedValue?) {
        ds.edit {
            it.remove(CONN_VALUE)
            if (saved == null) {
                it.remove(CONN_SAVED)
            } else {
                saved.value?.let { v -> it[CONN_VALUE] = v }
                it[CONN_SAVED] = true
            }
        }
    }

    override suspend fun debuggingOnSince(): Long? = ds.data.first()[DEBUGGING_ON_SINCE]

    override suspend fun setDebuggingOnSince(time: Long?) {
        ds.edit { if (time == null) it.remove(DEBUGGING_ON_SINCE) else it[DEBUGGING_ON_SINCE] = time }
    }

    override val status: Flow<StoredStatus> = ds.data.map { p ->
        StoredStatus(
            lastKind = p[LAST_KIND]?.let { v -> RunKind.entries.firstOrNull { it.name == v } },
            lastFinishedAt = p[LAST_FINISHED_AT] ?: 0L,
            closed = p[CLOSED] ?: 0,
            restricted = p[RESTRICTED] ?: 0,
            released = p[RELEASED] ?: 0,
            owed = p[OWED] ?: 0,
            failedApps = p[FAILED_APPS]?.split(',')?.filter { it.isNotEmpty() } ?: emptyList(),
            failure = p[FAILURE]?.let { v -> RunFailure.entries.firstOrNull { it.name == v } },
        )
    }

    override suspend fun saveStatus(status: StoredStatus) {
        ds.edit {
            if (status.lastKind == null) it.remove(LAST_KIND) else it[LAST_KIND] = status.lastKind.name
            it[LAST_FINISHED_AT] = status.lastFinishedAt
            it[CLOSED] = status.closed
            it[RESTRICTED] = status.restricted
            it[RELEASED] = status.released
            it[OWED] = status.owed
            it[FAILED_APPS] = status.failedApps.joinToString(",")
            if (status.failure == null) it.remove(FAILURE) else it[FAILURE] = status.failure.name
        }
    }

    private companion object {
        const val RESTRICTED_PREFIX = "restricted."
        fun restrictedKey(pkg: String) = stringPreferencesKey(RESTRICTED_PREFIX + pkg)

        val ANIM_SAVED = booleanPreferencesKey("anim_saved")
        val ANIM_WINDOW = stringPreferencesKey("anim_window")
        val ANIM_TRANSITION = stringPreferencesKey("anim_transition")
        val ANIM_ANIMATOR = stringPreferencesKey("anim_animator")
        val CONN_SAVED = booleanPreferencesKey("conn_saved")
        val CONN_VALUE = stringPreferencesKey("conn_value")
        val DEBUGGING_ON_SINCE = longPreferencesKey("debugging_on_since")

        val LAST_KIND = stringPreferencesKey("last_kind")
        val LAST_FINISHED_AT = longPreferencesKey("last_finished_at")
        val CLOSED = intPreferencesKey("closed")
        val RESTRICTED = intPreferencesKey("restricted")
        val RELEASED = intPreferencesKey("released")
        val OWED = intPreferencesKey("owed")
        val FAILED_APPS = stringPreferencesKey("failed_apps")
        val FAILURE = stringPreferencesKey("failure")
    }
}
