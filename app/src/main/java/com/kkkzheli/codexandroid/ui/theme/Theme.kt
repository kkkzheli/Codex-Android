// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val CodexDarkColors = darkColorScheme(
    primary = CodexColors.Accent,
    onPrimary = Color.White,
    primaryContainer = CodexColors.Accent,
    onPrimaryContainer = Color.White,
    secondary = CodexColors.TextPrimary,
    onSecondary = Color(0xFF000000),
    secondaryContainer = CodexColors.Pill,
    onSecondaryContainer = CodexColors.TextPrimary,
    background = CodexColors.Main,
    onBackground = CodexColors.TextPrimary,
    surface = CodexColors.Main,
    onSurface = CodexColors.TextPrimary,
    surfaceVariant = CodexColors.CodeBlock,
    onSurfaceVariant = CodexColors.TextSecondary,
    surfaceContainerLowest = Color(0xFF141414),
    surfaceContainerLow = Color(0xFF1C1C1C),
    surfaceContainer = CodexColors.Card,
    surfaceContainerHigh = CodexColors.Menu,
    surfaceContainerHighest = CodexColors.Composer,
    outline = CodexColors.MenuBorder,
    outlineVariant = CodexColors.Divider,
    error = CodexColors.Danger,
    onError = Color(0xFF1A0A0A),
)

private val CodexTypography = Typography().let { base ->
    base.copy(
        bodyLarge = base.bodyLarge.copy(fontSize = 16.sp, lineHeight = 26.sp),
        bodyMedium = base.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = base.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
        titleMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun CodexTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CodexDarkColors,
        typography = CodexTypography,
        content = content,
    )
}
