package com.bastion.kiosk.appcontrol

import com.bastion.kiosk.provision.AllowedCommand
import com.bastion.kiosk.provision.RefusedCommand
import com.bastion.kiosk.provision.ShellCommand
import com.bastion.kiosk.provision.checkedShell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** contracts/adb-commands.md: exact rendering and package-name validation. */
class AppCommandTest {
    private val pkg = PackageName("com.example.chat")

    @Test fun `get background mode renders exactly`() =
        assertEquals("cmd appops get com.example.chat RUN_ANY_IN_BACKGROUND", AppCommand.GetBackgroundMode(pkg).shell)

    @Test fun `set background mode renders every mode exactly`() {
        assertEquals(
            "cmd appops set com.example.chat RUN_ANY_IN_BACKGROUND ignore",
            AppCommand.SetBackgroundMode(pkg, AppOpMode.IGNORE).shell,
        )
        assertEquals(
            "cmd appops set com.example.chat RUN_ANY_IN_BACKGROUND allow",
            AppCommand.SetBackgroundMode(pkg, AppOpMode.ALLOW).shell,
        )
        assertEquals(
            "cmd appops set com.example.chat RUN_ANY_IN_BACKGROUND default",
            AppCommand.SetBackgroundMode(pkg, AppOpMode.DEFAULT).shell,
        )
    }

    @Test fun `force stop renders exactly`() = assertEquals("am force-stop com.example.chat", AppCommand.ForceStop(pkg).shell)

    @Test fun `the new fixed commands render exactly`() {
        assertEquals("pm grant com.bastion.kiosk android.permission.WRITE_SECURE_SETTINGS", AllowedCommand.GRANT_SECURE_SETTINGS.shell)
        assertEquals("ps -A -o NAME", AllowedCommand.LIST_PROCESSES.shell)
    }

    @Test fun `valid package names are accepted`() {
        listOf("com.example.chat", "a.b", "com.Example_1.app2", "org.mozilla.firefox_beta").forEach { PackageName(it) }
        PackageName("a." + "b".repeat(253))
    }

    @Test fun `unsafe or malformed package names are rejected`() {
        listOf(
            "com.example chat", "com.example;reboot", "com.example&&id", "com.example|sh", "com.\$HOME.app",
            "com.`id`.app", "com.'x'.app", "com.\"x\".app", "com.example\nreboot", "com..example", "1com.example",
            "com.1example", "example", "", ".com.example", "com.example.", "com.ex/ample", "com.ex-ample",
            "a." + "b".repeat(254),
        ).forEach { name ->
            assertThrows(name, IllegalArgumentException::class.java) { PackageName(name) }
        }
    }

    @Test fun `only typed commands pass the socket guard`() {
        assertEquals("ps -A -o NAME", AllowedCommand.LIST_PROCESSES.checkedShell())
        assertEquals("am force-stop com.example.chat", AppCommand.ForceStop(pkg).checkedShell())
        val rogue = object : ShellCommand { override val shell = "reboot" }
        assertThrows(RefusedCommand::class.java) { rogue.checkedShell() }
    }
}
