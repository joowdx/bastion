package com.bastion.kiosk.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Invisible top-left target: 5 taps within 3 s opens the PIN prompt (FR-008). */
@Composable
fun CornerTaps(modifier: Modifier = Modifier, onTriggered: () -> Unit) {
    val taps = remember { ArrayDeque<Long>() }
    Box(
        modifier
            .size(72.dp)
            .pointerInput(Unit) {
                detectTapGestures {
                    val now = System.currentTimeMillis()
                    taps.addLast(now)
                    while (taps.isNotEmpty() && now - taps.first() > 3_000) taps.removeFirst()
                    if (taps.size >= 5) {
                        taps.clear()
                        onTriggered()
                    }
                }
            },
    )
}
