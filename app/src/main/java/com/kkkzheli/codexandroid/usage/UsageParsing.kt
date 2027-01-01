// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.usage

import com.kkkzheli.codexandroid.app.L10n
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object UsageParsing {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.num(key: String): Long? =
        (this[key] as? JsonPrimitive)?.content?.toLongOrNull()

    private fun JsonObject.numAny(vararg keys: String): Long? =
        keys.firstNotNullOfOrNull { num(it) }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    private fun parseElement(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    /** Parses chatgpt.com `GET /backend-api/wham/usage`. */
    fun parseWhamUsage(raw: String, nowSec: Long = System.currentTimeMillis() / 1000L): UsageSnapshot? {
        val root = parseElement(raw) ?: return null
        val rateLimit = root.obj("rate_limit")
        fun window(key: String): QuotaWindow? {
            val w = rateLimit?.obj(key) ?: return null
            val used = w.num("used_percent")?.toInt() ?: return null
            val resetsAt = w.num("reset_at") ?: w.num("reset_after_seconds")?.let { nowSec + it }
            return QuotaWindow(
                usedPercent = used,
                windowSeconds = w.num("limit_window_seconds"),
                resetsAtEpochSec = resetsAt,
            )
        }
        val creditsObj = root.obj("credits")
        val credits = creditsObj?.let {
            QuotaCredits(
                hasCredits = it.bool("has_credits") ?: false,
                unlimited = it.bool("unlimited") ?: false,
                balance = it.str("balance"),
            )
        }
        return UsageSnapshot(
            planType = root.str("plan_type"),
            windows = listOfNotNull(window("primary_window"), window("secondary_window")),
            credits = credits,
            limitReached = rateLimit?.bool("limit_reached") ?: false,
        )
    }

    /**
     * Parses the Codex app-server `account/rateLimits/read` result:
     * `{ rateLimits: RateLimitSnapshot, rateLimitsByLimitId: { codex: RateLimitSnapshot, ... } }`.
     */
    fun parseRateLimits(raw: String): UsageSnapshot? {
        val root = parseElement(raw) ?: return null
        val byId = root.obj("rateLimitsByLimitId")
        val snapshot = byId?.obj("codex")
            ?: byId?.values?.firstOrNull { it is JsonObject } as? JsonObject
            ?: root.obj("rateLimits")
            ?: return null
        fun window(key: String): QuotaWindow? {
            val w = snapshot.obj(key) ?: return null
            val used = w.num("usedPercent")?.toInt() ?: return null
            return QuotaWindow(
                usedPercent = used,
                windowSeconds = w.num("windowDurationMins")?.let { it * 60L },
                resetsAtEpochSec = w.num("resetsAt"),
            )
        }
        val credits = snapshot.obj("credits")?.let {
            QuotaCredits(
                hasCredits = it.bool("hasCredits") ?: false,
                unlimited = it.bool("unlimited") ?: false,
                balance = it.str("balance"),
            )
        }
        return UsageSnapshot(
            planType = snapshot.str("planType"),
            windows = listOfNotNull(window("primary"), window("secondary")),
            credits = credits,
            limitReached = snapshot.str("rateLimitReachedType") != null,
        )
    }

    /** Parses the Codex app-server `account/usage/read` result. */
    fun parseTokenUsage(raw: String): TokenUsageSummary? {
        val root = parseElement(raw) ?: return null
        val summary = root.obj("summary")
        val buckets = root.arr("dailyUsageBuckets").orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val date = o.str("startDate") ?: return@mapNotNull null
            DailyTokenBucket(date, o.num("tokens") ?: 0L)
        }.sortedBy { it.startDate }
        return TokenUsageSummary(
            lifetimeTokens = summary?.num("lifetimeTokens"),
            peakDailyTokens = summary?.num("peakDailyTokens"),
            currentStreakDays = summary?.num("currentStreakDays"),
            longestStreakDays = summary?.num("longestStreakDays"),
            longestRunningTurnSec = summary?.num("longestRunningTurnSec"),
            todayTokens = buckets.lastOrNull()?.tokens,
            dailyBuckets = buckets,
        )
    }

    /** Parses the `thread/tokenUsage/updated` notification params. */
    fun parseThreadTokenUsage(params: JsonObject): ThreadTokenUsage? {
        val usage = params.obj("tokenUsage") ?: return null
        val total = usage.obj("total") ?: return null
        val last = usage.obj("last")
        return ThreadTokenUsage(
            inputTokens = total.numAny("inputTokens", "input_tokens") ?: 0L,
            cachedInputTokens = total.numAny("cachedInputTokens", "cached_input_tokens") ?: 0L,
            cacheWriteInputTokens = total.numAny(
                "cacheWriteInputTokens",
                "cacheCreationInputTokens",
                "cache_write_input_tokens",
            ) ?: 0L,
            outputTokens = total.numAny("outputTokens", "output_tokens") ?: 0L,
            reasoningOutputTokens = total.numAny("reasoningOutputTokens", "reasoning_output_tokens") ?: 0L,
            totalTokens = total.numAny("totalTokens", "total_tokens") ?: 0L,
            contextWindow = usage.numAny("modelContextWindow", "model_context_window"),
            lastTotalTokens = last?.numAny("totalTokens", "total_tokens") ?: 0L,
            lastInputTokens = last?.numAny("inputTokens", "input_tokens") ?: 0L,
            lastCachedInputTokens = last?.numAny("cachedInputTokens", "cached_input_tokens") ?: 0L,
            lastCacheWriteInputTokens = last?.numAny(
                "cacheWriteInputTokens",
                "cacheCreationInputTokens",
                "cache_write_input_tokens",
            ) ?: 0L,
            lastOutputTokens = last?.numAny("outputTokens", "output_tokens") ?: 0L,
            lastReasoningOutputTokens = last?.numAny("reasoningOutputTokens", "reasoning_output_tokens") ?: 0L,
        )
    }

    /** Parses `threadUsage.groups` from `account/usage/read` with a threadId param. */
    fun parseThreadUsage(raw: String): ThreadTokenUsage? {
        val root = parseElement(raw) ?: return null
        val threadUsage = root.obj("threadUsage") ?: return null
        val groups = threadUsage.arr("groups").orEmpty().mapNotNull { it as? JsonObject }
        if (groups.isEmpty()) return null
        var input = 0L
        var cached = 0L
        var output = 0L
        var total = 0L
        for (group in groups) {
            val gIn = group.num("inputTokens") ?: 0L
            val gOut = group.num("outputTokens") ?: 0L
            input += gIn
            cached += group.num("cachedInputTokens") ?: 0L
            output += gOut
            total += group.num("totalTokens") ?: (gIn + gOut)
        }
        if (total <= 0L) return null
        return ThreadTokenUsage(
            inputTokens = input,
            cachedInputTokens = cached,
            outputTokens = output,
            reasoningOutputTokens = 0L,
            totalTokens = total,
        )
    }

    /** Parses chatgpt.com `GET /backend-api/me`. */
    fun parseProfile(raw: String): AccountProfile? {
        val root = parseElement(raw) ?: return null
        return AccountProfile(
            displayName = root.str("name")?.trim()?.ifBlank { null },
            email = root.str("email"),
            pictureUrl = root.str("picture")?.ifBlank { null },
            planType = null,
        )
    }
}

object UsageFormat {
    /** Desktop-style window label: "5 小时", "每周", "1 个月", "1 天", ... */
    fun windowLabel(windowSeconds: Long?, lang: L10n.Lang = L10n.current()): String {
        if (windowSeconds == null || windowSeconds <= 0L) return ""
        return when {
            windowSeconds == 18_000L -> L10n.pick(lang, "5 小时", "5 小時", "5 hours")
            windowSeconds == 604_800L -> L10n.pick(lang, "每周", "每週", "Weekly")
            windowSeconds == 2_592_000L -> L10n.pick(lang, "1 个月", "1 個月", "1 month")
            windowSeconds == 86_400L -> L10n.pick(lang, "1 天", "1 天", "1 day")
            windowSeconds % 86_400L == 0L -> {
                val n = windowSeconds / 86_400L
                if (lang == L10n.Lang.EN) "$n days" else L10n.pick(lang, "$n 天", "$n 天", "")
            }

            windowSeconds % 3_600L == 0L -> {
                val n = windowSeconds / 3_600L
                L10n.pick(lang, "$n 小时", "$n 小時", if (n == 1L) "1 hour" else "$n hours")
            }

            else -> {
                val n = (windowSeconds / 60L).coerceAtLeast(1L)
                L10n.pick(lang, "$n 分钟", "$n 分鐘", "$n min")
            }
        }
    }

    /**
     * Reset time like the desktop usage row ("1月11日"); within the same local day shows "HH:mm"
     * so short 5-hour windows stay readable.
     */
    fun resetLabel(
        resetsAtEpochSec: Long?,
        nowSec: Long,
        zone: TimeZone = TimeZone.getDefault(),
        lang: L10n.Lang = L10n.current(),
    ): String {
        if (resetsAtEpochSec == null) return ""
        if (resetsAtEpochSec <= nowSec) return L10n.pick(lang, "即将重置", "即將重置", "Resets soon")
        val reset = Calendar.getInstance(zone).apply { timeInMillis = resetsAtEpochSec * 1000L }
        val now = Calendar.getInstance(zone).apply { timeInMillis = nowSec * 1000L }
        val sameDay = reset.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
            reset.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            String.format(Locale.US, "%02d:%02d", reset.get(Calendar.HOUR_OF_DAY), reset.get(Calendar.MINUTE))
        } else if (lang == L10n.Lang.EN) {
            SimpleDateFormat("MMM d", Locale.ENGLISH).apply { timeZone = zone }.format(reset.time)
        } else {
            "${reset.get(Calendar.MONTH) + 1}月${reset.get(Calendar.DAY_OF_MONTH)}日"
        }
    }

    fun planLabel(planType: String?): String {
        val raw = planType?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return when (raw.lowercase(Locale.US)) {
            "free" -> "Free"
            "plus" -> "Plus"
            "pro" -> "Pro"
            "prolite" -> "Pro Lite"
            "promax" -> "Pro Max"
            "team" -> "Team"
            "business" -> "Business"
            "enterprise" -> "Enterprise"
            "edu" -> "Edu"
            "go" -> "Go"
            else -> raw.replaceFirstChar { it.uppercase(Locale.US) }
        }
    }

    /** Compact token count: 999, 1.2k, 12.3k, 123.5k, 1.2M. */
    fun tokenCount(tokens: Long): String {
        val value = tokens.coerceAtLeast(0L)
        if (value < 1_000L) return value.toString()
        val thousands = value / 1_000.0
        if (thousands < 999.95) return compactDecimal(thousands) + "k"
        val millions = value / 1_000_000.0
        if (millions < 999.95) return compactDecimal(millions) + "M"
        return compactDecimal(value / 1_000_000_000.0) + "B"
    }

    private fun compactDecimal(value: Double): String =
        String.format(Locale.US, "%.1f", value).removeSuffix(".0")

    fun tokenCount(tokens: Long?): String = if (tokens == null) "—" else tokenCount(tokens)
}
