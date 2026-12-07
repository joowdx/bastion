package com.bastion.kiosk.ui.components

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.bastion.kiosk.config.Appearance
import com.bastion.kiosk.ui.theme.BastionTheme

/** Phone-sized previews (T060): dark, dark at 200% font, and light. */
@Preview(name = "Dark", widthDp = 400, heightDp = 860)
@Preview(name = "Dark, font 200%", widthDp = 400, heightDp = 860, fontScale = 2f)
annotation class DarkPreviews

@Preview(name = "Light", widthDp = 400, heightDp = 860)
annotation class LightPreview

/** Wraps a preview in an explicit appearance, so it never reads BastionApp (T015). */
@Composable
fun PreviewTheme(dark: Boolean, content: @Composable () -> Unit) {
    BastionTheme(appearance = if (dark) Appearance.DARK else Appearance.LIGHT) {
        Surface { content() }
    }
}
