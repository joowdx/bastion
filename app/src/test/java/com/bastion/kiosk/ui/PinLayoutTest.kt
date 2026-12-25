package com.bastion.kiosk.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 005 research R10: how the PIN screen fits a window. */
class PinLayoutTest {
    @Test fun `portrait phones and tablets stay stacked with 72 dp keys`() {
        listOf(360.dp to 780.dp, 411.dp to 891.dp, 320.dp to 460.dp, 800.dp to 1232.dp).forEach { (w, h) ->
            assertEquals("$w x $h", PinLayout(PinArrangement.STACKED, 72.dp), pinLayout(w, h))
        }
    }

    @Test fun `wide windows that are tall enough stay side by side with 72 dp keys`() {
        listOf(1280.dp to 752.dp, 840.dp to 480.dp, 900.dp to 1200.dp).forEach { (w, h) ->
            assertEquals("$w x $h", PinLayout(PinArrangement.SIDE_BY_SIDE, 72.dp), pinLayout(w, h))
        }
    }

    @Test fun `short landscape phones get the short layout`() {
        listOf(568.dp to 296.dp, 740.dp to 336.dp, 915.dp to 387.dp).forEach { (w, h) ->
            assertEquals("$w x $h", PinArrangement.SHORT, pinLayout(w, h).arrangement)
        }
    }

    @Test fun `a window too narrow for two full halves stays stacked`() {
        assertEquals(PinArrangement.STACKED, pinLayout(511.dp, 300.dp).arrangement)
        assertEquals(PinArrangement.SHORT, pinLayout(512.dp, 300.dp).arrangement)
    }

    @Test fun `short layout keys fill the height between 48 and 72 dp`() {
        assertEquals(59.dp, pinLayout(568.dp, 296.dp).key)
        assertEquals(72.dp, pinLayout(915.dp, 387.dp).key)
        assertEquals(48.dp, pinLayout(520.dp, 200.dp).key)
        for (h in 252..479) {
            val key = pinLayout(960.dp, h.dp).key
            assertTrue("$h", key >= 48.dp && key * 4 + 60.dp <= h.dp) // 4 rows, 3 gaps, padding
        }
    }
}
