// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.logs.AppLog
import com.kkkzheli.codexandroid.phone.AccessibilityGuardService
import com.kkkzheli.codexandroid.phone.AccessibilityKeeper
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
fun openAccessibilitySettings(context: Context) {
    AccessibilityStatus.openSettings(context)
}

/** Opens the app info page where OEMs expose auto-start / battery / background settings. */
fun openAppDetailsSettings(context: Context) {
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
fun requestBackgroundKeepAlive(context: Context) {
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
 * Requested only when kzlphoneuse / kzldive is invoked. Explains why accessibility is needed and
 * offers the one-time ADB grant that lets Codex restore the service by itself after the system
 * cleans it up from the background.
 */
@Composable
fun AccessibilityGuideDialog(
    onDismiss: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val openSettings: () -> Unit = onOpenSettings ?: { openAccessibilitySettings(context) }
    var canWrite by remember { mutableStateOf(AccessibilityKeeper.canWriteSecureSettings(context)) }
    var guardEnabled by remember { mutableStateOf(AccessibilityKeeper.isGuardEnabled(context)) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canWrite = AccessibilityKeeper.canWriteSecureSettings(context)
                guardEnabled = AccessibilityKeeper.isGuardEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val grantCommand = AccessibilityKeeper.adbGrantCommand(context.packageName)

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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = L10n.t(
                        "kzlphoneuse / kzldive 需要「无障碍」权限才能点击、滑动、输入和读取屏幕内容。此权限只在使用这两个 MCP 时才会请求。点击「去开启」，在系统设置列表里找到「Codex」并打开开关，然后返回即可。",
                        "kzlphoneuse / kzldive 需要「無障礙」權限才能點擊、滑動、輸入與讀取畫面內容。此權限只會在使用這兩個 MCP 時才會請求。點擊「去開啟」，在系統設定清單裡找到「Codex」並打開開關，然後返回即可。",
                        "kzlphoneuse / kzldive need Accessibility permission to tap, swipe, type and read the screen. It is only requested when one of these two MCPs is used. Tap \"Open settings\", find \"Codex\" in the system list, turn it on, then come back.",
                    ),
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = L10n.t("清理后台后自动恢复（推荐）", "清理後台後自動恢復（推薦）", "Auto-restore after background cleanup (recommended)"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = L10n.t(
                        "系统在清理后台、强行停止或安装更新时会自动关闭无障碍。授予一次「修改安全设置」权限后，Codex 会在后台守护并在被关闭后自动重新开启无障碍，无需每次手动重开。",
                        "系統在清理後台、強制停止或安裝更新時會自動關閉無障礙。授予一次「修改安全設定」權限後，Codex 會在後台守護並在被關閉後自動重新開啟無障礙，無需每次手動重開。",
                        "Android turns accessibility off when it clears the app from the background, force-stops it or installs an update. With a one-time \"modify secure settings\" grant, Codex keeps a guard running and re-enables accessibility by itself instead of asking you every time.",
                    ),
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))
                if (canWrite) {
                    Text(
                        text = if (guardEnabled) {
                            L10n.t("已授权 · 自动恢复已开启", "已授權 · 自動恢復已開啟", "Granted · auto-restore is on")
                        } else {
                            L10n.t("已授权 · 自动恢复未开启", "已授權 · 自動恢復未開啟", "Granted · auto-restore is off")
                        },
                        fontSize = 12.sp,
                        color = CodexColors.AccentSoft,
                    )
                    TextButton(
                        onClick = {
                            if (guardEnabled) {
                                AccessibilityKeeper.setGuardEnabled(context, false)
                                runCatching { context.stopService(Intent(context, AccessibilityGuardService::class.java)) }
                                guardEnabled = false
                                statusMessage = L10n.t("已关闭清理后台自动恢复", "已關閉清理後台自動恢復", "Auto-restore turned off")
                                AppLog.log("INFO", "accessibility", "Accessibility guard disabled by user")
                            } else {
                                AccessibilityKeeper.setGuardEnabled(context, true)
                                AccessibilityKeeper.ensureEnabled(context)
                                AccessibilityGuardService.start(context)
                                guardEnabled = true
                                statusMessage = L10n.t(
                                    "已开启自动恢复：清理后台后会自动重新开启无障碍",
                                    "已開啟自動恢復：清理後台後會自動重新開啟無障礙",
                                    "Auto-restore on: accessibility is re-enabled after background cleanup",
                                )
                                AppLog.log("INFO", "accessibility", "Accessibility guard enabled by user")
                            }
                        },
                    ) {
                        Text(
                            text = if (guardEnabled) {
                                L10n.t("关闭自动恢复", "關閉自動恢復", "Turn off auto-restore")
                            } else {
                                L10n.t("开启清理后台自动恢复", "開啟清理後台自動恢復", "Turn on auto-restore")
                            },
                            color = CodexColors.Accent,
                        )
                    }
                } else {
                    Text(
                        text = L10n.t(
                            "在电脑上执行一次以下 ADB 命令（或使用 Shizuku 授予「修改安全设置 / WRITE_SECURE_SETTINGS」）：",
                            "在電腦上執行一次以下 ADB 命令（或使用 Shizuku 授予「修改安全設定 / WRITE_SECURE_SETTINGS」）：",
                            "Run this once on a computer via ADB (or grant \"modify secure settings / WRITE_SECURE_SETTINGS\" with Shizuku):",
                        ),
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    SelectionContainer {
                        Text(
                            text = grantCommand,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            color = CodexColors.TextPrimary,
                        )
                    }
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("adb", grantCommand))
                            statusMessage = L10n.t("已复制 ADB 命令", "已複製 ADB 命令", "ADB command copied")
                        },
                    ) {
                        Text(L10n.t("复制命令", "複製命令", "Copy command"), color = CodexColors.Accent)
                    }
                    Text(
                        text = L10n.t(
                            "执行后返回本页会自动检测授权；授权后点「开启清理后台自动恢复」即可。",
                            "執行後返回本頁會自動偵測授權；授權後點「開啟清理後台自動恢復」即可。",
                            "Come back to this page after running it — the grant is detected on resume; then tap \"Turn on auto-restore\".",
                        ),
                        fontSize = 12.sp,
                    )
                }
                statusMessage?.let { message ->
                    Spacer(Modifier.height(4.dp))
                    Text(message, fontSize = 12.sp, color = CodexColors.AccentSoft)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = L10n.t(
                        "另外建议点「后台保活」申请忽略电池优化，并在应用信息中允许 Codex 自启动、省电策略设为「无限制」，在最近任务中锁定 Codex。",
                        "另外建議點「後台保活」申請忽略電池最佳化，並在應用程式資訊中允許 Codex 自啟動、省電策略設為「無限制」，在最近任務中鎖定 Codex。",
                        "Also tap \"Keep alive\" to request battery exemption, then allow auto-start, set battery usage to unrestricted and lock Codex in recents.",
                    ),
                    fontSize = 12.sp,
                )
            }
        },
        confirmButton = {
            Row {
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
