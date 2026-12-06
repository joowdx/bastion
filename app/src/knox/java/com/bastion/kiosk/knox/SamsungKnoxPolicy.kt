package com.bastion.kiosk.knox

import android.content.Context
import android.content.IntentFilter
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.bastion.kiosk.policy.KnoxPlan
import com.samsung.android.knox.EnterpriseDeviceManager
import com.samsung.android.knox.custom.CustomDeviceManager
import com.samsung.android.knox.kiosk.KioskMode
import com.samsung.android.knox.license.KnoxEnterpriseLicenseManager

/**
 * Knox calls (research R9). Every call is guarded: a missing class, a lapsed license or an older
 * Knox version must never crash Bastion or block AOSP enforcement. Not verified against the real
 * SDK jar or a device; see quickstart step 9.
 */
class SamsungKnoxPolicy(private val context: Context) : KnoxPolicy {
    private val keyReceiver = KnoxKeyReceiver()
    private var receiverRegistered = false

    private val available: Boolean by lazy {
        try {
            EnterpriseDeviceManager.getAPILevel() > 0
        } catch (_: Throwable) {
            false
        }
    }

    override fun isAvailable() = available

    override fun activateLicense(key: String, onResult: (Boolean, String?) -> Unit) {
        try {
            KnoxEnterpriseLicenseManager.getInstance(context).activateLicense(key) { result ->
                onResult(result.isSuccess, if (result.isSuccess) null else "Knox error ${result.errorCode}")
            }
        } catch (t: Throwable) {
            onResult(false, t.message ?: t.javaClass.simpleName)
        }
    }

    override fun apply(plan: KnoxPlan): Boolean = try {
        val edm = EnterpriseDeviceManager.getInstance(context)
        val kiosk = edm.kioskMode
        kiosk.hideStatusBar(plan.hideSystemBars)
        kiosk.hideNavigationBar(plan.hideSystemBars)
        kiosk.allowMultiWindowMode(!plan.blockMultiWindow)
        kiosk.allowEdgeScreen(KioskMode.EDGE_FUNCTION_ALL, !plan.blockEdgeAndTaskManager)
        kiosk.allowTaskManager(!plan.blockEdgeAndTaskManager)
        edm.restrictionPolicy.allowPowerOff(!plan.blockPowerOff)
        true
    } catch (_: Throwable) {
        false
    }

    override fun setVolumeKeyReports(enabled: Boolean) {
        try {
            val system = CustomDeviceManager.getInstance().systemManager
            for (key in intArrayOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN)) {
                system.setHardKeyIntentBroadcast(
                    enabled, key, CustomDeviceManager.KEY_ACTION_LONG, null, context.packageName, true,
                )
            }
        } catch (_: Throwable) {
            // Knox < 3.9 or no license: the accessibility combo (R5) still works.
        }
        if (enabled && !receiverRegistered) {
            ContextCompat.registerReceiver(
                context, keyReceiver,
                IntentFilter(CustomDeviceManager.ACTION_HARD_KEY_REPORT),
                ContextCompat.RECEIVER_EXPORTED,
            )
            receiverRegistered = true
        } else if (!enabled && receiverRegistered) {
            context.unregisterReceiver(keyReceiver)
            receiverRegistered = false
        }
    }
}
