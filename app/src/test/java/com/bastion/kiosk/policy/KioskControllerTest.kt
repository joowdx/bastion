package com.bastion.kiosk.policy

import android.content.Context
import android.content.ContextWrapper
import com.bastion.kiosk.boot.AppStart
import com.bastion.kiosk.boot.BootAction
import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.FlakyDataStore
import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.exit.FakeExitNotifier
import com.bastion.kiosk.knox.NoKnoxPolicy
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The ways out of kiosk when storage fails, on a real store file (constitution II). Starting needs
 * Android's package manager, so kiosk is put on here through the store and [KioskController.reapply].
 */
class KioskControllerTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file by lazy { File(folder.root, "bastion.preferences_pb") }
    private val data by lazy { FlakyDataStore.on(file, scope) }
    private val store by lazy { KioskConfigStore(data) }
    private val policy = FakeKioskPolicy()
    private var duringRemoval: suspend () -> Unit = {}

    private val context: Context = object : ContextWrapper(null) {
        override fun getPackageName() = SELF
    }
    private val controller by lazy { newController() }

    private fun newController(): KioskController {
        lateinit var c: KioskController
        c = KioskController(
            context, store, policy, NoKnoxPolicy, Dispatchers.IO,
            // Asked for between the stop and the point of no return.
            appControl = {
                if (c.removingOwner.value && c.switching.value == KioskSwitch.IDLE) runBlocking { duringRemoval() }
                null
            },
            exitNotifier = { FakeExitNotifier() },
        )
        return c
    }

    @After fun close() = scope.cancel()

    private suspend fun kioskOn(config: KioskConfig = KioskConfig(allowedPackages = listOf(APP))) {
        store.updateConfig { config }
        store.setActive(true)
        controller.reapply()
        assertEquals(listOf(SELF, APP), policy.allowlist)
    }

    private fun assertLifted() {
        assertTrue(policy.allowlist.isEmpty())
        assertFalse(policy.statusBar)
        assertFalse(policy.home)
        assertFalse(Restriction.FACTORY_RESET in policy.restrictions)
    }

    @Test fun `a stop whose state can't be saved lifts everything and stays off`() = runBlocking {
        kioskOn()
        data.failWrites = Int.MAX_VALUE
        assertTrue(controller.stop())
        assertLifted()
        controller.reapply()
        assertLifted()
    }

    @Test fun `a stop with an unreadable store lifts everything`() = runBlocking {
        kioskOn()
        data.failReads = true
        assertTrue(controller.stop())
        assertLifted()
    }

    @Test fun `a start whose state can't be saved turns nothing on`() = runBlocking {
        policy.calls.clear()
        store.updateConfig { KioskConfig(mode = KioskMode.MULTI_APP, allowedPackages = listOf(APP)) }
        store.setPin("4821")
        data.failWrites = Int.MAX_VALUE
        assertNull(controller.start())
        assertTrue(policy.calls.isEmpty())
        assertEquals(KioskSwitch.IDLE, controller.switching.value)
    }

    @Test fun `a stop during another switch does nothing and says so`() = runBlocking {
        kioskOn()
        val inside = CompletableDeferred<Unit>()
        val leave = CompletableDeferred<Unit>()
        val slow = object : KioskPolicy by policy {
            override fun setLockTaskPackages(packages: List<String>) = runBlocking {
                inside.complete(Unit)
                leave.await()
                policy.setLockTaskPackages(packages)
            }
        }
        val c = KioskController(context, store, slow, NoKnoxPolicy, Dispatchers.IO, exitNotifier = { FakeExitNotifier() })
        val first = async(Dispatchers.IO) { c.stop() }
        inside.await()
        assertFalse(c.stop())
        leave.complete(Unit)
        assertTrue(first.await())
        assertLifted()
    }

    @Test fun `a stop forgets the file picker`() = runBlocking {
        kioskOn()
        controller.allowFilePicker("com.picker")
        assertTrue("com.picker" in policy.allowlist)
        controller.stop()
        assertNull(controller.filePickerPackage())
    }

    @Test fun `an app taken off the list loses its grants`() = runBlocking {
        val granting = KioskConfig(allowedPackages = listOf(APP), hardening = Hardening(grantAppPermissions = true))
        kioskOn(granting)
        assertEquals(setOf(APP), store.grantedApps())
        store.updateConfig { it.copy(allowedPackages = listOf("com.other")) }
        controller.reapply()
        assertEquals(setOf("com.other"), policy.grantedApps)
        assertEquals(setOf("com.other"), store.grantedApps())
        data.failWrites = Int.MAX_VALUE
        controller.stop()
        assertLifted()
        assertTrue(policy.grantedApps.isEmpty())
    }

    @Test fun `the boot decision runs once even when the count can't be saved`() = runBlocking {
        kioskOn()
        store.updateConfig { it.copy(bootBehavior = BootBehavior.OFF) }
        data.failWrites = Int.MAX_VALUE
        assertEquals(BootAction.STAY_OFF, controller.handleBootIfNeeded())
        assertLifted()
        policy.calls.clear()
        assertNull(controller.handleBootIfNeeded())
        assertTrue(policy.calls.isEmpty())
    }

    @Test fun `a damaged file lifts the policies at the next app start`() = runBlocking {
        policy.allowlist = listOf(SELF, APP)
        policy.home = true
        policy.statusBar = true
        policy.restrictions += Restriction.FACTORY_RESET
        file.writeBytes(ByteArray(512) { (it * 31 + 7).toByte() })
        assertEquals(AppStart.NEVER, store.handledBootCount())
        controller.onAppStart()
        assertLifted()
    }

    @Test fun `an app start before the boot decision applies nothing`() = runBlocking {
        kioskOn()
        store.setHandledBootCount(41) // this boot is 0 in the JVM's Settings
        policy.calls.clear()
        controller.onAppStart()
        assertTrue(policy.calls.isEmpty())
    }

    @Test fun `removing the owner is refused if kiosk started during the wait`() = runBlocking {
        duringRemoval = { store.setActive(true) }
        assertEquals(OwnerRemoval(removed = false), controller.removeDeviceOwner())
        assertTrue(policy.deviceOwner)
        assertFalse(controller.removingOwner.value)
    }

    @Test fun `a second removal while one runs is ignored`() = runBlocking {
        var second: OwnerRemoval? = null
        duringRemoval = {
            duringRemoval = {}
            assertTrue(controller.removingOwner.value)
            second = controller.removeDeviceOwner()
            assertTrue(policy.deviceOwner)
        }
        assertEquals(OwnerRemoval(removed = true), controller.removeDeviceOwner())
        assertEquals(OwnerRemoval(removed = false), second)
        assertEquals(1, policy.calls.count { it == "clearOwner" })
        assertFalse(controller.removingOwner.value)
    }

    private companion object {
        const val SELF = "com.bastion.kiosk"
        const val APP = "com.shop.pos"
    }
}
