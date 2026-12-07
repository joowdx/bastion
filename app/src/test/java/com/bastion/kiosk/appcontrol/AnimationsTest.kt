package com.bastion.kiosk.appcontrol

import com.bastion.kiosk.appcontrol.SecureSettings.Companion.ANIMATOR_DURATION_SCALE
import com.bastion.kiosk.appcontrol.SecureSettings.Companion.TRANSITION_ANIMATION_SCALE
import com.bastion.kiosk.appcontrol.SecureSettings.Companion.WINDOW_ANIMATION_SCALE
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-015, data-model.md RestrictionRecord.animationScales. */
class AnimationsTest {
    private val log = mutableListOf<String>()
    private val settings = FakeSecureSettings(log = log).apply {
        values[WINDOW_ANIMATION_SCALE] = "1.0"
        values[TRANSITION_ANIMATION_SCALE] = "0.5"
        // animator_duration_scale unset
    }
    private val records = FakeRestrictionStore(log)
    private val animations = Animations(settings, records)

    @Test fun turningOffSavesEarlierValuesIncludingUnsetBeforeWriting() = runTest {
        animations.apply(off = true)
        assertEquals(AnimationScales("1.0", "0.5", null), records.scales)
        val saved = log.indexOfFirst { it.startsWith("scales AnimationScales") }
        val firstPut = log.indexOfFirst { it.startsWith("put") }
        assertTrue(saved in 0 until firstPut)
        SecureSettings.ANIMATION_SCALES.forEach { assertEquals("0", settings.values[it]) }
    }

    @Test fun restoreWritesBackExactValuesAndClearsUnset() = runTest {
        animations.apply(off = true)
        animations.apply(off = false)
        assertEquals("1.0", settings.values[WINDOW_ANIMATION_SCALE])
        assertEquals("0.5", settings.values[TRANSITION_ANIMATION_SCALE])
        assertFalse(ANIMATOR_DURATION_SCALE in settings.values)
        assertNull(records.scales)
    }

    @Test fun turningOffTwiceKeepsTheFirstSavedValues() = runTest {
        animations.apply(off = true)
        animations.apply(off = true)
        assertEquals(AnimationScales("1.0", "0.5", null), records.scales)
    }

    @Test fun restoreWithNothingSavedWritesNothing() = runTest {
        animations.apply(off = false)
        assertTrue(log.isEmpty())
    }

    @Test fun withoutPermissionNothingIsSavedOrWritten() = runTest {
        settings.writable = false
        animations.apply(off = true)
        assertNull(records.scales)
        assertEquals("1.0", settings.values[WINDOW_ANIMATION_SCALE])
    }
}
