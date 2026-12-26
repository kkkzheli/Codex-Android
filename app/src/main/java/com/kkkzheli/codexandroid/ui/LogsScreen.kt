// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.logs.LogRecord
import com.kkkzheli.codexandroid.logs.LogRepository
import com.kkkzheli.codexandroid.logs.levelRank
import com.kkkzheli.codexandroid.logs.normalizeLevel
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LogsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val filesDir = context.filesDir
    val cacheDir = context.cacheDir
    var refreshTick by remember { mutableIntStateOf(0) }
    var dates by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedDate by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<LogRecord>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var warningsOnly by remember { mutableStateOf(false) }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    LaunchedEffect(refreshTick) {
        loading = true
        val loaded = withContext(Dispatchers.IO) { LogRepository.availableDates(filesDir, cacheDir) }
        dates = loaded
        if (selectedDate == null || selectedDate !in loaded) selectedDate = loaded.firstOrNull()
        if (loaded.isEmpty()) {
            entries = emptyList()
            loading = false
        }
    }
    LaunchedEffect(selectedDate, refreshTick) {
        val date = selectedDate ?: return@LaunchedEffect
        loading = true
        entries = withContext(Dispatchers.IO) { LogRepository.readDay(filesDir, cacheDir, date) }
        loading = false
    }

    val visible = remember(entries, warningsOnly) {
        if (warningsOnly) entries.filter { levelRank(it.level) >= 3 } else entries
    }
    val warnCount = entries.count { it.normalizedLevel == "WARN" }
    val errorCount = entries.count { it.normalizedLevel == "ERROR" }

    Column(modifier = modifier.fillMaxSize().navigationBarsPadding()) {
        SettingsTopBar(
            label = L10n.t("运行日志", "執行日誌", "Logs"),
            onBack = onBack,
        )
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = L10n.t("运行日志", "執行日誌", "Logs"),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CodexColors.TextPrimary,
                    )
                    Text(
                        text = L10n.t(
                            "按日期查看应用与 Codex 引擎日志；WARN 橙色、ERROR 红色高亮",
                            "依日期檢視應用程式與 Codex 引擎日誌；WARN 橙色、ERROR 紅色凸顯",
                            "Browse app and Codex engine logs by date; WARN is orange and ERROR is red",
                        ),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = CodexColors.TextSecondary,
                    )
                }
                TextButton(onClick = { refreshTick++ }) {
                    Text(L10n.t("刷新", "重新整理", "Refresh"), color = CodexColors.AccentSoft)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (dates.isEmpty()) {
                Text(
                    text = L10n.t("暂无日志文件", "尚無日誌檔案", "No log files yet"),
                    fontSize = 13.sp,
                    color = CodexColors.TextMuted,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    dates.forEach { date ->
                        val selected = date == selectedDate
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) CodexColors.Accent else CodexColors.Card,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { selectedDate = date },
                        ) {
                            Text(
                                text = if (date == today) L10n.t("今天 · $date", "今天 · $date", "Today · $date") else date,
                                fontSize = 12.sp,
                                color = if (selected) Color(0xFF0D0D0D) else CodexColors.TextPrimary,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterPill(
                    text = L10n.t("全部", "全部", "All"),
                    selected = !warningsOnly,
                    onClick = { warningsOnly = false },
                )
                FilterPill(
                    text = L10n.t("仅警告与错误", "僅警告與錯誤", "Warnings & errors"),
                    selected = warningsOnly,
                    onClick = { warningsOnly = true },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = L10n.t(
                        "共 ${entries.size} 条 · 警告 $warnCount · 错误 $errorCount",
                        "共 ${entries.size} 筆 · 警告 $warnCount · 錯誤 $errorCount",
                        "${entries.size} entries · $warnCount warnings · $errorCount errors",
                    ),
                    fontSize = 11.sp,
                    color = CodexColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            when {
                loading -> Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp, color = CodexColors.TextSecondary)
                }

                visible.isEmpty() -> Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (warningsOnly) {
                            L10n.t("这一天没有警告或错误日志", "這一天沒有警告或錯誤日誌", "No warnings or errors on this day")
                        } else {
                            L10n.t("这一天没有日志", "這一天沒有日誌", "No logs on this day")
                        },
                        fontSize = 13.sp,
                        color = CodexColors.TextMuted,
                    )
                }

                else -> LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    itemsIndexed(
                        items = visible,
                        key = { index, entry -> "${entry.source}:${entry.timestampMs}:$index" },
                    ) { _, entry ->
                        LogRow(entry)
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) CodexColors.MenuSelected else CodexColors.Card,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = if (selected) CodexColors.TextPrimary else CodexColors.TextSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun LogRow(entry: LogRecord) {
    val level = normalizeLevel(entry.level)
    val color = levelColor(level)
    val high = levelRank(level) >= 3
    var expanded by remember(entry) { mutableStateOf(false) }
    val longMessage = entry.message.length > 280 || entry.message.count { it == '\n' } > 4
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = longMessage) { expanded = !expanded }
            .background(if (high) color.copy(alpha = 0.12f) else Color.Transparent),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(if (high) color else Color.Transparent),
            )
            Column(modifier = Modifier.weight(1f).padding(horizontal = 9.dp, vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = LogRepository.formatTime(entry.timestampMs),
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = CodexColors.TextMuted,
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(color = color.copy(alpha = 0.20f), shape = RoundedCornerShape(4.dp)) {
                        Text(
                            text = level,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = color,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = entry.source,
                        fontSize = 10.5.sp,
                        color = CodexColors.TextSecondary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = entry.tag,
                        fontSize = 10.5.sp,
                        color = CodexColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = entry.message.ifBlank { "(empty)" },
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (high) CodexColors.TextPrimary else CodexColors.TextSecondary,
                    maxLines = if (expanded) Int.MAX_VALUE else 5,
                    overflow = TextOverflow.Ellipsis,
                )
                if (longMessage && !expanded) {
                    Text(
                        text = L10n.t("点击展开全文", "點擊展開全文", "Tap to expand"),
                        fontSize = 10.sp,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = CodexColors.Divider)
    }
}

private fun levelColor(level: String): Color = when (normalizeLevel(level)) {
    "ERROR" -> CodexColors.Danger
    "WARN" -> CodexColors.Orange
    "INFO" -> CodexColors.AccentSoft
    "DEBUG" -> Color(0xFFB4BAC2)
    else -> CodexColors.TextMuted
}
