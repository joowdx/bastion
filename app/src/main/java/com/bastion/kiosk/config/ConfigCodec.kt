package com.bastion.kiosk.config

import com.bastion.kiosk.BuildConfig
import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.schedule.KioskHours
import java.time.DayOfWeek
import java.util.Base64
import java.util.Locale

/** What a configuration file carries (data-model.md ConfigBundle). */
data class ConfigBundle(val config: KioskConfig, val pin: PinHasher.Hashed? = null)

enum class DecodeError { TOO_LARGE, NOT_BASTION, NEWER_VERSION, BAD_VALUE, BAD_PIN }

sealed interface DecodeResult {
    data class Ok(val bundle: ConfigBundle) : DecodeResult
    data class Error(val reason: DecodeError, val key: String? = null) : DecodeResult
}

/**
 * Reads and writes the Bastion configuration file (contracts/config-file.md, research R1).
 * Pure: no Android calls, so every rule here is unit-tested.
 */
object ConfigCodec {
    const val FORMAT = 1
    const val MAX_BYTES = 64 * 1024

    private const val SALT_BYTES = 16
    private const val HASH_BYTES = 32
    private val PACKAGE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    private const val K_FORMAT = "format"
    private const val K_VERSION = "bastion_version" // 004: informational, ignored by decode
    private const val K_MODE = "mode"
    private const val K_APPS = "apps"
    private const val K_FULL_SCREEN = "full_screen"
    private const val K_STATUS_BAR = "status_bar"
    private const val K_BOOT = "boot_behavior"
    private const val K_APPEARANCE = "appearance" // 005: optional, missing means SYSTEM
    private const val K_SHADE_EXIT = "shade_exit" // 009: optional, missing means off
    private const val K_HOURS_ENABLED = "kiosk_hours.enabled" // 009: each optional, missing means default
    private const val K_HOURS_START = "kiosk_hours.start"
    private const val K_HOURS_END = "kiosk_hours.end"
    private const val K_HOURS_DAYS = "kiosk_hours.days"
    private val TIME = Regex("([01][0-9]|2[0-3]):([0-5][0-9])")
    private const val K_PIN_HASH = "pin_hash"
    private const val K_PIN_SALT = "pin_salt"
    private const val K_PIN_ITERATIONS = "pin_iterations"

    /** Boolean settings: file key, getter, setter. */
    private class Flag(
        val key: String,
        val get: (KioskConfig) -> Boolean,
        val set: (KioskConfig, Boolean) -> KioskConfig,
    )

    private val flags = listOf(
        Flag(K_FULL_SCREEN, { it.fullScreen }, { c, v -> c.copy(fullScreen = v) }),
        Flag(K_STATUS_BAR, { it.statusBar }, { c, v -> c.copy(statusBar = v) }),
        hardening("block_safe_boot", { it.blockSafeBoot }, { h, v -> h.copy(blockSafeBoot = v) }),
        hardening("block_factory_reset", { it.blockFactoryReset }, { h, v -> h.copy(blockFactoryReset = v) }),
        hardening("keep_screen_on", { it.keepScreenOn }, { h, v -> h.copy(keepScreenOn = v) }),
        hardening("lock_volume", { it.lockVolume }, { h, v -> h.copy(lockVolume = v) }),
        hardening("block_usb_transfer", { it.blockUsbTransfer }, { h, v -> h.copy(blockUsbTransfer = v) }),
        hardening("block_app_installs", { it.blockAppInstalls }, { h, v -> h.copy(blockAppInstalls = v) }),
        hardening("disable_camera", { it.disableCamera }, { h, v -> h.copy(disableCamera = v) }),
        hardening(
            "block_wifi_bluetooth_changes",
            { it.blockWifiBluetoothChanges },
            { h, v -> h.copy(blockWifiBluetoothChanges = v) },
        ),
        hardening(
            "grant_app_permissions",
            { it.grantAppPermissions },
            { h, v -> h.copy(grantAppPermissions = v) },
        ),
        hardening("quiet_other_apps", { it.quietOtherApps }, { h, v -> h.copy(quietOtherApps = v) }),
        hardening("no_animations", { it.noAnimations }, { h, v -> h.copy(noAnimations = v) }),
        knox("hide_system_bars", { it.hideSystemBars }, { k, v -> k.copy(hideSystemBars = v) }),
        knox("block_multi_window", { it.blockMultiWindow }, { k, v -> k.copy(blockMultiWindow = v) }),
        knox(
            "block_edge_and_task_manager",
            { it.blockEdgeAndTaskManager },
            { k, v -> k.copy(blockEdgeAndTaskManager = v) },
        ),
        knox("block_power_off", { it.blockPowerOff }, { k, v -> k.copy(blockPowerOff = v) }),
        Flag(K_SHADE_EXIT, { it.shadeExit }, { c, v -> c.copy(shadeExit = v) }),
        Flag(K_HOURS_ENABLED, { it.kioskHours.enabled }, { c, v -> c.copy(kioskHours = c.kioskHours.copy(enabled = v)) }),
    )

    private fun hardening(name: String, get: (Hardening) -> Boolean, set: (Hardening, Boolean) -> Hardening) =
        Flag("hardening.$name", { get(it.hardening) }, { c, v -> c.copy(hardening = set(c.hardening, v)) })

    private fun knox(name: String, get: (KnoxOptions) -> Boolean, set: (KnoxOptions, Boolean) -> KnoxOptions) =
        Flag("knox.$name", { get(it.knox) }, { c, v -> c.copy(knox = set(c.knox, v)) })

    fun encode(bundle: ConfigBundle, version: String = BuildConfig.VERSION_NAME): String = buildString {
        val c = bundle.config
        appendLine("# Bastion kiosk configuration. Contains the admin PIN hash: keep private.")
        appendLine("$K_FORMAT=$FORMAT")
        appendLine("$K_VERSION=$version")
        appendLine("$K_MODE=${c.mode.name}")
        appendLine("$K_APPS=${c.allowedPackages.joinToString(",")}")
        appendLine("$K_BOOT=${c.bootBehavior.name}")
        appendLine("$K_APPEARANCE=${c.appearance.name}")
        flags.forEach { appendLine("${it.key}=${it.get(c)}") }
        appendLine("$K_HOURS_START=${time(c.kioskHours.start)}")
        appendLine("$K_HOURS_END=${time(c.kioskHours.end)}")
        appendLine("$K_HOURS_DAYS=${c.kioskHours.days.sorted().joinToString(",") { day(it) }}")
        bundle.pin?.let {
            appendLine("$K_PIN_HASH=${it.hash}")
            appendLine("$K_PIN_SALT=${it.salt}")
            appendLine("$K_PIN_ITERATIONS=${PinHasher.ITERATIONS}")
        }
    }

    fun decode(text: String): DecodeResult {
        if (text.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return DecodeResult.Error(DecodeError.TOO_LARGE)

        val values = LinkedHashMap<String, String>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val eq = line.indexOf('=')
            if (eq <= 0) return DecodeResult.Error(DecodeError.NOT_BASTION)
            val key = line.substring(0, eq).trim()
            if (values.put(key, line.substring(eq + 1).trim()) != null) {
                return DecodeResult.Error(DecodeError.BAD_VALUE, key)
            }
        }

        val format = values[K_FORMAT]?.toIntOrNull() ?: return DecodeResult.Error(DecodeError.NOT_BASTION)
        if (format > FORMAT) return DecodeResult.Error(DecodeError.NEWER_VERSION)
        if (format < 1) return DecodeResult.Error(DecodeError.NOT_BASTION)

        var config = KioskConfig()
        values[K_MODE]?.let { v ->
            val mode = KioskMode.entries.firstOrNull { it.name == v } ?: return bad(K_MODE)
            config = config.copy(mode = mode)
        }
        values[K_BOOT]?.let { v ->
            val boot = BootBehavior.entries.firstOrNull { it.name == v } ?: return bad(K_BOOT)
            config = config.copy(bootBehavior = boot)
        }
        values[K_APPEARANCE]?.let { v ->
            val appearance = Appearance.entries.firstOrNull { it.name == v } ?: return bad(K_APPEARANCE)
            config = config.copy(appearance = appearance)
        }
        values[K_APPS]?.let { v ->
            val apps = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (apps.any { !PACKAGE.matches(it) }) return bad(K_APPS)
            config = config.copy(allowedPackages = apps)
        }
        for (flag in flags) {
            val v = values[flag.key] ?: continue
            val b = when (v) {
                "true" -> true
                "false" -> false
                else -> return bad(flag.key)
            }
            config = flag.set(config, b)
        }
        values[K_HOURS_START]?.let { v ->
            config = config.copy(kioskHours = config.kioskHours.copy(start = minutes(v) ?: return bad(K_HOURS_START)))
        }
        values[K_HOURS_END]?.let { v ->
            config = config.copy(kioskHours = config.kioskHours.copy(end = minutes(v) ?: return bad(K_HOURS_END)))
        }
        values[K_HOURS_DAYS]?.let { v ->
            val days = v.split(',').map { n -> DayOfWeek.entries.firstOrNull { day(it) == n.trim() } ?: return bad(K_HOURS_DAYS) }
            config = config.copy(kioskHours = config.kioskHours.copy(days = days.toSet()))
        }
        // FR-013: an invalid schedule is a bad value, on or off. Times are already in range here.
        with(config.kioskHours) {
            if (days.isEmpty()) return bad(K_HOURS_DAYS)
            if (!isValid()) return bad(K_HOURS_END)
        }

        val pin = when (val p = decodePin(values)) {
            is PinField.Absent -> null
            is PinField.Present -> p.hashed
            is PinField.Bad -> return DecodeResult.Error(DecodeError.BAD_PIN)
        }
        return DecodeResult.Ok(ConfigBundle(config, pin))
    }

    private sealed interface PinField {
        data object Absent : PinField
        data object Bad : PinField
        data class Present(val hashed: PinHasher.Hashed) : PinField
    }

    private fun decodePin(values: Map<String, String>): PinField {
        val hash = values[K_PIN_HASH]
        val salt = values[K_PIN_SALT]
        val iterations = values[K_PIN_ITERATIONS]
        if (hash == null && salt == null && iterations == null) return PinField.Absent
        if (hash == null || salt == null || iterations == null) return PinField.Bad
        if (iterations.toIntOrNull() != PinHasher.ITERATIONS) return PinField.Bad
        if (decodedSize(hash) != HASH_BYTES || decodedSize(salt) != SALT_BYTES) return PinField.Bad
        return PinField.Present(PinHasher.Hashed(hash, salt))
    }

    private fun decodedSize(b64: String): Int =
        try {
            Base64.getDecoder().decode(b64).size
        } catch (_: IllegalArgumentException) {
            -1
        }

    /** Minutes after midnight as `HH:MM`. */
    private fun time(minutes: Int) = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

    /** Strict `HH:MM`, 00:00 to 23:59; null for anything else. */
    private fun minutes(v: String): Int? =
        TIME.matchEntire(v)?.let { m -> m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt() }

    /** `mon`, `tue`, … as in the file (data-model.md KioskHours.days). */
    private fun day(d: DayOfWeek) = d.name.take(3).lowercase()

    private fun bad(key: String) = DecodeResult.Error(DecodeError.BAD_VALUE, key)
}
