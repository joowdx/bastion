package com.bastion.kiosk.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Shown when the pinned app keeps failing or is missing (FR-016a). Admin escape stays available. */
@Composable
fun FallbackScreen(message: String, onRetry: (() -> Unit)?, onAdmin: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("This device is in kiosk mode", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            Text(message, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            if (onRetry != null) Button(onClick = onRetry) { Text("Try again") }
        }
        CornerTaps(Modifier.align(Alignment.TopStart), onTriggered = onAdmin)
    }
}
