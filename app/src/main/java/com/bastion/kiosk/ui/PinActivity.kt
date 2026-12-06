package com.bastion.kiosk.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.auth.AdminSession
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.ui.theme.BastionTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** PIN prompt (FR-008, FR-009). On success opens the admin screen; kiosk keeps running. */
class PinActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = BastionApp.from(this)
        setContent {
            BastionTheme {
                Surface(Modifier.fillMaxSize()) {
                    PinPad(
                        onSubmit = { pin -> check(app, pin) },
                        onCancel = { finish() },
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
        AdminActivity.open(this, unlocked = true)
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

@Composable
private fun PinPad(onSubmit: suspend (String) -> String?, onCancel: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()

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
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Admin PIN", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        Text("●".repeat(pin.length).ifEmpty { " " }, fontSize = 32.sp, letterSpacing = 8.sp)
        Spacer(Modifier.height(8.dp))
        val status = when {
            locked -> "Too many tries. Wait ${((lockedUntil - now) / 1000) + 1} s."
            else -> message ?: " "
        }
        Text(status, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(16.dp))
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "OK"))
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { k ->
                    FilledTonalButton(
                        enabled = !locked && (k != "OK" || PinGate.isValidPin(pin)),
                        onClick = {
                            when (k) {
                                "⌫" -> pin = pin.dropLast(1)
                                "OK" -> submit()
                                else -> if (pin.length < 8) pin += k
                            }
                        },
                        modifier = Modifier.size(80.dp).padding(4.dp),
                    ) { Text(k, fontSize = 22.sp) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
}
