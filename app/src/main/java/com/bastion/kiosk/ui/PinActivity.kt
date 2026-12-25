package com.bastion.kiosk.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.R
import com.bastion.kiosk.auth.AdminSession
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.auth.PinText
import com.bastion.kiosk.config.orOnIoError
import com.bastion.kiosk.ui.components.PrimaryButton
import com.bastion.kiosk.ui.components.TextAction
import com.bastion.kiosk.ui.theme.BastionShapes
import com.bastion.kiosk.ui.theme.BastionTheme
import com.bastion.kiosk.ui.theme.rememberAnimationsEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews

/** PIN prompt (FR-008, FR-009). On success opens the admin screen; kiosk keeps running. */
open class PinActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = BastionApp.from(this)
        onBackPressedDispatcher.addCallback(this) { cancel() }
        setContent {
            BastionTheme {
                Surface(Modifier.fillMaxSize()) {
                    PinPad(
                        onSubmit = { pin -> check(app, pin) },
                        onCancel = { cancel() },
                        storedLockout = { app.pinAttempts.lockedUntil(System.currentTimeMillis()) },
                    )
                }
            }
        }
    }

    private suspend fun check(app: BastionApp, pin: String): PinGate.Result {
        // No PIN set yet: nothing to protect.
        val hashed = app.store.pinHash()
        val result = if (hashed == null) {
            PinGate.Result.Ok
        } else {
            val correct = withContext(Dispatchers.Default) { PinHasher.verify(pin, hashed) }
            app.pinAttempts.attempt(correct, System.currentTimeMillis())
        }
        if (result == PinGate.Result.Ok) unlocked()
        return result
    }

    private fun unlocked() {
        if (isFinishing) return // cancelled while the PIN was being checked
        AdminSession.unlock()
        openAdmin()
        finish()
    }

    /** Opens the admin screen after a correct PIN; the session entry keeps it in the kiosk task. */
    protected open fun openAdmin() {
        AdminActivity.open(this, unlocked = true)
    }

    /** Cancel on the PIN pad, and Back. */
    protected open fun cancel() {
        val app = BastionApp.from(this)
        app.scope.launch {
            // This screen must close even when the settings can't be read.
            val locked = orOnIoError(false, "Bastion.Pin", "PIN state") {
                AdminSession.needsPin(app.store.hasPin.first())
            }
            if (locked) AdminActivity.closeAll()
            finish()
        }
    }

    companion object {
        fun open(context: Context) {
            context.startActivity(
                Intent(context, PinActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
    }
}

/**
 * The PIN screen (research R10; FR-005, FR-027, FR-028): "Admin PIN" and the dots in the viewing
 * area, a 3×4 keypad of large round keys in the lower half or beside it ([pinLayout]).
 */
@Composable
private fun PinPad(
    onSubmit: suspend (String) -> PinGate.Result,
    onCancel: () -> Unit,
    storedLockout: suspend () -> Long? = { null },
    initialLockedUntil: Long = 0L,
) {
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var lockedUntil by remember { mutableLongStateOf(initialLockedUntil) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val animate = rememberAnimationsEnabled()
    val shake = remember { Animatable(0f) }

    fun lock(until: Long) {
        pin = ""
        message = null
        now = System.currentTimeMillis()
        lockedUntil = until
    }

    LaunchedEffect(Unit) { storedLockout()?.let { lock(it) } }
    LaunchedEffect(lockedUntil) {
        if (now >= lockedUntil) return@LaunchedEffect
        while (now < lockedUntil) { delay(500); now = System.currentTimeMillis() }
        message = LOCK_ENDED
    }
    val locked = now < lockedUntil

    fun submit() {
        if (busy || locked) return
        // Set before launching, so a double tap can't check the PIN twice.
        busy = true
        val entered = pin
        scope.launch {
            val result = try {
                onSubmit(entered)
            } finally {
                pin = ""
                busy = false
            }
            when (result) {
                PinGate.Result.Ok -> return@launch
                is PinGate.Result.Wrong -> message = PinText.wrong(result.remainingBeforeLockout)
                is PinGate.Result.LockedOut -> lock(result.untilMillis)
            }
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            if (animate) {
                for (x in listOf(-16f, 16f, -12f, 12f, -6f, 6f, 0f)) shake.animateTo(x, tween(40))
            }
        }
    }

    val viewing = @Composable { modifier: Modifier ->
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                "Admin PIN",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Dots(
                count = pin.length,
                modifier = Modifier
                    .padding(top = 24.dp)
                    .offset { IntOffset(shake.value.dp.roundToPx(), 0) },
            )
            Text(
                if (locked) "Too many wrong PINs." else message ?: " ",
                style = MaterialTheme.typography.bodyLarge,
                color = if (!locked && message == LOCK_ENDED) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            // Outside the live region: it changes every second, and TalkBack would read each one.
            if (locked) {
                Text(
                    PinText.wait(lockedUntil, now),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    val unlock = @Composable {
        PrimaryButton(
            "Unlock",
            { submit() },
            Modifier.width(PinKeypadWidth).padding(top = 12.dp),
            enabled = !locked && PinGate.isValidPin(pin),
            busy = busy,
            busyLabel = "Checking the PIN",
        )
    }

    val keypad = @Composable { modifier: Modifier, key: Dp ->
        // Cancel stays at full strength while locked: it still works.
        val dim = Modifier.alpha(if (locked) 0.38f else 1f)
        val enabled = !locked && !busy
        Column(modifier, verticalArrangement = Arrangement.spacedBy(PinKeyGap)) {
            listOf("123", "456", "789").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(PinColumnGap)) {
                    row.forEach { d -> DigitKey(d.toString(), enabled, key, dim) { if (pin.length < 8) pin += d } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PinColumnGap), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.sizeIn(minWidth = PinKeySize, minHeight = key), contentAlignment = Alignment.Center) {
                    TextAction("Cancel", onCancel)
                }
                DigitKey("0", enabled, key, dim) { if (pin.length < 8) pin += "0" }
                Key(
                    enabled = enabled && pin.isNotEmpty(),
                    size = key,
                    modifier = dim,
                    description = "Backspace",
                    onClick = { pin = pin.dropLast(1) },
                ) {
                    Icon(painterResource(R.drawable.ic_backspace), contentDescription = null)
                }
            }
        }
    }

    // Every layout scrolls when the text is too large to fit (FR-036): at 200 % font on a
    // short screen the keypad can't shrink any more, so it moves instead of clipping.
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val (arrangement, key) = pinLayout(maxWidth, maxHeight)
        val keypadAndUnlock = @Composable { modifier: Modifier ->
            Column(
                modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PinKeyGap, Alignment.Bottom),
            ) {
                keypad(Modifier, key)
                unlock()
            }
        }
        when (arrangement) {
            PinArrangement.STACKED -> Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                viewing(Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 24.dp))
                keypadAndUnlock(Modifier.fillMaxWidth())
            }
            PinArrangement.SIDE_BY_SIDE -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                viewing(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                keypadAndUnlock(Modifier.weight(1f).verticalScroll(rememberScrollState()))
            }
            PinArrangement.SHORT -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    viewing(Modifier)
                    unlock()
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = ShortPinPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { keypad(Modifier, key) }
            }
        }
    }
}

private const val LOCK_ENDED = "You can enter the PIN again."

/** One dot per entered digit; the digits themselves are never shown or announced. */
@Composable
private fun Dots(count: Int, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurface
    val description = if (count == 0) "No digits entered" else "$count digits entered"
    Row(
        modifier.height(20.dp).clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { Canvas(Modifier.size(14.dp)) { drawCircle(color) } }
    }
}

@Composable
private fun DigitKey(digit: String, enabled: Boolean, size: Dp, modifier: Modifier, onClick: () -> Unit) {
    Key(enabled = enabled, size = size, modifier = modifier, onClick = onClick) {
        Text(digit, style = MaterialTheme.typography.headlineMedium)
    }
}

/** A round tonal key in the middle of its column. Disabled keys keep their colours; the caller dims them while locked. */
@Composable
private fun Key(
    enabled: Boolean,
    size: Dp,
    modifier: Modifier,
    onClick: () -> Unit,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.primary
    Box(Modifier.width(PinKeySize), contentAlignment = Alignment.Center) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            shape = BastionShapes.Key,
            contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = container,
                contentColor = onContainer,
                disabledContainerColor = container,
                disabledContentColor = onContainer,
            ),
            modifier = modifier.size(size).then(
                if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
            ),
        ) { content() }
    }
}

private val previewLock get() = System.currentTimeMillis() + 200_000

@DarkPreviews @Composable
private fun PinDark() = PreviewTheme(true) { PinPad({ PinGate.Result.Ok }, {}) }

@LightPreview @Composable
private fun PinLight() = PreviewTheme(false) { PinPad({ PinGate.Result.Ok }, {}) }

@DarkPreviews @Composable
private fun PinLockedDark() = PreviewTheme(true) { PinPad({ PinGate.Result.Ok }, {}, initialLockedUntil = previewLock) }

@LightPreview @Composable
private fun PinLockedLight() = PreviewTheme(false) { PinPad({ PinGate.Result.Ok }, {}, initialLockedUntil = previewLock) }

@Preview(widthDp = 740, heightDp = 336) @Composable
private fun PinShort() = PreviewTheme(true) { PinPad({ PinGate.Result.Ok }, {}, initialLockedUntil = previewLock) }
