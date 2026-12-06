package com.bastion.kiosk.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Slate = Color(0xFF1F2A33)
private val Rampart = Color(0xFF2F6F5E)
private val Signal = Color(0xFFE0A526)

private val Light = lightColorScheme(
    primary = Rampart, onPrimary = Color.White,
    secondary = Slate, tertiary = Signal,
)
private val Dark = darkColorScheme(
    primary = Color(0xFF7FC4AE), onPrimary = Color(0xFF00382C),
    secondary = Color(0xFFB8C7D3), tertiary = Signal,
)

@Composable
fun BastionTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
