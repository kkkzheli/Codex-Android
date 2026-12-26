package com.kkkzheli.codexandroid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CodexDarkColors = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    secondary = Color(0xFFD6D6D8),
    onSecondary = Color(0xFF000000),
    background = Color(0xFF0B0B0C),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF0B0B0C),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFFB5B5B8),
    outline = Color(0xFF3A3A3C),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF000000),
)

@Composable
fun CodexTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CodexDarkColors,
        typography = Typography(),
        content = content,
    )
}
