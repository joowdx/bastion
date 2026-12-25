package com.bastion.kiosk.policy

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionsToSetTest {
    private val states = mapOf("camera" to 1, "location" to 0, "sms" to 2)

    @Test fun `only permissions in another state are set`() {
        assertEquals(listOf("location", "sms"), permissionsToSet(listOf("camera", "location", "sms"), wanted = 1, states::get))
        assertEquals(emptyList<String>(), permissionsToSet(listOf("camera"), wanted = 1, states::get))
    }

    @Test fun `one that can't be read is set`() {
        assertEquals(listOf("unknown"), permissionsToSet(listOf("camera", "unknown"), wanted = 1, states::get))
    }
}
