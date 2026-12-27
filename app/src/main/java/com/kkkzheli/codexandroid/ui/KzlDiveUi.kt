// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.dive.KzlDiveService
import com.kkkzheli.codexandroid.dive.KzlDiveState
import com.kkkzheli.codexandroid.dive.KzlOverlayCoordinator
import com.kkkzheli.codexandroid.ui.theme.CodexColors

/**
 * Hosts the runtime permission + MediaProjection consent launchers for kzldive. The kzldive MCP
 * `start_session` tool asks [KzlDiveState.requestConsent], which shows the system screen-capture
 * dialog here; once approved the foreground service starts continuous capture and listening.
 */
@Composable
fun KzlDiveConsentHost() {
    val context = LocalContext.current
    val screenCaptureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            KzlDiveService.start(context, result.resultCode, data)
        } else {
            KzlDiveState.setError("用户取消了屏幕录制授权")
        }
    }
    val launchProjection: () -> Unit = {
        runCatching {
            val manager = context.getSystemService(MediaProjectionManager::class.java)
                ?: error("MediaProjectionManager unavailable")
            screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
        }.onFailure { error ->
            KzlDiveState.setError("无法打开屏幕录制授权：${error.message ?: error}")
        }
    }
    var overlayRequestThenProjection by rememberSaveable { mutableStateOf(false) }
    var overlayPermissionAsked by rememberSaveable { mutableStateOf(false) }
    val overlayRequested by KzlDiveState.overlayRequested.collectAsStateWithLifecycle()
    val overlayLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { _ ->
        if (!Settings.canDrawOverlays(context)) {
            Toast.makeText(
                context,
                L10n.t(
                    "未开启悬浮窗权限，工作进度气泡将不会显示",
                    "未開啟懸浮窗權限，工作進度氣泡將不會顯示",
                    "Overlay permission not granted; the work progress bubble will not appear",
                ),
                Toast.LENGTH_SHORT,
            ).show()
        }
        KzlOverlayCoordinator.refresh(context)
        if (overlayRequestThenProjection) {
            overlayRequestThenProjection = false
            launchProjection()
        }
    }
    val launchOverlayOrProjection: () -> Unit = {
        if (Settings.canDrawOverlays(context)) {
            launchProjection()
        } else {
            overlayRequestThenProjection = true
            runCatching {
                overlayLauncher.launch(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                )
            }.onFailure {
                overlayRequestThenProjection = false
                launchProjection()
            }
        }
    }
    // kzlphoneuse turns also use the system floating bubble: request overlay permission whenever
    // a new phone-use bubble is needed and kzldive isn't already handling the consent chain.
    LaunchedEffect(overlayRequested) {
        if (!overlayRequested) {
            overlayPermissionAsked = false
            return@LaunchedEffect
        }
        if (!KzlDiveState.active.value && !Settings.canDrawOverlays(context) && !overlayPermissionAsked) {
            overlayPermissionAsked = true
            overlayRequestThenProjection = false
            runCatching {
                overlayLauncher.launch(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                )
            }.onFailure { KzlOverlayCoordinator.refresh(context) }
        }
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchOverlayOrProjection() else KzlDiveState.setError("需要麦克风权限才能使用 kzldive 实时监听")
    }
    DisposableEffect(Unit) {
        val handler = Handler(Looper.getMainLooper())
        val callback: () -> Unit = {
            handler.post {
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    launchOverlayOrProjection()
                } else {
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        KzlDiveState.onConsentNeeded = callback
        onDispose {
            if (KzlDiveState.onConsentNeeded === callback) KzlDiveState.onConsentNeeded = null
        }
    }
}

/** Compact status strip shown above the composer while kzldive is listening. */
@Composable
fun KzlDiveActiveBar(
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active by KzlDiveState.active.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = active,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        val transition = rememberInfiniteTransition(label = "kzldivepulse")
        val pulse by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse),
            label = "kzldivepulse-alpha",
        )
        Surface(
            color = CodexColors.ComposerBar,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .alpha(pulse)
                        .clip(CircleShape)
                        .background(CodexColors.Danger),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = L10n.t("kzldive 实时监听中 · 正在听你说话", "kzldive 即時監聽中 · 正在聽你說話", "kzldive live · listening"),
                    fontSize = 13.sp,
                    color = CodexColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onStop) {
                    Text(
                        text = L10n.t("停止", "停止", "Stop"),
                        fontSize = 13.sp,
                        color = CodexColors.Danger,
                    )
                }
            }
        }
    }
}

@Suppress("unused")
private fun Context.hasRecordAudio(): Boolean =
    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
