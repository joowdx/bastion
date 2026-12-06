package com.bastion.kiosk.provision

import com.bastion.kiosk.provision.Fixtures.read
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceChecksTest {
    @Test fun setOwnerSuccess() =
        assertEquals(SetOwnerResult.Provisioned, DeviceChecks.parseSetOwner(read("dpm-set-owner-success.txt")))

    @Test fun noAccounts_ignoresAuthenticatorList() =
        assertEquals(emptyList<String>(), DeviceChecks.parseAccountTypes(read("dumpsys-account-none.txt")))

    @Test fun oneAccount() =
        assertEquals(listOf("com.google"), DeviceChecks.parseAccountTypes(read("dumpsys-account-one.txt")))

    @Test fun severalAccounts_dedupedInOrder() = assertEquals(
        listOf("com.google", "com.google.android.apps.tachyon", "com.osp.app.signin", "com.samsung.android.mobileservice"),
        DeviceChecks.parseAccountTypes(read("dumpsys-account-several.txt")),
    )

    @Test fun accountTypesNeverContainNames() {
        val all = listOf("none", "one", "several").flatMap { DeviceChecks.parseAccountTypes(read("dumpsys-account-$it.txt")) }
        Fixtures.names.forEach { name -> assertFalse(name, all.any { name in it }) }
    }

    @Test fun userCount() {
        assertEquals(1, DeviceChecks.parseUserCount(read("pm-users-one.txt")))
        assertEquals(2, DeviceChecks.parseUserCount(read("pm-users-two.txt")))
    }

    @Test fun deviceOwner() {
        assertNull(DeviceChecks.parseDeviceOwner(read("dpm-owners-none.txt")))
        assertEquals("com.bastion.kiosk", DeviceChecks.parseDeviceOwner(read("dpm-owners-bastion.txt")))
        assertEquals("com.example.mdm", DeviceChecks.parseDeviceOwner(read("dpm-owners-other.txt")))
        assertNull(DeviceChecks.parseDeviceOwner("Unknown command: list-owners"))
    }

    @Test fun setOwnerFailures() {
        assertEquals(SetOwnerResult.AccountsBlocked, DeviceChecks.parseSetOwner(read("dpm-set-owner-accounts.txt")))
        assertEquals(
            SetOwnerResult.Failed(SetupFailure.MultipleUsers(2)),
            DeviceChecks.parseSetOwner(read("dpm-set-owner-users.txt")),
        )
        assertEquals(
            SetOwnerResult.Failed(SetupFailure.OtherDeviceOwner("com.example.mdm")),
            DeviceChecks.parseSetOwner(read("dpm-set-owner-already.txt")),
        )
    }

    @Test fun unknownFailure_showsExceptionLineWithNamesRedacted() {
        val r = DeviceChecks.parseSetOwner(read("dpm-set-owner-unknown.txt")) as SetOwnerResult.Failed
        val msg = (r.failure as SetupFailure.Unknown).systemMessage
        assertTrue(msg, msg.startsWith("java.lang.IllegalArgumentException: Unknown admin"))
        assertTrue(msg, "name=…" in msg)
        Fixtures.names.forEach { assertFalse(it, it in msg) }
    }

    @Test fun emptyOutputIsUnknown() = assertEquals(
        SetOwnerResult.Failed(SetupFailure.Unknown("No output")),
        DeviceChecks.parseSetOwner(""),
    )
}
