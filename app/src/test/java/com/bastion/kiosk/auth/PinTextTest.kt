package com.bastion.kiosk.auth

import org.junit.Assert.assertEquals
import org.junit.Test

class PinTextTest {
    @Test fun `one try left is singular`() {
        assertEquals("Wrong PIN. 1 try left.", PinText.wrong(1))
        assertEquals("Wrong PIN. 4 tries left.", PinText.wrong(4))
    }

    @Test fun `the wait reads in minutes and seconds`() {
        assertEquals("Try again in 45 s", PinText.wait(45_000, 0))
        assertEquals("Try again in 3 min", PinText.wait(180_000, 0))
        assertEquals("Try again in 3 min 20 s", PinText.wait(200_000, 0))
    }

    @Test fun `a part second rounds up and never reads zero`() {
        assertEquals("Try again in 30 s", PinText.wait(29_001, 0))
        assertEquals("Try again in 1 s", PinText.wait(1, 0))
        assertEquals("Try again in 1 s", PinText.wait(0, 0))
    }
}
