package com.bastion.kiosk.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 008 data-model.md MotionPreference.animationsOn (research R1). */
class MotionPreferenceTest {
    @Test fun zeroMeansOff() {
        assertFalse(MotionPreference.from("0"))
        assertFalse(MotionPreference.from("0.0"))
    }

    @Test fun anyOtherScaleMeansOn() {
        listOf("1", "0.5", "10").forEach { assertTrue(it, MotionPreference.from(it)) }
    }

    @Test fun missingOrUnreadableMeansOn() {
        listOf(null, "", "abc").forEach { assertTrue("$it", MotionPreference.from(it)) }
    }
}
