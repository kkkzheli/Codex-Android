// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import android.app.DatePickerDialog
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
import com.kkkzheli.codexandroid.logs.LogSeverityFilter
import com.kkkzheli.codexandroid.logs.LogTimeSlot
import com.kkkzheli.codexandroid.logs.filterLogRecords
import com.kkkzheli.codexandroid.logs.levelRank
import com.kkkzheli.codexandroid.logs.normalizeLevel
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import java.text.SimpleDateFormat
import java.util.Calendar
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
    var dates by remember { mutableStateOf<List<LogRepository.LogDaySummary>>(emptyList()) }
    var selectedDate by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<LogRecord>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var severityFilter by remember { mutableStateOf(LogSeverityFilter.ALL) }
    var timeSlot by remember { mutableStateOf(LogTimeSlot.ALL) }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    LaunchedEffect(refreshTick) {
        loading = true
        val loaded = withContext(Dispatchers.IO) { LogRepository.availableDays(filesDir, cacheDir) }
        dates = loaded
        if (selectedDate == null) selectedDate = loaded.firstOrNull()?.date
        if (selectedDate == null) {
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

    val timeFiltered = remember(entries, timeSlot) {
        filterLogRecords(entries, LogSeverityFilter.ALL, timeSlot)
    }
    val visible = remember(timeFiltered, severityFilter) {
        filterLogRecords(timeFiltered, severityFilter, LogTimeSlot.ALL)
    }
    val warnCount = timeFiltered.count { it.normalizedLevel == "WARN" }
    val errorCount = timeFiltered.count { it.normalizedLevel == "ERROR" }
    val shownDates = remember(dates, selectedDate) {
        val current = selectedDate
        if (current != null && dates.none { it.date == current }) {
            listOf(LogRepository.LogDaySummary(current, 0, 0)) + dates
        } else {
            dates
        }
    }
    val hasExtraFilter = severityFilter != LogSeverityFilter.ALL || timeSlot != LogTimeSlot.ALL

    fun openDatePicker() {
        val calendar = Calendar.getInstance()
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        selectedDate?.let { date ->
            runCatching { parser.parse(date) }.getOrNull()?.let { calendar.time = it }
        }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                selectedDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH),
        ).apply {
            datePicker.maxDate = System.currentTimeMillis()
            show()
        }
    }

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
                            "按日期与时段筛选应用与 Codex 引擎日志；错误红色标注、警告橙色高亮",
                            "依日期與時段篩選應用程式與 Codex 引擎日誌；錯誤紅色標註、警告橙色凸顯",
                            "Filter app and Codex engine logs by date and time; errors are marked red, warnings orange",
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
            if (dates.isEmpty() && selectedDate == null) {
                Text(
                    text = L10n.t("暂无日志文件", "尚無日誌檔案", "No log files yet"),
                    fontSize = 13.sp,
                    color = CodexColors.TextMuted,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CodexColors.Card,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { openDatePicker() },
                    ) {
                        Text(
                            text = L10n.t("选择日期…", "選擇日期…", "Pick date…"),
                            fontSize = 12.sp,
                            color = CodexColors.AccentSoft,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    shownDates.forEach { day ->
                        val selected = day.date == selectedDate
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) CodexColors.Accent else CodexColors.Card,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { selectedDate = day.date },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (day.date == today) {
                                        L10n.t("今天 · ${day.date}", "今天 · ${day.date}", "Today · ${day.date}")
                                    } else {
                                        day.date
                                    },
                                    fontSize = 12.sp,
                                    color = if (selected) Color(0xFF0D0D0D) else CodexColors.TextPrimary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                if (day.errors > 0) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (selected) Color(0xFF8C1D18) else CodexColors.Danger.copy(alpha = 0.22f),
                                    ) {
                                        Text(
                                            text = L10n.t("错 ${day.errors}", "錯 ${day.errors}", "${day.errors} err"),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Color.White else CodexColors.Danger,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterPill(
                    text = L10n.t("全部", "全部", "All"),
                    selected = severityFilter == LogSeverityFilter.ALL,
                    onClick = { severityFilter = LogSeverityFilter.ALL },
                )
                FilterPill(
                    text = L10n.t("警告与错误", "警告與錯誤", "Warnings & errors"),
                    selected = severityFilter == LogSeverityFilter.WARNINGS_AND_ERRORS,
                    onClick = { severityFilter = LogSeverityFilter.WARNINGS_AND_ERRORS },
                )
                FilterPill(
                    text = L10n.t("仅错误", "僅錯誤", "Errors only"),
                    selected = severityFilter == LogSeverityFilter.ERRORS,
                    onClick = { severityFilter = LogSeverityFilter.ERRORS },
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = L10n.t("时段", "時段", "Time"),
                    fontSize = 11.sp,
                    color = CodexColors.TextMuted,
                )
                LogTimeSlot.entries.forEach { slot ->
                    FilterPill(
                        text = timeSlotLabel(slot),
                        selected = timeSlot == slot,
                        onClick = { timeSlot = slot },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = L10n.t(
                    "共 ${timeFiltered.size} 条 · 警告 $warnCount · 错误 $errorCount",
                    "共 ${timeFiltered.size} 筆 · 警告 $warnCount · 錯誤 $errorCount",
                    "${timeFiltered.size} entries · $warnCount warnings · $errorCount errors",
                ),
                fontSize = 11.sp,
                color = CodexColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (errorCount > 0) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = CodexColors.Danger.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            severityFilter = if (severityFilter == LogSeverityFilter.ERRORS) {
                                LogSeverityFilter.ALL
                            } else {
                                LogSeverityFilter.ERRORS
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(CodexColors.Danger),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = L10n.t(
                                "本时段标注错误 $errorCount 条",
                                "本時段標註錯誤 $errorCount 筆",
                                "$errorCount errors marked in this period",
                            ),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CodexColors.Danger,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (severityFilter == LogSeverityFilter.ERRORS) {
                                L10n.t("取消筛选", "取消篩選", "Clear filter")
                            } else {
                                L10n.t("只看错误", "只看錯誤", "Show errors")
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = CodexColors.Danger,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            when {
                loading -> Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp, color = CodexColors.TextSecondary)
                }

                visible.isEmpty() -> Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = when {
                            hasExtraFilter -> L10n.t(
                                "当前日期与筛选条件下没有日志",
                                "目前日期與篩選條件下沒有日誌",
                                "No logs match the selected date and filters",
                            )
                            else -> L10n.t("这一天没有日志", "這一天沒有日誌", "No logs on this day")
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
private fun timeSlotLabel(slot: LogTimeSlot): String = when (slot) {
    LogTimeSlot.ALL -> L10n.t("全天", "全天", "All day")
    LogTimeSlot.NIGHT -> L10n.t("凌晨 0–6", "凌晨 0–6", "Night 0–6")
    LogTimeSlot.MORNING -> L10n.t("上午 6–12", "上午 6–12", "Morning 6–12")
    LogTimeSlot.AFTERNOON -> L10n.t("下午 12–18", "下午 12–18", "Afternoon 12–18")
    LogTimeSlot.EVENING -> L10n.t("晚上 18–24", "晚上 18–24", "Evening 18–24")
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
    val levelText = when (level) {
        "ERROR" -> L10n.t("错误", "錯誤", "ERROR")
        "WARN" -> L10n.t("警告", "警告", "WARN")
        "INFO" -> L10n.t("信息", "資訊", "INFO")
        "DEBUG" -> L10n.t("调试", "除錯", "DEBUG")
        "TRACE" -> L10n.t("追踪", "追蹤", "TRACE")
        else -> level
    }
    val sourceText = if (entry.source == "App") L10n.t("应用", "應用", "App") else entry.source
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
                            text = levelText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = color,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = sourceText,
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
