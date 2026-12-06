package com.bastion.kiosk.knox

import android.content.Context
import android.os.Build

/** Build with app/libs/knoxsdk.jar: Knox on Samsung devices, nothing elsewhere. */
object KnoxPolicyFactory {
    fun create(context: Context): KnoxPolicy =
        if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            SamsungKnoxPolicy(context.applicationContext)
        } else {
            NoKnoxPolicy
        }
}
