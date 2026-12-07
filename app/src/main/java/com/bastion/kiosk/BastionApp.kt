package com.bastion.kiosk

import android.app.Application
import android.content.Context
import com.bastion.kiosk.config.Appearance
import com.bastion.kiosk.ui.theme.AppearanceSync
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.knox.KnoxPolicy
import com.bastion.kiosk.knox.KnoxPolicyFactory
import com.bastion.kiosk.policy.DpmKioskPolicy
import com.bastion.kiosk.policy.KioskController
import com.bastion.kiosk.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Manual wiring; no DI framework (constitution VI). */
class BastionApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store by lazy { KioskConfigStore(this) }
    val knox: KnoxPolicy by lazy { KnoxPolicyFactory.create(this) }
    val controller by lazy { KioskController(this, store, DpmKioskPolicy(this), knox, Dispatchers.IO) }
    val updates by lazy { UpdateManager(this, store, controller) }

    /** Bastion's appearance choice, shared by every screen's theme (data-model.md KioskConfig.appearance). */
    val appearance: StateFlow<Appearance> by lazy {
        store.config.map { it.appearance }.distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, Appearance.SYSTEM)
    }

    override fun onCreate() {
        super.onCreate()
        AppearanceSync.start(this)
    }

    companion object {
        fun from(context: Context) = context.applicationContext as BastionApp
    }
}
