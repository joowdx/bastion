package com.bastion.kiosk.config

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll

/** A real DataStore on [file] whose next writes, or every read, can be made to fail as on a bad disk. */
class FlakyDataStore(private val real: DataStore<Preferences>) : DataStore<Preferences> {
    var failWrites = 0
    var failReads = false
    var writes = 0

    override val data: Flow<Preferences> = flow {
        if (failReads) throw IOException("unreadable")
        emitAll(real.data)
    }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        if (failReads) throw IOException("unreadable")
        if (failWrites > 0) {
            failWrites--
            throw IOException("No space left on device")
        }
        writes++
        return real.updateData(transform)
    }

    companion object {
        fun on(file: File, scope: CoroutineScope) = FlakyDataStore(
            PreferenceDataStoreFactory.create(corruptionHandler = emptyWhenDamaged, scope = scope) { file },
        )
    }
}
