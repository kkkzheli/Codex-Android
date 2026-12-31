// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.BootStage
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.ui.components.ShimmerText
import com.kkkzheli.codexandroid.ui.theme.CodexColors

/**
 * True while a signed-in session is still booting (runtime extraction, PRoot self-check or
 * engine startup). The startup transition screen covers the chat UI during this time so the
 * composer never looks frozen/unresponsive.
 */
fun shouldShowStartupTransition(state: AppUiState): Boolean {
    // A background engine restart (e.g. switching model source) must not cover the UI with the
    // cold-start transition again; the user is already in a session and keeps their screen.
    if (state.silentEngineRestart) return false
    if (state.screen is Screen.Onboarding) return false
    if (state.engineReady) return false
    if (state.bootError != null || state.bootStage == BootStage.Failed) return false
    if (state.busy || state.engineBusy) return true
    return state.bootStage == BootStage.Checking ||
        state.bootStage == BootStage.Extracting ||
        state.bootStage == BootStage.CheckingPr10Root ||
        state.bootStage == BootStage.EngineStarting
}

@Composable
fun StartupTransitionScreen(state: AppUiState, modifier: Modifier = Modifier) {
    val steps = state.bootSteps.takeLast(5)
    val engineStarting = state.engineBusy || state.bootStage == BootStage.EngineStarting
    val currentStep = when {
        engineStarting -> L10n.t("启动 Codex 引擎", "啟動 Codex 引擎", "Starting Codex engine")
        state.busy -> steps.lastOrNull() ?: L10n.t("正在准备运行环境…", "正在準備執行環境…", "Preparing runtime…")
        else -> L10n.t("检查运行环境", "檢查執行環境", "Checking runtime")
    }
    val completedSteps = if (engineStarting) steps.distinct() else steps.dropLast(1).distinct()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CodexColors.Main),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .padding(horizontal = 28.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .drawBehind {
                        drawCircle(
                            color = Color(0xFF2E2E2E),
                            radius = size.minDimension / 2f - 1.5.dp.toPx(),
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(72.dp),
                    strokeWidth = 3.dp,
                    color = CodexColors.Accent,
                )
                CodexLogoMark(size = 34.dp, tint = CodexColors.TextPrimary)
            }
            Spacer(Modifier.height(26.dp))
            Text(
                text = L10n.t("正在准备运行环境", "正在準備執行環境", "Preparing runtime"),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = CodexColors.TextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                label = "bootCurrentStep",
            ) { step ->
                Text(
                    text = step,
                    fontSize = 13.sp,
                    color = CodexColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(18.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.widthIn(max = 280.dp),
            ) {
                completedSteps.forEach { step ->
                    StepRow(text = step, completed = true)
                }
                StepRow(text = currentStep, completed = false, shimmer = true)
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = L10n.t(
                    "首次启动或更新后需要构建运行环境，请稍候，不要关闭应用。",
                    "首次啟動或更新後需要建置執行環境，請稍候，不要關閉應用程式。",
                    "The runtime is being prepared on first launch or after an update. Please wait and keep the app open.",
                ),
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = CodexColors.TextMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StepRow(text: String, completed: Boolean, shimmer: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "bootDot")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
        label = "bootDotAlpha",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (completed) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = CodexColors.TextMuted,
                modifier = Modifier.size(14.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(CodexColors.Accent.copy(alpha = pulse)),
            )
        }
        Spacer(Modifier.width(9.dp))
        if (shimmer) {
            ShimmerText(
                text = text,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
        } else {
            Text(
                text = text,
                fontSize = 12.sp,
                color = CodexColors.TextSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
