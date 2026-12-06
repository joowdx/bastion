package com.bastion.kiosk.exit

import com.bastion.kiosk.exit.ComboDetector.Key
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LongPressPairTest {
    @Test fun bothKeysWithinWindowFire() {
        val p = LongPressPair()
        assertFalse(p.onLongPress(Key.VOLUME_UP, 10_000))
        assertTrue(p.onLongPress(Key.VOLUME_DOWN, 10_800))
    }

    @Test fun keysTooFarApartDoNotFire() {
        val p = LongPressPair()
        assertFalse(p.onLongPress(Key.VOLUME_UP, 10_000))
        assertFalse(p.onLongPress(Key.VOLUME_DOWN, 11_500))
    }

    @Test fun sameKeyTwiceDoesNotFire() {
        val p = LongPressPair()
        assertFalse(p.onLongPress(Key.VOLUME_UP, 10_000))
        assertFalse(p.onLongPress(Key.VOLUME_UP, 10_200))
    }

    @Test fun firesOnceThenResets() {
        val p = LongPressPair()
        p.onLongPress(Key.VOLUME_UP, 10_000)
        assertTrue(p.onLongPress(Key.VOLUME_DOWN, 10_100))
        assertFalse(p.onLongPress(Key.VOLUME_DOWN, 10_200))
    }

    @Test fun otherKeysIgnored() {
        val p = LongPressPair()
        assertFalse(p.onLongPress(Key.OTHER, 10_000))
        assertFalse(p.onLongPress(Key.VOLUME_UP, 10_000))
    }
}
