package com.bastion.kiosk.exit

import com.bastion.kiosk.exit.ComboDetector.Key.OTHER
import com.bastion.kiosk.exit.ComboDetector.Key.VOLUME_DOWN
import com.bastion.kiosk.exit.ComboDetector.Key.VOLUME_UP
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComboDetectorTest {
    @Test fun `both keys held for 3 s fires once`() {
        val c = ComboDetector()
        assertFalse(c.onKey(VOLUME_UP, true, 0))
        assertFalse(c.onKey(VOLUME_DOWN, true, 100))
        assertFalse(c.check(3_099))
        assertTrue(c.check(3_100))
        assertFalse(c.check(5_000))
        assertFalse(c.onKey(VOLUME_UP, true, 6_000)) // key repeat while held
    }

    @Test fun `releasing early resets`() {
        val c = ComboDetector()
        c.onKey(VOLUME_UP, true, 0)
        c.onKey(VOLUME_DOWN, true, 0)
        c.onKey(VOLUME_DOWN, false, 2_000)
        c.onKey(VOLUME_DOWN, true, 2_500)
        assertFalse(c.check(5_000))
        assertTrue(c.check(5_500))
    }

    @Test fun `one key alone never fires`() {
        val c = ComboDetector()
        c.onKey(VOLUME_UP, true, 0)
        assertFalse(c.check(10_000))
    }

    @Test fun `other keys are ignored`() {
        val c = ComboDetector()
        assertFalse(c.onKey(OTHER, true, 0))
        assertFalse(c.check(10_000))
    }

    @Test fun `fires again after a full release`() {
        val c = ComboDetector()
        c.onKey(VOLUME_UP, true, 0); c.onKey(VOLUME_DOWN, true, 0)
        assertTrue(c.check(3_000))
        c.onKey(VOLUME_UP, false, 3_100); c.onKey(VOLUME_DOWN, false, 3_100)
        c.onKey(VOLUME_UP, true, 4_000); c.onKey(VOLUME_DOWN, true, 4_000)
        assertTrue(c.check(7_000))
    }
}
