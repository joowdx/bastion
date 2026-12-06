package com.bastion.kiosk

import android.app.Application
import android.content.Context
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.knox.KnoxPolicy
import com.bastion.kiosk.knox.KnoxPolicyFactory
import com.bastion.kiosk.policy.DpmKioskPolicy
import com.bastion.kiosk.policy.KioskController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual wiring; no DI framework (constitution VI). */
class BastionApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store by lazy { KioskConfigStore(this) }
    val knox: KnoxPolicy by lazy { KnoxPolicyFactory.create(this) }
    val controller by lazy { KioskController(this, store, DpmKioskPolicy(this), knox) }

    companion object {
        fun from(context: Context) = context.applicationContext as BastionApp
    }
}
