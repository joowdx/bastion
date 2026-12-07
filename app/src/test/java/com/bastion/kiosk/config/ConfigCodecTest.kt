package com.bastion.kiosk.config

import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.schedule.KioskHours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.util.Base64

class ConfigCodecTest {
    private val custom = KioskConfig(
        mode = KioskMode.MULTI_APP,
        allowedPackages = listOf("com.shop.menu", "com.shop.pay"),
        fullScreen = false,
        statusBar = true,
        bootBehavior = BootBehavior.ALWAYS_KIOSK,
        hardening = Hardening(
            blockSafeBoot = false,
            blockFactoryReset = false,
            keepScreenOn = false,
            lockVolume = true,
            blockUsbTransfer = true,
            blockAppInstalls = true,
            disableCamera = true,
            blockWifiBluetoothChanges = true,
            grantAppPermissions = true,
            quietOtherApps = true,
            noAnimations = true,
        ),
        knox = KnoxOptions(
            hideSystemBars = false,
            blockMultiWindow = false,
            blockEdgeAndTaskManager = false,
            blockPowerOff = true,
        ),
        shadeExit = true,
        kioskHours = KioskHours(
            enabled = true,
            start = 22 * 60 + 30,
            end = 6 * 60 + 5,
            days = setOf(DayOfWeek.SUNDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
        ),
    )
    private val pin = PinHasher.Hashed(b64(32), b64(16))

    private fun b64(n: Int) = Base64.getEncoder().encodeToString(ByteArray(n) { it.toByte() })
    private fun ok(text: String) = (ConfigCodec.decode(text) as DecodeResult.Ok).bundle
    private fun err(text: String) = ConfigCodec.decode(text) as DecodeResult.Error
    private fun lines(bundle: ConfigBundle) = ConfigCodec.encode(bundle).lines().filter { it.isNotBlank() }

    // --- US1: encode ---

    @Test fun `encode writes every setting with its value`() {
        val text = ConfigCodec.encode(ConfigBundle(custom))
        listOf(
            "format=1", "mode=MULTI_APP", "apps=com.shop.menu,com.shop.pay", "full_screen=false",
            "status_bar=true", "boot_behavior=ALWAYS_KIOSK",
            "hardening.block_safe_boot=false", "hardening.block_factory_reset=false",
            "hardening.keep_screen_on=false", "hardening.lock_volume=true",
            "hardening.block_usb_transfer=true", "hardening.block_app_installs=true",
            "hardening.disable_camera=true", "hardening.block_wifi_bluetooth_changes=true",
            "hardening.quiet_other_apps=true", "hardening.no_animations=true",
            "knox.hide_system_bars=false", "knox.block_multi_window=false",
            "knox.block_edge_and_task_manager=false", "knox.block_power_off=true",
            "shade_exit=true", "kiosk_hours.enabled=true", "kiosk_hours.start=22:30",
            "kiosk_hours.end=06:05", "kiosk_hours.days=fri,sat,sun",
        ).forEach { assertTrue("missing $it", text.lines().contains(it)) }
    }

    @Test fun `encode starts with the private-file comment then the format`() {
        val l = lines(ConfigBundle(custom))
        assertTrue(l[0].startsWith("#"))
        assertTrue(l[0].contains("keep private"))
        assertEquals("format=1", l[1])
    }

    // --- 004 US2: version line ---

    @Test fun `encode writes the bastion version after the format`() {
        val l = ConfigCodec.encode(ConfigBundle(custom), version = "0.4.0").lines().filter { it.isNotBlank() }
        assertEquals("format=1", l[1])
        assertEquals("bastion_version=0.4.0", l[2])
        val dev = ConfigCodec.encode(ConfigBundle(custom), version = "dev")
        assertTrue(dev.lines().contains("bastion_version=dev"))
    }

    @Test fun `the version line does not change what is decoded`() {
        val without = ConfigCodec.encode(ConfigBundle(custom, pin)).lines()
            .filterNot { it.startsWith("bastion_version=") }.joinToString("\n")
        val with = without.replace("format=1", "format=1\nbastion_version=9.9.9")
        assertEquals(ok(without), ok(with))
        assertEquals(ConfigBundle(custom, pin), ok(with))
    }

    @Test fun `pin lines appear only when a pin is set`() {
        assertFalse(ConfigCodec.encode(ConfigBundle(custom)).contains("pin_"))
        val text = ConfigCodec.encode(ConfigBundle(custom, pin))
        assertTrue(text.contains("pin_hash=${pin.hash}"))
        assertTrue(text.contains("pin_salt=${pin.salt}"))
        assertTrue(text.contains("pin_iterations=${PinHasher.ITERATIONS}"))
    }

    @Test fun `encode never writes device state or the knox license`() {
        val keys = lines(ConfigBundle(custom, pin)).filterNot { it.startsWith("#") }.map { it.substringBefore('=') }
        listOf("active", "changed_at", "previous_launcher", "knox_license_key", "knox_status", "failed_attempts", "lockout_until", "pin")
            .forEach { assertFalse("leaked $it", it in keys) }
        // 006: the restriction record, the stored adb key and run status are device state too.
        listOf("restricted", "animation_scales", "previous_connection_time", "debugging_on_since", "adb_key", "failed_apps")
            .forEach { assertFalse("leaked $it", it in keys) }
    }

    // --- US2: decode ---

    @Test fun `round trip keeps every setting`() {
        assertEquals(ConfigBundle(custom), ok(ConfigCodec.encode(ConfigBundle(custom))))
        assertEquals(ConfigBundle(custom, pin), ok(ConfigCodec.encode(ConfigBundle(custom, pin))))
        assertEquals(ConfigBundle(KioskConfig()), ok(ConfigCodec.encode(ConfigBundle(KioskConfig()))))
    }

    @Test fun `missing keys take the defaults`() {
        assertEquals(ConfigBundle(KioskConfig()), ok("format=1"))
        assertEquals(KioskConfig(statusBar = true), ok("format=1\nstatus_bar=true").config)
    }

    @Test fun `unknown keys, comments, blank lines and spaces are ignored`() {
        val b = ok("# hi\n\n  format = 1 \nfuture.setting=42\n mode = MULTI_APP\napps= a.b , c.d ,\n")
        assertEquals(KioskMode.MULTI_APP, b.config.mode)
        assertEquals(listOf("a.b", "c.d"), b.config.allowedPackages)
        assertNull(b.pin)
    }

    @Test fun `windows line endings are accepted`() {
        assertEquals(KioskMode.MULTI_APP, ok("format=1\r\nmode=MULTI_APP\r\n").config.mode)
    }

    // --- US3: rejections ---

    @Test fun `files over 64 KB are too large`() {
        val big = "format=1\n" + "#".repeat(ConfigCodec.MAX_BYTES)
        assertEquals(DecodeError.TOO_LARGE, err(big).reason)
    }

    @Test fun `size is counted in bytes not characters`() {
        val multiByte = "format=1\n#" + "é".repeat(ConfigCodec.MAX_BYTES / 2)
        assertEquals(DecodeError.TOO_LARGE, err(multiByte).reason)
    }

    @Test fun `non bastion files are rejected`() {
        assertEquals(DecodeError.NOT_BASTION, err("").reason)
        assertEquals(DecodeError.NOT_BASTION, err("hello world").reason)
        assertEquals(DecodeError.NOT_BASTION, err("\u0089PNG\r\n\u001a\n").reason)
        assertEquals(DecodeError.NOT_BASTION, err("mode=SINGLE_APP").reason)
        assertEquals(DecodeError.NOT_BASTION, err("format=abc").reason)
        assertEquals(DecodeError.NOT_BASTION, err("format=0").reason)
    }

    @Test fun `newer formats are rejected`() {
        assertEquals(DecodeError.NEWER_VERSION, err("format=2").reason)
    }

    @Test fun `bad values name the key`() {
        assertEquals(DecodeResult.Error(DecodeError.BAD_VALUE, "mode"), err("format=1\nmode=KIOSK"))
        assertEquals(DecodeResult.Error(DecodeError.BAD_VALUE, "boot_behavior"), err("format=1\nboot_behavior=never"))
        assertEquals(DecodeResult.Error(DecodeError.BAD_VALUE, "full_screen"), err("format=1\nfull_screen=yes"))
        assertEquals(DecodeResult.Error(DecodeError.BAD_VALUE, "knox.block_power_off"), err("format=1\nknox.block_power_off=1"))
        assertEquals(DecodeResult.Error(DecodeError.BAD_VALUE, "apps"), err("format=1\napps=com.ok.app,not a package"))
        assertEquals(DecodeResult.Error(DecodeError.BAD_VALUE, "apps"), err("format=1\napps=nodots"))
    }

    @Test fun `repeated keys are rejected`() {
        assertEquals(DecodeResult.Error(DecodeError.BAD_VALUE, "mode"), err("format=1\nmode=MULTI_APP\nmode=SINGLE_APP"))
    }

    @Test fun `damaged pin fields are rejected`() {
        val it = "pin_iterations=${PinHasher.ITERATIONS}"
        listOf(
            "pin_hash=${pin.hash}",
            "pin_hash=${pin.hash}\npin_salt=${pin.salt}",
            "pin_salt=${pin.salt}\n$it",
            "pin_hash=!!notbase64!!\npin_salt=${pin.salt}\n$it",
            "pin_hash=${b64(31)}\npin_salt=${pin.salt}\n$it",
            "pin_hash=${pin.hash}\npin_salt=${b64(8)}\n$it",
            "pin_hash=${pin.hash}\npin_salt=${pin.salt}\npin_iterations=1000",
        ).forEach { assertEquals(it, DecodeError.BAD_PIN, err("format=1\n$it").reason) }
    }

    @Test fun `a real pin hash survives the round trip and still verifies`() {
        val real = PinHasher.hash("4821")
        val decoded = ok(ConfigCodec.encode(ConfigBundle(custom, real))).pin!!
        assertTrue(PinHasher.verify("4821", decoded))
        assertFalse(PinHasher.verify("0000", decoded))
    }
    // --- 005: appearance (contracts/config-file-appearance.md) ---

    @Test fun `appearance round trips for every value`() {
        Appearance.entries.forEach { a ->
            val c = custom.copy(appearance = a)
            val text = ConfigCodec.encode(ConfigBundle(c))
            assertTrue(text.lines().contains("appearance=${a.name}"))
            assertEquals(c, ok(text).config)
        }
    }

    @Test fun `a file without appearance decodes as system with everything else equal`() {
        val c = custom.copy(appearance = Appearance.DARK)
        val old = ConfigCodec.encode(ConfigBundle(c, pin)).lines()
            .filterNot { it.startsWith("appearance=") }.joinToString("\n")
        val b = ok(old)
        assertEquals(Appearance.SYSTEM, b.config.appearance)
        assertEquals(c.copy(appearance = Appearance.SYSTEM), b.config)
        assertEquals(pin, b.pin)
    }

    @Test fun `appearance values must be exact`() {
        listOf("dark", "BLUE", "").forEach { v ->
            val e = err("format=1\nappearance=$v")
            assertEquals(v, DecodeError.BAD_VALUE, e.reason)
            assertEquals(v, "appearance", e.key)
        }
    }

    @Test fun `a duplicate appearance key is rejected`() {
        val e = err("format=1\nappearance=DARK\nappearance=LIGHT")
        assertEquals(DecodeError.BAD_VALUE, e.reason)
        assertEquals("appearance", e.key)
    }

    // --- 009: shade exit and kiosk hours (data-model.md KioskConfig) ---

    @Test fun `shade exit and kiosk hours round trip`() {
        assertEquals(custom, ok(ConfigCodec.encode(ConfigBundle(custom))).config)
        listOf(
            KioskHours(),
            KioskHours(enabled = true),
            KioskHours(start = 0, end = 1439, days = DayOfWeek.entries.toSet()),
            KioskHours(enabled = true, start = 1439, end = 0, days = setOf(DayOfWeek.MONDAY)),
        ).forEach { h ->
            listOf(true, false).forEach { shade ->
                val c = KioskConfig(shadeExit = shade, kioskHours = h)
                assertEquals("$h $shade", c, ok(ConfigCodec.encode(ConfigBundle(c))).config)
            }
        }
    }

    @Test fun `days are written monday first whatever the set order`() {
        val c = KioskConfig(kioskHours = KioskHours(days = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)))
        assertTrue(ConfigCodec.encode(ConfigBundle(c)).lines().contains("kiosk_hours.days=mon,wed,sun"))
        assertTrue(ConfigCodec.encode(ConfigBundle(KioskConfig())).lines().contains("kiosk_hours.days=mon,tue,wed,thu,fri"))
    }

    @Test fun `a file without the 009 keys decodes to the defaults with everything else equal`() {
        val old = ConfigCodec.encode(ConfigBundle(custom, pin)).lines()
            .filterNot { it.startsWith("shade_exit=") || it.startsWith("kiosk_hours.") }.joinToString("\n")
        val b = ok(old)
        assertFalse(b.config.shadeExit)
        assertEquals(KioskHours(), b.config.kioskHours)
        assertEquals(custom.copy(shadeExit = false, kioskHours = KioskHours()), b.config)
        assertEquals(pin, b.pin)
    }

    @Test fun `some kiosk hours keys alone fill the rest from the defaults`() {
        assertEquals(KioskHours(enabled = true), ok("format=1\nkiosk_hours.enabled=true").config.kioskHours)
        assertEquals(KioskHours(start = 7 * 60), ok("format=1\nkiosk_hours.start=07:00").config.kioskHours)
        assertEquals(KioskHours(days = setOf(DayOfWeek.SATURDAY)), ok("format=1\nkiosk_hours.days=sat").config.kioskHours)
    }

    @Test fun `bad times are decode errors that name the key`() {
        listOf("25:00", "24:00", "12:60", "7:00", "0700", "", "noon", "-1:00").forEach { v ->
            assertEquals(v, DecodeResult.Error(DecodeError.BAD_VALUE, "kiosk_hours.start"), err("format=1\nkiosk_hours.start=$v"))
            assertEquals(v, DecodeResult.Error(DecodeError.BAD_VALUE, "kiosk_hours.end"), err("format=1\nkiosk_hours.end=$v"))
        }
    }

    @Test fun `unknown or empty day lists are decode errors`() {
        listOf("", "mon,funday", "Mon", "monday", "mon,,tue", ",").forEach { v ->
            assertEquals(v, DecodeResult.Error(DecodeError.BAD_VALUE, "kiosk_hours.days"), err("format=1\nkiosk_hours.days=$v"))
        }
    }

    @Test fun `start equal to end is a decode error, on or off`() {
        assertEquals(
            DecodeResult.Error(DecodeError.BAD_VALUE, "kiosk_hours.end"),
            err("format=1\nkiosk_hours.start=09:00\nkiosk_hours.end=09:00"),
        )
        assertEquals(
            DecodeResult.Error(DecodeError.BAD_VALUE, "kiosk_hours.end"),
            err("format=1\nkiosk_hours.enabled=true\nkiosk_hours.start=18:00"),
        )
    }

    @Test fun `bad 009 booleans name the key`() {
        assertEquals(DecodeResult.Error(DecodeError.BAD_VALUE, "shade_exit"), err("format=1\nshade_exit=yes"))
        assertEquals(DecodeResult.Error(DecodeError.BAD_VALUE, "kiosk_hours.enabled"), err("format=1\nkiosk_hours.enabled=1"))
    }

    @Test fun `schedule state is never written`() {
        val keys = lines(ConfigBundle(custom, pin)).filterNot { it.startsWith("#") }.map { it.substringBefore('=') }
        assertTrue(keys.none { it.startsWith("schedule") || "hold" in it || "skipped" in it || "until" in it })
        assertEquals(
            setOf("kiosk_hours.enabled", "kiosk_hours.start", "kiosk_hours.end", "kiosk_hours.days"),
            keys.filter { it.startsWith("kiosk_hours.") }.toSet(),
        )
    }
}
