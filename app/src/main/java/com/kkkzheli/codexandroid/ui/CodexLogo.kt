// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.ui.theme.CodexColors

/**
 * Monochrome OpenAI knot mark, matching the desktop Codex empty state / login logo.
 * The launcher foreground PNG is 432px with the mark spanning ~59% of the bitmap.
 */
@Composable
fun CodexLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    tint: Color = CodexColors.TextSecondary,
) {
    Box(
        modifier = modifier
            .size(size)
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.codex_blossom_logo),
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint, BlendMode.SrcIn),
            modifier = Modifier.size(size * 1.72f),
        )
    }
}
