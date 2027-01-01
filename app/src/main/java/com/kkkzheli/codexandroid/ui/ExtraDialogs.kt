// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.BuildConfig
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.CodeReviewTarget
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.app.UpdateChecker
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private const val CODEX_DOCS_URL = "https://developers.openai.com/codex/"

@Composable
fun ReviewDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onStart: (CodeReviewTarget) -> Unit,
) {
    var choice by remember { mutableStateOf(0) }
    var branch by remember { mutableStateOf("") }
    var sha by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf("") }
    val target: CodeReviewTarget? = when (choice) {
        0 -> CodeReviewTarget.UncommittedChanges
        1 -> branch.trim().takeIf { it.isNotEmpty() }?.let { CodeReviewTarget.BaseBranch(it) }
        2 -> sha.trim().takeIf { it.isNotEmpty() }?.let { CodeReviewTarget.Commit(it) }
        else -> custom.trim().takeIf { it.isNotEmpty() }?.let { CodeReviewTarget.Custom(it) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.review_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                ReviewChoice(0, choice, R.string.review_uncommitted, R.string.review_uncommitted_desc) { choice = 0 }
                ReviewChoice(1, choice, R.string.review_base_branch, null) { choice = 1 }
                AnimatedVisibility(
                    visible = choice == 1,
                    enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(160)),
                    exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
                ) {
                    OutlinedTextField(
                        value = branch,
                        onValueChange = { branch = it },
                        placeholder = { Text(stringResource(R.string.review_base_branch_hint)) },
                        singleLine = true,
                        colors = codexTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
                ReviewChoice(2, choice, R.string.review_commit, null) { choice = 2 }
                AnimatedVisibility(
                    visible = choice == 2,
                    enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(160)),
                    exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
                ) {
                    OutlinedTextField(
                        value = sha,
                        onValueChange = { sha = it },
                        placeholder = { Text(stringResource(R.string.review_commit_hint)) },
                        singleLine = true,
                        colors = codexTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
                ReviewChoice(3, choice, R.string.review_custom, null) { choice = 3 }
                AnimatedVisibility(
                    visible = choice == 3,
                    enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(160)),
                    exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
                ) {
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it },
                        placeholder = { Text(stringResource(R.string.review_custom_hint)) },
                        colors = codexTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
                state.reviewError?.let { error ->
                    Text(
                        text = error,
                        fontSize = 13.sp,
                        color = CodexColors.Danger,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (state.reviewRunning) {
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.width(16.dp).height(16.dp), strokeWidth = 2.dp, color = CodexColors.Accent)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.review_running), fontSize = 13.sp, color = CodexColors.TextSecondary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { target?.let(onStart) },
                enabled = target != null && !state.reviewRunning,
            ) {
                Text(stringResource(R.string.review_start), color = if (target != null && !state.reviewRunning) CodexColors.AccentSoft else CodexColors.TextMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = CodexColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun ReviewChoice(index: Int, selected: Int, titleRes: Int, descRes: Int?, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .bouncyClickable(pressedScale = 0.98f, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected == index,
            onClick = onSelect,
            colors = RadioButtonDefaults.colors(selectedColor = CodexColors.Accent, unselectedColor = CodexColors.TextSecondary),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(titleRes), fontSize = 15.sp, color = CodexColors.TextPrimary)
            if (descRes != null) {
                Text(stringResource(descRes), fontSize = 12.sp, color = CodexColors.TextSecondary)
            }
        }
    }
}

@Composable
fun PluginsDialog(state: AppUiState, onDismiss: () -> Unit, onRefresh: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.plugins_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                when {
                    state.pluginsLoading && state.plugins.isEmpty() -> Text(stringResource(R.string.library_loading), fontSize = 13.sp)
                    state.pluginsError != null && state.plugins.isEmpty() -> Text(state.pluginsError, fontSize = 13.sp, color = CodexColors.Danger)
                    state.plugins.isEmpty() -> Text(stringResource(R.string.plugins_empty), fontSize = 13.sp)
                    else -> state.plugins.forEachIndexed { index, plugin ->
                        if (index > 0) HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 6.dp))
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = plugin.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = CodexColors.TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = stringResource(if (plugin.installed) R.string.plugins_installed else R.string.plugins_available),
                                    fontSize = 11.sp,
                                    color = if (plugin.installed) CodexColors.AccentSoft else CodexColors.TextMuted,
                                )
                            }
                            if (plugin.marketplace.isNotBlank()) {
                                Text(plugin.marketplace, fontSize = 11.sp, color = CodexColors.TextMuted)
                            }
                            if (plugin.description.isNotBlank()) {
                                Text(
                                    text = plugin.description,
                                    fontSize = 13.sp,
                                    color = CodexColors.TextSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                state.pluginsError?.takeIf { state.plugins.isNotEmpty() }?.let {
                    Text(it, fontSize = 12.sp, color = CodexColors.Danger, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
        dismissButton = {
            TextButton(onClick = onRefresh) {
                Text(stringResource(R.string.common_refresh), color = CodexColors.TextSecondary)
            }
        },
    )
}

@Composable
fun LibraryDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenChatGpt: (String) -> Unit,
) {
    val query = state.libraryQuery.trim()
    val chats = state.chatGptConversations.filter { query.isEmpty() || it.title.contains(query, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.library_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = state.libraryQuery,
                    onValueChange = onQueryChange,
                    placeholder = { Text(stringResource(R.string.library_search_hint)) },
                    singleLine = true,
                    colors = codexTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (state.libraryLoading && state.libraryThreads.isEmpty()) {
                        Text(stringResource(R.string.library_loading), fontSize = 13.sp)
                    }
                    if (state.libraryThreads.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.library_section_threads),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CodexColors.TextMuted,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                        state.libraryThreads.forEach { thread ->
                            val title = threadTitle(thread)
                            Text(
                                text = title,
                                fontSize = 14.sp,
                                color = CodexColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenThread(thread.id) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                            )
                        }
                    }
                    if (chats.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.library_section_chats),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CodexColors.TextMuted,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                        )
                        chats.forEach { chat ->
                            Text(
                                text = chatGptConversationTitle(chat.title),
                                fontSize = 14.sp,
                                color = CodexColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenChatGpt(chat.id) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                            )
                        }
                    }
                    if (!state.libraryLoading && state.libraryThreads.isEmpty() && chats.isEmpty()) {
                        Text(stringResource(R.string.library_empty), fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
    )
}

@Composable
fun MoreDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onCheckUpdate: () -> Unit = {},
) {
    val context = LocalContext.current
    var showAbout by remember { mutableStateOf(false) }
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            containerColor = CodexColors.Menu,
            titleContentColor = CodexColors.TextPrimary,
            textContentColor = CodexColors.TextSecondary,
            title = { Text(stringResource(R.string.more_about), fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    stringResource(
                        R.string.more_about_body,
                        BuildConfig.VERSION_NAME,
                        com.kkkzheli.codexandroid.app.UpdateChecker.CODEX_ENGINE_VERSION,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
                }
            },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.more_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                MoreRow(stringResource(R.string.settings_title)) {
                    onDismiss()
                    onOpenSettings()
                }
                MoreRow(stringResource(R.string.more_help)) {
                    onDismiss()
                    openExternalUrl(context, CODEX_DOCS_URL)
                }
                MoreRow(stringResource(if (state.updateChecking) R.string.update_checking else R.string.more_check_update)) {
                    onCheckUpdate()
                }
                state.updateMessage?.let { message ->
                    Text(
                        text = message,
                        fontSize = 12.sp,
                        color = CodexColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                MoreRow(stringResource(R.string.more_about)) { showAbout = true }
                MoreRow(stringResource(R.string.settings_logout), enabled = state.loggedIn, danger = true) {
                    onDismiss()
                    onLogout()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
    )
}

@Composable
fun UpdateDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onRetryCheck: () -> Unit = {},
) {
    val appUpdate = state.pendingAppUpdate
    val codexUpdate = state.pendingCodexUpdate
    val commitUpdate = state.pendingCommitUpdate
    val hasDownloaded = !state.updateDownloadedApk.isNullOrBlank()
    val scrollState = rememberScrollState()
    LaunchedEffect(
        state.updateDownloading,
        state.updateDownloadedBytes > 0L,
        hasDownloaded,
        state.updateDownloadError,
    ) {
        if (state.updateDownloading || hasDownloaded || state.updateDownloadError != null) {
            delay(320)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    var downloadSpeedBps by remember(appUpdate?.version) { mutableStateOf(0.0) }
    var lastSampleAt by remember(appUpdate?.version) { mutableStateOf(0L) }
    var lastSampleBytes by remember(appUpdate?.version) { mutableStateOf(0L) }
    LaunchedEffect(state.updateDownloading, state.updateDownloadedBytes, state.updateDownloadTotalBytes) {
        if (!state.updateDownloading) {
            downloadSpeedBps = 0.0
            lastSampleAt = 0L
            lastSampleBytes = 0L
            return@LaunchedEffect
        }
        val now = SystemClock.elapsedRealtime()
        val bytes = state.updateDownloadedBytes
        if (lastSampleAt == 0L) {
            lastSampleAt = now
            lastSampleBytes = bytes
        } else {
            val elapsed = now - lastSampleAt
            if (elapsed >= 350L) {
                val delta = bytes - lastSampleBytes
                val instant = if (delta > 0L) delta * 1000.0 / elapsed else 0.0
                downloadSpeedBps = if (downloadSpeedBps <= 0.0) instant else downloadSpeedBps * 0.55 + instant * 0.45
                lastSampleAt = now
                lastSampleBytes = bytes
            }
        }
    }
    val progress = if (state.updateDownloadTotalBytes > 0L) {
        (state.updateDownloadedBytes.toFloat() / state.updateDownloadTotalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progress ?: 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "updateProgress",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.update_dialog_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
            ) {
                if (appUpdate != null) {
                    Text(
                        text = stringResource(R.string.update_app_line, appUpdate.version),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CodexColors.TextPrimary,
                    )
                    if (appUpdate.notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = appUpdate.notes.take(1600),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = CodexColors.TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = L10n.t(
                            "将直接从 GitHub 下载 APK，下载完成后自动打开系统安装器完成更新，无需访问浏览器。",
                            "將直接從 GitHub 下載 APK，下載完成後自動開啟系統安裝器完成更新，無需造訪瀏覽器。",
                            "The APK downloads directly from GitHub and the system installer opens automatically when done — no browser needed.",
                        ),
                        fontSize = 12.sp,
                        color = CodexColors.TextMuted,
                    )
                    AnimatedVisibility(
                        visible = state.updateDownloading,
                        enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                        exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
                    ) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            val total = state.updateDownloadTotalBytes
                            val done = state.updateDownloadedBytes
                            val percent = progress?.let { "${(it * 100).toInt()}% · " } ?: ""
                            val sizeText = if (total > 0L) {
                                "${formatUpdateBytes(done)} / ${formatUpdateBytes(total)}"
                            } else {
                                formatUpdateBytes(done)
                            }
                            val resumedHint = if (done > 0L && total > 0L && done < total && lastSampleAt > 0L && downloadSpeedBps <= 0.0) {
                                L10n.t("已从断点恢复 · ", "已從斷點恢復 · ", "Resumed · ")
                            } else {
                                ""
                            }
                            Text(
                                text = L10n.t(
                                    "正在下载：$resumedHint$percent$sizeText · 完成后自动安装",
                                    "正在下載：$resumedHint$percent$sizeText · 完成後自動安裝",
                                    "Downloading: $resumedHint$percent$sizeText · installs automatically when done",
                                ),
                                fontSize = 12.sp,
                                color = CodexColors.TextSecondary,
                            )
                            Spacer(Modifier.height(4.dp))
                            if (progress != null) {
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CodexColors.AccentSoft,
                                    trackColor = CodexColors.Divider,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CodexColors.AccentSoft,
                                    trackColor = CodexColors.Divider,
                                )
                            }
                            val speedText = downloadSpeedBps.takeIf { it > 1024.0 }?.let {
                                "${formatUpdateBytes(it.toLong())}/s"
                            }
                            val etaText = if (speedText != null && total > done && downloadSpeedBps > 1.0) {
                                formatUpdateDuration(((total - done) / downloadSpeedBps).toLong().coerceAtLeast(1L))
                            } else {
                                null
                            }
                            val detail = listOfNotNull(
                                speedText?.let { L10n.t("速度 $it", "速度 $it", "Speed $it") },
                                etaText?.let { L10n.t("剩余 $it", "剩餘 $it", "$it left") },
                            ).joinToString(" · ")
                            AnimatedVisibility(visible = detail.isNotEmpty()) {
                                Text(
                                    text = detail,
                                    fontSize = 12.sp,
                                    color = CodexColors.TextMuted,
                                    modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                        }
                    }
                    AnimatedVisibility(
                        visible = hasDownloaded && !state.updateDownloading,
                        enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                        exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
                    ) {
                        Column {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = L10n.t(
                                    "APK 已下载完成（${formatUpdateBytes(state.updateDownloadedBytes)}），正在打开系统安装器；如未弹出请点击“安装”。",
                                    "APK 已下載完成（${formatUpdateBytes(state.updateDownloadedBytes)}），正在開啟系統安裝器；如未彈出請點擊「安裝」。",
                                    "APK downloaded (${formatUpdateBytes(state.updateDownloadedBytes)}). Opening the system installer; tap Install if it did not appear.",
                                ),
                                fontSize = 12.sp,
                                color = CodexColors.AccentSoft,
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = state.updateDownloadError != null,
                        enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                        exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
                    ) {
                        Column {
                            state.updateDownloadError?.let { error ->
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = error,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = CodexColors.Danger,
                                )
                            }
                        }
                    }
                    if (appUpdate.htmlUrl != null && !UpdateChecker.isApkDownloadUrl(appUpdate.downloadUrl)) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = L10n.t("在浏览器查看发布页", "在瀏覽器檢視發佈頁", "View release page in browser"),
                            fontSize = 12.sp,
                            color = CodexColors.AccentSoft,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onOpenUrl(appUpdate.htmlUrl!!) }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
                if (commitUpdate != null) {
                    if (appUpdate != null) {
                        HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 10.dp))
                    }
                    Text(
                        text = L10n.t(
                            "GitHub 仓库有新推送（main）",
                            "GitHub 儲存庫有新推送（main）",
                            "New push to GitHub main",
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = CodexColors.TextPrimary,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = L10n.t(
                            "${commitUpdate.shortSha} · ${formatUpdateTime(commitUpdate.dateMs)}",
                            "${commitUpdate.shortSha} · ${formatUpdateTime(commitUpdate.dateMs)}",
                            "${commitUpdate.shortSha} · ${formatUpdateTime(commitUpdate.dateMs)}",
                        ),
                        fontSize = 11.sp,
                        color = CodexColors.TextMuted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = commitUpdate.summary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = CodexColors.TextSecondary,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = L10n.t(
                            "新提交尚未发布安装包；发布 Release 后可直接在应用内下载并自动安装，无需打开浏览器。",
                            "新提交尚未發佈安裝包；發佈 Release 後可直接在應用內下載並自動安裝，無需開啟瀏覽器。",
                            "This new commit has no APK yet; once a Release is published you can download and auto-install it right in the app, without opening a browser.",
                        ),
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                    if (!commitUpdate.htmlUrl.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = L10n.t("在 GitHub 查看提交 ›", "在 GitHub 檢視提交 ›", "View commit on GitHub ›"),
                            fontSize = 12.sp,
                            color = CodexColors.AccentSoft,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onOpenUrl(commitUpdate.htmlUrl) }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
                if (codexUpdate != null) {
                    if (appUpdate != null || commitUpdate != null) {
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(
                        text = stringResource(
                            R.string.update_codex_line,
                            UpdateChecker.CODEX_ENGINE_VERSION,
                            codexUpdate,
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = CodexColors.TextPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.update_codex_note, codexUpdate),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = CodexColors.TextSecondary,
                    )
                }
                if (appUpdate == null && codexUpdate == null && commitUpdate == null) {
                    Text(stringResource(R.string.more_up_to_date, BuildConfig.VERSION_NAME), fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            when {
                appUpdate != null && hasDownloaded && !state.updateDownloading -> {
                    BouncyTextButton(onClick = onInstall) {
                        Text(L10n.t("安装", "安裝", "Install"), color = CodexColors.AccentSoft, fontWeight = FontWeight.Medium)
                    }
                }

                appUpdate != null && state.updateDownloading -> {
                    BouncyTextButton(onClick = onDismiss) {
                        Text(L10n.t("后台下载", "背景下載", "Download in background"), color = CodexColors.TextSecondary)
                    }
                }

                appUpdate != null && UpdateChecker.isApkDownloadUrl(appUpdate.downloadUrl) -> {
                    BouncyTextButton(onClick = onDownload) {
                        Text(
                            text = if (state.updateDownloadError != null || state.updateDownloadedBytes > 0L) {
                                L10n.t("继续下载并安装", "繼續下載並安裝", "Resume & install")
                            } else {
                                L10n.t("直接下载并安装", "直接下載並安裝", "Download & install")
                            },
                            color = CodexColors.AccentSoft,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                appUpdate != null -> {
                    BouncyTextButton(onClick = onRetryCheck) {
                        Text(L10n.t("重新检查", "重新檢查", "Check again"), color = CodexColors.AccentSoft)
                    }
                }

                commitUpdate != null -> {
                    BouncyTextButton(onClick = onRetryCheck) {
                        Text(L10n.t("重新检查", "重新檢查", "Check again"), color = CodexColors.AccentSoft)
                    }
                }

                else -> {
                    BouncyTextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.common_ok), color = CodexColors.AccentSoft)
                    }
                }
            }
        },
        dismissButton = if (appUpdate != null || codexUpdate != null || commitUpdate != null) {
            {
                TextButton(onClick = onDismiss) {
                    Text(
                        if (state.updateDownloading) L10n.t("隐藏", "隱藏", "Hide") else stringResource(R.string.update_later),
                        color = CodexColors.TextSecondary,
                    )
                }
            }
        } else {
            null
        },
    )
}

private fun formatUpdateBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatUpdateDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    return if (s < 60L) "${s}s" else "${s / 60L}m ${s % 60L}s"
}

private fun formatUpdateTime(ms: Long): String =
    if (ms <= 0L) "" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ms))

@Composable
private fun MoreRow(label: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 15.sp,
        color = when {
            !enabled -> CodexColors.TextMuted
            danger -> CodexColors.Danger
            else -> CodexColors.TextPrimary
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .bouncyClickable(enabled = enabled, pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 11.dp),
    )
}
