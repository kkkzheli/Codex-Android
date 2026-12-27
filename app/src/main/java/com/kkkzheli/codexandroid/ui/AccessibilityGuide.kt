// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.phone.AccessibilityStatus
import com.kkkzheli.codexandroid.ui.theme.CodexColors

/** Tracks whether the kzlphoneuse accessibility service is enabled, refreshing on every resume. */
@Composable
fun rememberAccessibilityEnabled(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(AccessibilityStatus.isEnabled(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = AccessibilityStatus.isEnabled(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return enabled
}

/** Opens the system Accessibility settings page where the user enables "Codex". */
fun openAccessibilitySettings(context: android.content.Context) {
    AccessibilityStatus.openSettings(context)
}

/** Opens the app info page where OEMs expose auto-start / battery / background settings. */
fun openAppDetailsSettings(context: android.content.Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * Requests the battery-optimization exemption (so OEMs keep the process and its accessibility
 * binding alive when backgrounded), falling back to the app info page where auto-start and
 * battery policies can be changed manually.
 */
fun requestBackgroundKeepAlive(context: android.content.Context) {
    val power = context.getSystemService(PowerManager::class.java)
    val alreadyExempt = runCatching { power?.isIgnoringBatteryOptimizations(context.packageName) == true }.getOrDefault(false)
    if (alreadyExempt) {
        openAppDetailsSettings(context)
        return
    }
    val request = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val shown = runCatching { context.startActivity(request) }.isSuccess
    if (!shown) openAppDetailsSettings(context)
}

/**
 * One-tap guide shown when the accessibility service is off. Tapping "去开启" jumps straight to
 * the system Accessibility settings; on return the dialog disappears once the service is bound.
 */
@Composable
fun AccessibilityGuideDialog(
    onDismiss: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val openSettings: () -> Unit = onOpenSettings ?: { openAccessibilitySettings(context) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Composer,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        icon = {
            Icon(
                imageVector = Icons.Outlined.AccessibilityNew,
                contentDescription = null,
                tint = CodexColors.Accent,
                modifier = Modifier.size(26.dp),
            )
        },
        title = {
            Text(
                text = L10n.t("开启无障碍权限以操控手机", "開啟無障礙權限以操控手機", "Enable accessibility to control your phone"),
            )
        },
        text = {
            Text(
                text = L10n.t(
                    "kzlphoneuse 需要「无障碍」权限才能帮你点击、滑动、输入和读取屏幕内容。点击「去开启」，在系统设置列表里找到「Codex」并打开开关，然后返回即可。\n\n提示：系统会在「强行停止」应用、安装更新或部分手机清理后台时自动关闭该权限；点「后台保活」可申请忽略电池优化并打开应用信息，请同时允许 Codex 自启动、省电策略设为「无限制」，并在最近任务中锁定 Codex，避免清理后台时被强行停止。",
                    "kzlphoneuse 需要「無障礙」權限才能幫你點擊、滑動、輸入與讀取畫面內容。點擊「去開啟」，在系統設定清單裡找到「Codex」並打開開關，然後返回即可。\n\n提示：系統會在「強制停止」應用、安裝更新或部分手機清理後台時自動關閉該權限；點「後台保活」可申請忽略電池最佳化並開啟應用程式資訊，請同時允許 Codex 自啟動、省電策略設為「無限制」，並在最近任務中鎖定 Codex，避免清理後台時被強制停止。",
                    "kzlphoneuse needs Accessibility permission to tap, swipe, type and read the screen for you. Tap \"Open settings\", find \"Codex\" in the system list, turn it on, then come back.\n\nNote: Android turns this permission off when the app is force-stopped, updated, or cleaned up by some phone makers. Tap \"Keep alive\" to request battery exemption and open app info; also allow auto-start, set battery usage to unrestricted, and lock Codex in recents so clearing background does not force-stop it.",
                ),
            )
        },
        confirmButton = {
            androidx.compose.foundation.layout.Row {
                TextButton(onClick = { requestBackgroundKeepAlive(context) }) {
                    Text(L10n.t("后台保活", "後台保活", "Keep alive"), color = CodexColors.TextSecondary)
                }
                TextButton(onClick = openSettings) {
                    Text(L10n.t("去开启", "去開啟", "Open settings"), color = CodexColors.Accent)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(L10n.t("稍后", "稍後", "Later"), color = CodexColors.TextSecondary)
            }
        },
    )
}
