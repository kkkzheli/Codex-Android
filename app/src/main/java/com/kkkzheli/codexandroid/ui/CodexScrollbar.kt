// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * Geometry of the desktop Codex overlay scrollbar: a rounded thumb whose height is proportional
 * to viewport/content and which travels from the top to the bottom of the track.
 */
internal fun scrollbarThumb(
    viewportPx: Float,
    contentPx: Float,
    scrollPx: Float,
    minThumbPx: Float,
): Pair<Float, Float> {
    if (viewportPx <= 0f) return 0f to 0f
    if (contentPx <= viewportPx) return 0f to viewportPx
    val maxScroll = contentPx - viewportPx
    val fraction = (scrollPx / maxScroll).coerceIn(0f, 1f)
    val height = (viewportPx * viewportPx / contentPx).coerceAtLeast(minThumbPx.coerceAtMost(viewportPx))
    val top = fraction * (viewportPx - height)
    return top to height
}

/**
 * Wraps a LazyColumn and draws the Codex desktop scrollbar style over its right edge: 7dp pill
 * thumb, transparent track, visible while scrolling and fading out shortly after it stops.
 * The overlay never intercepts touches.
 */
@Composable
fun CodexScrollbarBox(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    color: Color = Color(0x4DFFFFFF),
    thumbWidth: Dp = 7.dp,
    minThumb: Dp = 32.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collectLatest { scrolling ->
            if (scrolling) {
                alpha.snapTo(1f)
            } else {
                delay(650)
                alpha.animateTo(0f, tween(durationMillis = 250))
            }
        }
    }
    Box(modifier = modifier) {
        content()
        Canvas(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(thumbWidth)
                .padding(vertical = 3.dp),
        ) {
            val fade = alpha.value
            if (fade <= 0f) return@Canvas
            val layout = listState.layoutInfo
            val visible = layout.visibleItemsInfo
            val total = layout.totalItemsCount
            if (visible.isEmpty() || total <= 0) return@Canvas
            val viewport = (layout.viewportEndOffset - layout.viewportStartOffset).toFloat()
            val average = visible.sumOf { it.size }.toFloat() / visible.size
            val contentPx = average * total
            val first = visible.first()
            val scrollPx = first.index * average + first.offset - layout.beforeContentPadding
            val (top, height) = scrollbarThumb(viewport, contentPx, scrollPx, minThumb.toPx())
            if (height >= viewport) return@Canvas
            drawRoundRect(
                color = color.copy(alpha = color.alpha * fade),
                topLeft = Offset(0f, top),
                size = Size(size.width, height),
                cornerRadius = CornerRadius(size.width / 2f),
            )
        }
    }
}
