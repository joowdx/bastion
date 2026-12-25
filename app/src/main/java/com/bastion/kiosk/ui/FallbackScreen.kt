package com.bastion.kiosk.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.PrimaryButton
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews

/**
 * Shown when the pinned app keeps failing or is missing, or when no allowed app is installed
 * (001 FR-016, FR-016a; 005 FR-025). The reason is
 * shown in full below the title; Try again sits in the lower half. The admin corner stays available.
 */
@Composable
fun FallbackScreen(message: String, onRetry: (() -> Unit)?, onAdmin: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        BastionScaffold(
            title = "This device is in kiosk mode",
            bottomBar = onRetry?.let { retry -> { PrimaryButton("Try again", retry, Modifier.fillMaxWidth()) } },
        ) {
            // The reason can run past the bar's two status lines, so it goes in the body in full.
            Text(
                message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        CornerTaps(Modifier.align(AbsoluteAlignment.TopLeft), onTriggered = onAdmin)
    }
}

@DarkPreviews @Composable
private fun FallbackDark() = PreviewTheme(true) {
    FallbackScreen("Menu closed 3 times in a minute, so Bastion stopped reopening it.", onRetry = {}, onAdmin = {})
}

@LightPreview @Composable
private fun FallbackLight() = PreviewTheme(false) {
    FallbackScreen("Menu closed 3 times in a minute, so Bastion stopped reopening it.", onRetry = {}, onAdmin = {})
}
