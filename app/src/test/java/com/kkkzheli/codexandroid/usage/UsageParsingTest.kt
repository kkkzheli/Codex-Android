// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.usage

import java.util.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageParsingTest {
    @Test
    fun wham_usage_parses_free_plan_monthly_window() {
        val raw = """
            {"user_id":"u","account_id":"a","email":"x@example.com","plan_type":"free",
             "rate_limit":{"allowed":true,"limit_reached":false,
               "primary_window":{"used_percent":2,"limit_window_seconds":2592000,"reset_after_seconds":1000,"reset_at":1799666931},
               "secondary_window":null},
             "credits":{"has_credits":false,"unlimited":false,"balance":null}}
        """.trimIndent()
        val snap = UsageParsing.parseWhamUsage(raw)!!
        assertEquals("free", snap.planType)
        assertEquals(1, snap.windows.size)
        val w = snap.windows[0]
        assertEquals(2, w.usedPercent)
        assertEquals(98, w.remainingPercent)
        assertEquals(2_592_000L, w.windowSeconds)
        assertEquals(1799666931L, w.resetsAtEpochSec)
        assertEquals(false, snap.credits!!.hasCredits)
        assertEquals(false, snap.limitReached)
    }

    @Test
    fun wham_usage_exposes_five_hour_and_weekly_windows() {
        val raw = """
            {"plan_type":"plus","rate_limit":{"limit_reached":true,
              "primary_window":{"used_percent":40,"limit_window_seconds":18000,"reset_after_seconds":3600},
              "secondary_window":{"used_percent":88,"limit_window_seconds":604800,"reset_at":1799000000}},
             "credits":{"has_credits":true,"unlimited":false,"balance":"12.50"}}
        """.trimIndent()
        val snap = UsageParsing.parseWhamUsage(raw, nowSec = 1_000_000L)!!
        assertEquals(listOf(18_000L, 604_800L), snap.windows.map { it.windowSeconds })
        assertEquals(1_003_600L, snap.windows[0].resetsAtEpochSec)
        assertEquals(12, snap.windows[1].remainingPercent)
        assertEquals("12.50", snap.credits!!.balance)
        assertTrue(snap.limitReached)
    }

    @Test
    fun codex_rate_limits_parse_primary_and_secondary() {
        val raw = """
            {"rateLimits":{"primary":{"usedPercent":10,"windowDurationMins":300,"resetsAt":1790000000},
                           "secondary":{"usedPercent":25,"windowDurationMins":10080,"resetsAt":1790500000},
                           "credits":{"hasCredits":false,"unlimited":true,"balance":null},
                           "planType":"pro"},
             "rateLimitsByLimitId":{"codex":{"primary":{"usedPercent":10,"windowDurationMins":300,"resetsAt":1790000000},
                                             "secondary":{"usedPercent":25,"windowDurationMins":10080,"resetsAt":1790500000},
                                             "credits":{"hasCredits":false,"unlimited":true,"balance":null},
                                             "planType":"pro","rateLimitReachedType":null}}}
        """.trimIndent()
        val snap = UsageParsing.parseRateLimits(raw)!!
        assertEquals("pro", snap.planType)
        assertEquals(2, snap.windows.size)
        assertEquals(18_000L, snap.windows[0].windowSeconds)
        assertEquals(604_800L, snap.windows[1].windowSeconds)
        assertEquals(90, snap.windows[0].remainingPercent)
        assertEquals(75, snap.windows[1].remainingPercent)
        assertTrue(snap.credits!!.unlimited)
        assertEquals(false, snap.limitReached)
    }

    @Test
    fun codex_rate_limits_without_primary_returns_null() {
        assertNull(UsageParsing.parseRateLimits("{}"))
    }

    @Test
    fun token_usage_parses_summary_and_daily_buckets() {
        val raw = """
            {"summary":{"lifetimeTokens":123456,"peakDailyTokens":9000,"currentStreakDays":3,"longestStreakDays":7,"longestRunningTurnSec":420},
             "dailyUsageBuckets":[{"startDate":"2026-12-25","tokens":5000},{"startDate":"2026-12-24","tokens":1000}]}
        """.trimIndent()
        val usage = UsageParsing.parseTokenUsage(raw)!!
        assertEquals(123456L, usage.lifetimeTokens)
        assertEquals(9000L, usage.peakDailyTokens)
        assertEquals(3L, usage.currentStreakDays)
        assertEquals(7L, usage.longestStreakDays)
        assertEquals(420L, usage.longestRunningTurnSec)
        assertEquals(5000L, usage.todayTokens)
        assertEquals(listOf("2026-12-24", "2026-12-25"), usage.dailyBuckets.map { it.startDate })
    }

    @Test
    fun thread_token_usage_notification_parses_total_and_context_window() {
        val params = Json.parseToJsonElement(
            """{"threadId":"t1","turnId":"u1","tokenUsage":{"last":{"inputTokens":1,"cachedInputTokens":0,"outputTokens":1,"reasoningOutputTokens":0,"totalTokens":2},
               "total":{"inputTokens":1200,"cachedInputTokens":200,"outputTokens":300,"reasoningOutputTokens":50,"totalTokens":1500},
               "modelContextWindow":258400}}""",
        ).jsonObject
        val usage = UsageParsing.parseThreadTokenUsage(params)!!
        assertEquals(1200L, usage.inputTokens)
        assertEquals(300L, usage.outputTokens)
        assertEquals(50L, usage.reasoningOutputTokens)
        assertEquals(1500L, usage.totalTokens)
        assertEquals(258400L, usage.contextWindow)
        assertEquals(2L, usage.lastTotalTokens)
        assertEquals(1L, usage.lastInputTokens)
        assertEquals(1L, usage.lastOutputTokens)
        assertEquals(2L, usage.contextTokens)
    }

    @Test
    fun thread_token_usage_parses_cache_write_and_snake_case_aliases() {
        val params = Json.parseToJsonElement(
            """{"tokenUsage":{"last":{"inputTokens":100,"cachedInputTokens":60,"cacheWriteInputTokens":10,"outputTokens":20,"reasoningOutputTokens":5,"totalTokens":120},
               "total":{"input_tokens":1000,"cached_input_tokens":700,"cache_write_input_tokens":100,"output_tokens":200,"reasoning_output_tokens":50,"total_tokens":1200},
               "model_context_window":950000}}""",
        ).jsonObject
        val usage = UsageParsing.parseThreadTokenUsage(params)!!
        assertEquals(1000L, usage.inputTokens)
        assertEquals(700L, usage.cachedInputTokens)
        assertEquals(100L, usage.cacheWriteInputTokens)
        assertEquals(200L, usage.outputTokens)
        assertEquals(50L, usage.reasoningOutputTokens)
        assertEquals(950000L, usage.contextWindow)
        assertEquals(10L, usage.lastCacheWriteInputTokens)
        assertEquals(200L, usage.totalBreakdown.freshInputTokens)
        assertEquals(30L, usage.lastBreakdown.freshInputTokens)
        assertEquals(1200L, usage.totalBreakdown.consumedTokens)
        assertEquals(120L, usage.lastBreakdown.consumedTokens)
    }

    @Test
    fun compaction_context_uses_last_usage_not_cumulative_total() {
        val before = UsageParsing.parseThreadTokenUsage(
            Json.parseToJsonElement(
                """{"tokenUsage":{"last":{"inputTokens":90000,"cachedInputTokens":0,"outputTokens":1000,"reasoningOutputTokens":0,"totalTokens":91000},
                   "total":{"inputTokens":200000,"cachedInputTokens":0,"outputTokens":2000,"reasoningOutputTokens":0,"totalTokens":202000},
                   "modelContextWindow":258400}}""",
            ).jsonObject,
        )!!
        val after = UsageParsing.parseThreadTokenUsage(
            Json.parseToJsonElement(
                """{"tokenUsage":{"last":{"inputTokens":12000,"cachedInputTokens":0,"outputTokens":300,"reasoningOutputTokens":0,"totalTokens":12300},
                   "total":{"inputTokens":212000,"cachedInputTokens":0,"outputTokens":2300,"reasoningOutputTokens":0,"totalTokens":214300},
                   "modelContextWindow":258400}}""",
            ).jsonObject,
        )!!
        assertTrue(before.contextTokens > after.contextTokens)
        assertEquals(35, ((before.contextTokens * 100) / 258400).toInt())
        assertEquals(4, ((after.contextTokens * 100) / 258400).toInt())
    }

    @Test
    fun thread_usage_groups_are_summed() {
        val raw = """
            {"summary":{"lifetimeTokens":1000},
             "threadUsage":{"threadId":"t1","estimatedUsageCreditsMicros":5,
               "groups":[{"model":"gpt-5","inputTokens":100,"cachedInputTokens":20,"outputTokens":30,"totalTokens":130,"estimatedUsageCreditsMicros":2},
                         {"model":"gpt-5","inputTokens":50,"cachedInputTokens":0,"outputTokens":10,"totalTokens":60,"estimatedUsageCreditsMicros":1}]}}
        """.trimIndent()
        val usage = UsageParsing.parseThreadUsage(raw)!!
        assertEquals(150L, usage.inputTokens)
        assertEquals(20L, usage.cachedInputTokens)
        assertEquals(40L, usage.outputTokens)
        assertEquals(190L, usage.totalTokens)
        assertNull(UsageParsing.parseThreadUsage("""{"summary":{}}"""))
    }

    @Test
    fun profile_parses_me_response() {
        val p = UsageParsing.parseProfile("""{"object":"user","id":"user-1","name":"Test User","email":"a@b.c","picture":"https://example.com/p.png"}""")!!
        assertEquals("Test User", p.displayName)
        assertEquals("a@b.c", p.email)
        assertEquals("https://example.com/p.png", p.pictureUrl)
    }

    @Test
    fun window_labels_match_desktop_rows() {
        assertEquals("5 小时", UsageFormat.windowLabel(18_000))
        assertEquals("每周", UsageFormat.windowLabel(604_800))
        assertEquals("1 个月", UsageFormat.windowLabel(2_592_000))
        assertEquals("1 天", UsageFormat.windowLabel(86_400))
        assertEquals("3 天", UsageFormat.windowLabel(259_200))
        assertEquals("", UsageFormat.windowLabel(null))
    }

    @Test
    fun reset_label_uses_date_or_time() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = 1_800_000_000L // 2027-01-15 08:00 UTC
        val sameDay = now + 3 * 3600L
        assertEquals("11:00", UsageFormat.resetLabel(sameDay, now, utc))
        val later = now + 5 * 86_400L
        assertEquals("1月20日", UsageFormat.resetLabel(later, now, utc))
        assertEquals("即将重置", UsageFormat.resetLabel(now - 1, now, utc))
        assertEquals("", UsageFormat.resetLabel(null, now, utc))
    }

    @Test
    fun plan_and_token_formatting() {
        assertEquals("Free", UsageFormat.planLabel("free"))
        assertEquals("Pro Max", UsageFormat.planLabel("promax"))
        assertEquals("Team", UsageFormat.planLabel("team"))
        assertEquals("", UsageFormat.planLabel(null))
        assertEquals("1.2M", UsageFormat.tokenCount(1_234_567L))
        assertEquals("1k", UsageFormat.tokenCount(1000L))
        assertEquals("1.2k", UsageFormat.tokenCount(1_234L))
        assertEquals("12.3k", UsageFormat.tokenCount(12_345L))
        assertEquals("1M", UsageFormat.tokenCount(999_999L))
        assertEquals("999", UsageFormat.tokenCount(999L))
        assertEquals("0", UsageFormat.tokenCount(0L))
        assertEquals("—", UsageFormat.tokenCount(null as Long?))
    }
}
