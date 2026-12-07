package com.bastion.kiosk.exit

import com.bastion.kiosk.config.KioskMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 009 T020: data-model.md OnDeviceExits (FR-008, FR-009). */
class OnDeviceExitsTest {
    private val both = setOf(OnDeviceExit.COMBO, OnDeviceExit.SHADE)

    @Test fun `every combination of combo, shade exit and shade usable`() {
        val expected = mapOf(
            Triple(false, false, false) to emptySet(),
            Triple(false, false, true) to emptySet(),
            Triple(false, true, false) to emptySet(),
            Triple(false, true, true) to setOf(OnDeviceExit.SHADE),
            Triple(true, false, false) to setOf(OnDeviceExit.COMBO),
            Triple(true, false, true) to setOf(OnDeviceExit.COMBO),
            Triple(true, true, false) to setOf(OnDeviceExit.COMBO),
            Triple(true, true, true) to both,
        )
        for ((input, exits) in expected) {
            val (combo, shade, usable) = input
            assertEquals(
                "combo=$combo shade=$shade usable=$usable",
                exits,
                OnDeviceExits.available(comboOn = combo, shadeExitOn = shade, shadeUsable = usable),
            )
        }
    }

    @Test fun `multi-app mode needs no on-device exit`() {
        assertTrue(OnDeviceExits.enough(KioskMode.MULTI_APP, emptySet()))
        assertTrue(OnDeviceExits.enough(KioskMode.MULTI_APP, both))
    }

    @Test fun `single-app mode needs at least one`() {
        assertFalse(OnDeviceExits.enough(KioskMode.SINGLE_APP, emptySet()))
        assertTrue(OnDeviceExits.enough(KioskMode.SINGLE_APP, setOf(OnDeviceExit.COMBO)))
        assertTrue(OnDeviceExits.enough(KioskMode.SINGLE_APP, setOf(OnDeviceExit.SHADE)))
        assertTrue(OnDeviceExits.enough(KioskMode.SINGLE_APP, both))
    }

    @Test fun `a shade exit that is turned on but blocked does not let single-app start`() {
        val exits = OnDeviceExits.available(comboOn = false, shadeExitOn = true, shadeUsable = false)
        assertFalse(OnDeviceExits.enough(KioskMode.SINGLE_APP, exits))
    }
}
