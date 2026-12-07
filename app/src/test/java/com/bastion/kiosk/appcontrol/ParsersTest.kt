package com.bastion.kiosk.appcontrol

import com.bastion.kiosk.appcontrol.AppFixtures.read
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** contracts/adb-commands.md output parsing, research R5. */
class ParsersTest {
    @Test fun `appops modes`() {
        assertEquals(AppOpMode.IGNORE, Parsers.backgroundMode(read("appops_ignore.txt")))
        assertEquals(AppOpMode.ALLOW, Parsers.backgroundMode(read("appops_allow.txt")))
        assertEquals(AppOpMode.DEFAULT, Parsers.backgroundMode(read("appops_default.txt")))
        assertEquals(AppOpMode.DEFAULT, Parsers.backgroundMode("No operations."))
    }

    @Test fun `uid mode prefix is not read as the package mode`() {
        assertEquals(AppOpMode.ALLOW, Parsers.backgroundMode(read("appops_uid_mode.txt")))
        assertEquals(AppOpMode.DEFAULT, Parsers.backgroundMode("Uid mode: RUN_ANY_IN_BACKGROUND: allow\nNo operations."))
        // Restricted at uid level counts as already restricted: never recorded or released.
        assertEquals(AppOpMode.IGNORE, Parsers.backgroundMode("Uid mode: RUN_ANY_IN_BACKGROUND: ignore\nNo operations."))
    }

    @Test fun `error text or unknown modes are a per-app failure`() {
        assertNull(Parsers.backgroundMode(read("appops_error.txt")))
        assertNull(Parsers.backgroundMode(""))
        assertNull(Parsers.backgroundMode("RUN_ANY_IN_BACKGROUND: errored"))
        assertNull(Parsers.backgroundMode("java.lang.SecurityException: nope"))
    }

    @Test fun `set output is success only when empty`() {
        assertEquals(true, Parsers.setSucceeded(""))
        assertEquals(true, Parsers.setSucceeded("  \n"))
        assertEquals(false, Parsers.setSucceeded(read("appops_error.txt")))
    }

    @Test fun `running packages strip suffixes and keep installed ones only`() {
        val installed = setOf("com.example.chat", "com.example.news", "com.shop.menu", "com.bastion.kiosk", "com.example.idle", "com.android.systemui")
        assertEquals(
            setOf("com.android.systemui", "com.example.chat", "com.example.news", "com.shop.menu", "com.bastion.kiosk"),
            Parsers.runningPackages(read("ps_sample.txt"), installed),
        )
    }

    @Test fun `running packages of empty output is empty`() =
        assertEquals(emptySet<String>(), Parsers.runningPackages("NAME\n", setOf("com.example.chat")))
}
