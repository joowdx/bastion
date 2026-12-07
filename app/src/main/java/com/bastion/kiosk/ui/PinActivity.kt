package com.bastion.kiosk.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.R
import com.bastion.kiosk.auth.AdminSession
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.ui.admin.TwoPaneWidth
import com.bastion.kiosk.ui.components.PrimaryButton
import com.bastion.kiosk.ui.components.TextAction
import com.bastion.kiosk.ui.theme.BastionShapes
import com.bastion.kiosk.ui.theme.BastionTheme
import com.bastion.kiosk.ui.theme.rememberAnimationsEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews

/** PIN prompt (FR-008, FR-009). On success opens the admin screen; kiosk keeps running. */
open class PinActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = BastionApp.from(this)
        setContent {
            BastionTheme {
                Surface(Modifier.fillMaxSize()) {
                    PinPad(
                        onSubmit = { pin -> check(app, pin) },
                        onCancel = { cancel() },
                    )
                }
            }
        }
    }

    private suspend fun check(app: BastionApp, pin: String): String? {
        val now = System.currentTimeMillis()
        val hashed = app.store.pinHash()
        if (hashed == null) { // no PIN set yet: nothing to protect
            unlocked()
            return null
        }
        val correct = PinHasher.verify(pin, hashed)
        val (result, next) = PinGate.attempt(app.store.attempts(), correct, now)
        app.store.setAttempts(next)
        return when (result) {
            PinGate.Result.Ok -> { unlocked(); null }
            is PinGate.Result.Wrong -> "Wrong PIN. ${result.remainingBeforeLockout} tries left."
            is PinGate.Result.LockedOut -> "LOCKED:${result.untilMillis}"
        }
    }

    private fun unlocked() {
        AdminSession.unlock()
        openAdmin()
        finish()
    }

    /** Opens the admin screen after a correct PIN; the session entry keeps it in the kiosk task. */
    protected open fun openAdmin() {
        AdminActivity.open(this, unlocked = true)
    }

    /** Cancel on the PIN pad. */
    protected open fun cancel() {
        finish()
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
 * area, a 3×4 keypad of large round keys in the lower half. Side by side at [TwoPaneWidth].
 */
@Composable
private fun PinPad(onSubmit: suspend (String) -> String?, onCancel: () -> Unit, initialLockedUntil: Long = 0L) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var lockedUntil by remember { mutableLongStateOf(initialLockedUntil) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val animate = rememberAnimationsEnabled()
    val shake = remember { Animatable(0f) }

    LaunchedEffect(lockedUntil) {
        while (now < lockedUntil) { delay(500); now = System.currentTimeMillis() }
    }
    val locked = now < lockedUntil

    fun submit() = scope.launch {
        val m = onSubmit(pin)
        pin = ""
        if (m != null && m.startsWith("LOCKED:")) {
            lockedUntil = m.removePrefix("LOCKED:").toLong()
            now = System.currentTimeMillis()
            message = null
        } else {
            message = m
        }
        if (m != null) {
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            if (animate) {
                for (x in listOf(-16f, 16f, -12f, 12f, -6f, 6f, 0f)) shake.animateTo(x, tween(40))
            }
        }
    }

    val status = when {
        locked -> "Try again in ${((lockedUntil - now) / 1000) + 1} s"
        else -> message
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
                status ?: " ",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }

    val keypad = @Composable { modifier: Modifier ->
        Column(
            modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
        ) {
            Column(
                Modifier.alpha(if (locked) 0.38f else 1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                listOf("123", "456", "789").forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        row.forEach { d -> DigitKey(d.toString(), !locked) { if (pin.length < 8) pin += d } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.sizeIn(minWidth = KeySize, minHeight = KeySize), contentAlignment = Alignment.Center) {
                        TextAction("Cancel", onCancel)
                    }
                    DigitKey("0", !locked) { if (pin.length < 8) pin += "0" }
                    Key(enabled = !locked && pin.isNotEmpty(), description = "Backspace", onClick = { pin = pin.dropLast(1) }) {
                        Icon(painterResource(R.drawable.ic_backspace), contentDescription = null)
                    }
                }
            }
            PrimaryButton(
                "Unlock",
                { submit() },
                Modifier.width(KeySize * 3 + 40.dp).padding(top = 12.dp),
                enabled = !locked && PinGate.isValidPin(pin),
            )
        }
    }

    // Both layouts scroll when the text is too large to fit (FR-036): at 200 % font on a
    // short screen the keypad can't shrink, so it moves instead of clipping.
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (maxWidth >= TwoPaneWidth) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                viewing(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                keypad(Modifier.weight(1f).verticalScroll(rememberScrollState()))
            }
        } else {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                viewing(Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 24.dp))
                keypad(Modifier.fillMaxWidth())
            }
        }
    }
}

private val KeySize = 72.dp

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
private fun DigitKey(digit: String, enabled: Boolean, onClick: () -> Unit) {
    Key(enabled = enabled, onClick = onClick) {
        Text(digit, style = MaterialTheme.typography.headlineMedium)
    }
}

/** A 72 dp round tonal key. Disabled keys keep their colours; the keypad dims as a whole. */
@Composable
private fun Key(enabled: Boolean, onClick: () -> Unit, description: String? = null, content: @Composable () -> Unit) {
    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.primary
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
        modifier = Modifier.size(KeySize).then(
            if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
        ),
    ) { content() }
}

@DarkPreviews @Composable
private fun PinDark() = PreviewTheme(true) { PinPad({ null }, {}) }

@LightPreview @Composable
private fun PinLight() = PreviewTheme(false) { PinPad({ null }, {}) }

@DarkPreviews @Composable
private fun PinLockedDark() = PreviewTheme(true) { PinPad({ null }, {}, System.currentTimeMillis() + 30_000) }

@LightPreview @Composable
private fun PinLockedLight() = PreviewTheme(false) { PinPad({ null }, {}, System.currentTimeMillis() + 30_000) }
