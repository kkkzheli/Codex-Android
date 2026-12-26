// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.kkkzheli.codexandroid.ui.theme.CodexColors

/**
 * Desktop `.loading-shimmer-pure-text` equivalent: a light band sweeps across the text every 2s
 * (left -100% -> 250%), over a base colour of the text colour at ~45% opacity.
 */
@Composable
fun ShimmerText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    baseColor: Color = CodexColors.TextSecondary.copy(alpha = 0.45f),
    highlightColor: Color = Color(0xBFFFFFFF),
    durationMillis: Int = 2000,
) {
    var textWidth by remember { mutableFloatStateOf(1f) }
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer-progress",
    )
    val sweep = -1f + progress * 3.5f
    val width = textWidth.coerceAtLeast(1f)
    val brush = Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, highlightColor, baseColor),
        start = Offset(width * (sweep - 0.45f), 0f),
        end = Offset(width * (sweep + 0.45f), 0f),
    )
    Text(
        text = text,
        style = style.copy(brush = brush),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            val measured = result.size.width.toFloat()
            if (measured > 1f) textWidth = measured
        },
        modifier = modifier,
    )
}
