package com.bastion.kiosk.appcontrol

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** In-memory [RestrictionStore]. Writes go to [log] too, so tests can check ordering. */
class FakeRestrictionStore(val log: MutableList<String> = mutableListOf()) : RestrictionStore {
    val record = linkedMapOf<String, AppOpMode>()
    var scales: AnimationScales? = null
    var connectionTime: SavedValue? = null
    var onSince: Long? = null
    override val status: MutableStateFlow<StoredStatus> = MutableStateFlow(StoredStatus())

    override suspend fun restricted(): Map<String, AppOpMode> = record.toMap()

    override suspend fun record(pkg: String, previous: AppOpMode) {
        require(previous != AppOpMode.IGNORE)
        log += "record $pkg=${previous.shell}"
        record[pkg] = previous
    }

    override suspend fun forget(pkg: String) {
        log += "forget $pkg"
        record.remove(pkg)
    }

    override suspend fun animationScales() = scales

    override suspend fun setAnimationScales(scales: AnimationScales?) {
        log += "scales $scales"
        this.scales = scales
    }

    override suspend fun previousConnectionTime() = connectionTime

    override suspend fun setPreviousConnectionTime(saved: SavedValue?) {
        log += "connectionTime $saved"
        connectionTime = saved
    }

    override suspend fun debuggingOnSince() = onSince

    override suspend fun setDebuggingOnSince(time: Long?) {
        log += "onSince $time"
        onSince = time
    }

    override suspend fun saveStatus(status: StoredStatus) {
        this.status.value = status
    }

    val current: StateFlow<StoredStatus> get() = status
}
