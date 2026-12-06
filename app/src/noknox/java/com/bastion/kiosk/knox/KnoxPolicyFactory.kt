package com.bastion.kiosk.knox

import android.content.Context

/** Build without app/libs/knoxsdk.jar: Knox is never available. */
object KnoxPolicyFactory {
    fun create(context: Context): KnoxPolicy = NoKnoxPolicy
}
