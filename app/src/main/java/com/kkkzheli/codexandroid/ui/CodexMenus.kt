// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupPositionProvider
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import kotlinx.coroutines.launch

@Composable
fun CodexMenuCard(
    modifier: Modifier = Modifier,
    width: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val appearScale = remember { Animatable(0.86f) }
    val appearAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch {
            appearScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow),
            )
        }
        launch {
            appearAlpha.animateTo(targetValue = 1f, animationSpec = tween(130))
        }
    }
    val sized = if (width != null) modifier.width(width) else modifier
    Surface(
        color = CodexColors.Menu,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CodexColors.MenuBorder),
        shadowElevation = 12.dp,
        modifier = sized.graphicsLayer {
            scaleX = appearScale.value
            scaleY = appearScale.value
            alpha = appearAlpha.value
            transformOrigin = TransformOrigin(0.5f, 1f)
        },
    ) {
        Column(
            modifier = Modifier
                .animateContentSize(
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                )
                .padding(vertical = 6.dp),
            content = content,
        )
    }
}

@Composable
fun CodexMenuDivider() {
    HorizontalDivider(
        color = Color(0xFF3A3A3A),
        modifier = Modifier.padding(vertical = 5.dp),
    )
}

@Composable
fun CodexMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tint: Color = CodexColors.TextPrimary,
    subtitleColor: Color = CodexColors.TextSecondary,
    shortcut: String? = null,
    iconTint: Color = tint,
    selected: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) CodexColors.MenuSelected else Color.Transparent)
            .bouncyClickable(enabled = enabled, pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .heightIn(min = 30.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = subtitleColor,
                )
            }
        }
        if (shortcut != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = shortcut,
                style = MaterialTheme.typography.labelSmall,
                color = CodexColors.TextMuted,
            )
        }
        trailing?.let {
            Spacer(Modifier.width(8.dp))
            it()
        }
    }
}

/** Places a popup directly above its anchor, horizontally aligned to its start or end. */
class AboveAnchorPositionProvider(
    private val alignEnd: Boolean = false,
    private val horizontalMarginPx: Int = 0,
    private val gapPx: Int = 8,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val rawX = if (alignEnd) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val maxX = maxOf(horizontalMarginPx, windowSize.width - popupContentSize.width - horizontalMarginPx)
        val x = rawX.coerceIn(horizontalMarginPx, maxX)
        var y = anchorBounds.top - popupContentSize.height - gapPx
        if (y < 0) {
            y = (anchorBounds.bottom + gapPx).coerceAtMost(maxOf(0, windowSize.height - popupContentSize.height))
        }
        return IntOffset(x, y)
    }
}

/** Places a popup directly below its anchor, horizontally aligned to its start or end. */
class BelowAnchorPositionProvider(
    private val alignEnd: Boolean = false,
    private val horizontalMarginPx: Int = 0,
    private val gapPx: Int = 4,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val rawX = if (alignEnd) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val maxX = maxOf(horizontalMarginPx, windowSize.width - popupContentSize.width - horizontalMarginPx)
        val x = rawX.coerceIn(horizontalMarginPx, maxX)
        var y = anchorBounds.bottom + gapPx
        if (y + popupContentSize.height > windowSize.height) {
            y = maxOf(0, anchorBounds.top - popupContentSize.height - gapPx)
        }
        return IntOffset(x, y)
    }
}
