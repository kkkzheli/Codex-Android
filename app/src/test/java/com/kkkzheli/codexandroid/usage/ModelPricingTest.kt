// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.usage

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPricingTest {
    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(year, month - 1, day, hour, minute, 0)
        return cal.timeInMillis / 1000L
    }

    @Test
    fun catalog_loads_seeded_and_extra_models() {
        assertTrue(PricingCatalog.size >= 280)
        val flash = PricingCatalog.lookup("deepseek-v4-flash[1M]")!!
        assertEquals("deepseek-v4-flash", flash.modelId)
        assertEquals(0.3, flash.inputPerMillion, 1e-9)
        assertEquals(1.2, flash.outputPerMillion, 1e-9)
        assertEquals(0.006, flash.cacheReadPerMillion, 1e-9)
        val pro = PricingCatalog.lookup("deepseek-v4-pro")!!
        assertEquals(1.32, pro.inputPerMillion, 1e-9)
        assertEquals(3.96, pro.outputPerMillion, 1e-9)
        assertEquals(0.044, pro.cacheReadPerMillion, 1e-9)
    }

    @Test
    fun catalog_lookup_fallbacks_handle_prefix_suffix_and_dates() {
        assertEquals("deepseek-v4-flash", PricingCatalog.lookup("deepseek/deepseek-v4-flash")?.modelId)
        assertEquals("claude-sonnet-4-6", PricingCatalog.lookup("claude-sonnet-4-6-high")?.modelId)
        assertEquals("deepseek-v4-flash", PricingCatalog.lookup("deepseek-v4-flash-20260201")?.modelId)
        assertNotNull(PricingCatalog.lookup("claude-sonnet-4-6-thinking"))
        assertNull(PricingCatalog.lookup(""))
        assertNull(PricingCatalog.lookup("totally-unknown-model-xyz"))
        assertEquals("gpt-5.4", PricingCatalog.cleanModelId("gpt-5.4 [1M]"))
    }

    @Test
    fun family_recognizes_deepseek_v4_plus_flash_and_pro_aliases() {
        assertEquals("FLASH", PeakPricing.family("deepseek-v4-flash"))
        assertEquals("FLASH", PeakPricing.family("deepseek-flash"))
        assertEquals("FLASH", PeakPricing.family("deepseek-v4.1-flash"))
        assertEquals("FLASH", PeakPricing.family("deepseek-v4-1-flash"))
        assertEquals("FLASH", PeakPricing.family("deepseek-v4p1-flash"))
        assertEquals("PRO", PeakPricing.family("deepseek-v4-pro"))
        assertEquals("PRO", PeakPricing.family("deepseek-v4.1-pro"))
        assertNull(PeakPricing.family("deepseek-chat"))
        assertNull(PeakPricing.family("deepseek-reasoner"))
        assertNull(PeakPricing.family("deepseek-v4-lite"))
        assertFalse(PeakPricing.hasPeakHours("deepseek-v3.2"))
        assertTrue(PeakPricing.hasPeakHours("deepseek-v4-flash"))
    }

    @Test
    fun deepseek_schedule_peak_windows_weekends_and_holidays() {
        // 2026-08-18 is a Tuesday, after the 2026-08-17 effective date.
        assertEquals(PeakTier.PEAK, PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 8, 18, 1)))
        assertEquals(PeakTier.PEAK, PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 8, 18, 3, 59)))
        assertEquals(PeakTier.OFF_PEAK, PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 8, 18, 4)))
        assertEquals(PeakTier.PEAK, PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 8, 18, 6)))
        assertEquals(PeakTier.PEAK, PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 8, 18, 9, 59)))
        assertEquals(PeakTier.OFF_PEAK, PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 8, 18, 10)))
        assertEquals(PeakTier.OFF_PEAK, PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 8, 18, 5)))
        assertEquals(PeakTier.OFF_PEAK, PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 8, 22, 2)))
        assertEquals(PeakTier.OFF_PEAK, PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 10, 1, 2)))
        assertNull(PeakPricing.tierAt(PeakSchedule.DEEPSEEK, utc(2026, 8, 16, 2)))
        assertNull(PeakPricing.tier(PeakSchedule.DEEPSEEK, "deepseek-chat", utc(2026, 8, 18, 2)))
    }

    @Test
    fun schedule_for_known_provider_addresses() {
        assertEquals(PeakSchedule.DEEPSEEK, PeakPricing.scheduleFor("https://api.deepseek.com/v1"))
        assertEquals(PeakSchedule.DEEPSEEK, PeakPricing.scheduleFor("https://deepseek.api.deepseek.com:443"))
        assertEquals(PeakSchedule.DEEPSEEK, PeakPricing.scheduleFor("https://dashscope.aliyuncs.com/compatible-mode/v1"))
        assertEquals(PeakSchedule.OLLAMA, PeakPricing.scheduleFor("https://ollama.com/v1"))
        assertEquals(PeakSchedule.WEEKDAYS, PeakPricing.scheduleFor("https://opencode.ai/zen/go/v1"))
        assertNull(PeakPricing.scheduleFor("https://opencode.ai/v1"))
        assertNull(PeakPricing.scheduleFor("https://aihubmix.com/v1"))
        assertNull(PeakPricing.scheduleFor("https://api.deepseek.com.evil.example/v1"))
        assertNull(PeakPricing.scheduleFor("https://example.com/v1"))
        assertNull(PeakPricing.scheduleFor(null))
    }

    @Test
    fun adjust_halves_official_peak_table_off_peak_and_doubles_offpeak_tables_at_peak() {
        val officialFlash = ModelPrice("deepseek-flash", "DeepSeek", 0.3, 1.2, 0.006, 0.0)
        val offPeak = PeakPricing.adjust(officialFlash, "deepseek-flash", PeakTier.OFF_PEAK)
        assertEquals(0.15, offPeak.inputPerMillion, 1e-9)
        assertEquals(0.6, offPeak.outputPerMillion, 1e-9)
        assertEquals(0.003, offPeak.cacheReadPerMillion, 1e-9)
        val peak = PeakPricing.adjust(officialFlash, "deepseek-flash", PeakTier.PEAK)
        assertEquals(0.3, peak.inputPerMillion, 1e-9)

        val offPeakTable = ModelPrice("deepseek-pro", "DeepSeek", 0.66, 1.98, 0.022, 0.0)
        val doubled = PeakPricing.adjust(offPeakTable, "deepseek-v4-pro", PeakTier.PEAK)
        assertEquals(1.32, doubled.inputPerMillion, 1e-9)
        assertEquals(3.96, doubled.outputPerMillion, 1e-9)
        assertEquals(0.044, doubled.cacheReadPerMillion, 1e-9)
        assertEquals(0.66, PeakPricing.adjust(offPeakTable, "deepseek-v4-pro", PeakTier.OFF_PEAK).inputPerMillion, 1e-9)
    }

    @Test
    fun effective_pricing_applies_tier_only_for_known_deepseek_provider() {
        val peakSec = utc(2026, 8, 18, 2)
        val peak = PricingCatalog.effective("deepseek-v4-flash", "https://api.deepseek.com/v1", peakSec * 1000L)!!
        assertEquals(PeakTier.PEAK, peak.tier)
        assertEquals(0.3, peak.price.inputPerMillion, 1e-9)

        val offSec = utc(2026, 8, 18, 12)
        val off = PricingCatalog.effective("deepseek-v4-flash", "https://api.deepseek.com/v1", offSec * 1000L)!!
        assertEquals(PeakTier.OFF_PEAK, off.tier)
        assertEquals(0.15, off.price.inputPerMillion, 1e-9)
        assertEquals(0.6, off.price.outputPerMillion, 1e-9)

        val custom = PricingCatalog.effective("deepseek-v4-flash", "https://example.com/v1", peakSec * 1000L)!!
        assertNull(custom.tier)
        assertEquals(0.3, custom.price.inputPerMillion, 1e-9)
        assertNull(PricingCatalog.effective("totally-unknown-model-xyz", "https://api.deepseek.com", peakSec * 1000L))
    }

    @Test
    fun cost_breakdown_matches_cc_switch_off_peak_example() {
        val breakdown = TokenAccounting.breakdown(
            inputTokens = 196_415,
            cachedInputTokens = 192_768,
            cacheWriteInputTokens = 0,
            outputTokens = 525,
            reasoningOutputTokens = 0,
            totalTokens = 196_940,
        )
        val price = ModelPrice("deepseek-flash", "DeepSeek", 0.15, 0.6, 0.003, 0.0)
        val cost = PricingCatalog.calculateCost(breakdown, price)
        assertEquals(3_647L, breakdown.freshInputTokens)
        assertEquals(0.00054705, cost.inputCostUsd, 1e-10)
        assertEquals(0.000315, cost.outputCostUsd, 1e-10)
        assertEquals(0.000578304, cost.cacheReadCostUsd, 1e-10)
        assertEquals(0.001440354, cost.totalCostUsd, 1e-10)
        assertEquals("$0.0014", UsageCostFormat.usd(cost.totalCostUsd))
        assertEquals("$0.15", UsageCostFormat.ratePerMillion(0.15))
        assertEquals("12.5 tok/s", UsageCostFormat.tps(12.5))
    }

    @Test
    fun request_log_builder_captures_tokens_cost_tier_and_estimated_speed() {
        val peakSec = utc(2026, 8, 18, 2)
        val entry = RequestLogBuilder.build(
            createdAtMs = peakSec * 1000L + 5_000L,
            requestStartedAtMs = peakSec * 1000L,
            threadId = "thread-1",
            turnId = "turn-1",
            providerId = "deepseek",
            providerName = "DeepSeek 官方",
            model = "deepseek-v4-flash[1M]",
            reasoningEffort = "high",
            inputTokens = 196_415,
            cachedInputTokens = 192_768,
            cacheWriteInputTokens = 0,
            outputTokens = 525,
            reasoningOutputTokens = 100,
            totalTokens = 196_940,
            durationMs = 5_000L,
            baseUrl = "https://api.deepseek.com/v1",
        )
        assertEquals("deepseek-v4-flash", entry.model)
        assertEquals("deepseek-v4-flash", entry.pricingModel)
        assertEquals(PeakTier.PEAK, entry.tier)
        assertTrue(entry.priced)
        assertEquals(0.0010941, entry.inputCostUsd, 1e-10)
        assertEquals(0.00063, entry.outputCostUsd, 1e-10)
        assertEquals(0.001156608, entry.cacheReadCostUsd, 1e-10)
        assertEquals(0.002880708, entry.totalCostUsd, 1e-10)
        assertEquals(105.0, entry.outputTps!!, 1e-9)
        assertTrue(entry.tpsEstimated)
        assertEquals(3_647L, entry.breakdown.freshInputTokens)
        assertEquals(192_768L, entry.breakdown.cacheReadTokens)
        assertEquals(196_940L, entry.totalTokens)
        assertEquals(525L - 100L, entry.breakdown.nonReasoningOutputTokens)
        assertEquals("DeepSeek 官方", entry.displayProvider)
    }

    @Test
    fun request_log_builder_marks_unpriced_and_skips_small_speed_samples() {
        val entry = RequestLogBuilder.build(
            createdAtMs = 1_000L,
            requestStartedAtMs = 0L,
            threadId = "t",
            turnId = "u",
            providerId = "custom",
            providerName = "Custom",
            model = "unknown-model-xyz",
            reasoningEffort = null,
            inputTokens = 100,
            cachedInputTokens = 0,
            cacheWriteInputTokens = 0,
            outputTokens = 50,
            reasoningOutputTokens = 0,
            totalTokens = 150,
            durationMs = 900L,
            baseUrl = "https://example.com",
        )
        assertFalse(entry.priced)
        assertNull(entry.outputTps)
        assertEquals(0.0, entry.totalCostUsd, 1e-12)
        assertNull(RequestLogBuilder.estimateTps(250, 900))
        assertNull(RequestLogBuilder.estimateTps(300_000, 1_000))
        assertEquals(50.0, RequestLogBuilder.estimateTps(250, 5_000)!!, 1e-9)
    }

    @Test
    fun stats_summarize_weighted_cache_hit_and_speed() {
        fun entry(cacheRead: Long, fresh: Long, out: Long, tps: Double?, ms: Long?) = RequestLogEntry(
            id = "$cacheRead-$fresh-$out",
            createdAtMs = 1L,
            inputTokens = cacheRead + fresh,
            cachedInputTokens = cacheRead,
            outputTokens = out,
            totalTokens = cacheRead + fresh + out,
            durationMs = ms,
            outputTps = tps,
            totalCostUsd = 0.1,
            priced = true,
        )
        val stats = RequestLogStatsCalculator.summarize(
            listOf(
                entry(900, 100, 1_000, 100.0, 10_000),
                entry(0, 1_000, 500, 50.0, 10_000),
            ),
        )
        assertEquals(2, stats.requests)
        assertEquals(0.2, stats.totalCostUsd, 1e-9)
        assertEquals(3_500L, stats.realTokens)
        assertEquals(900.0 / 2_000.0, stats.cacheHitRate!!, 1e-9)
        assertEquals(1_500.0 * 1000.0 / 20_000.0, stats.avgTps!!, 1e-9)
        assertEquals("45%", stats.cacheHitRate.percentText())
        assertEquals("—", RequestLogStatsCalculator.summarize(emptyList()).cacheHitRate.percentText())
    }

    @Test
    fun request_log_store_roundtrips_caps_and_tolerates_corruption() {
        val first = RequestLogEntry(
            id = "a",
            createdAtMs = 123L,
            providerName = "DeepSeek",
            model = "deepseek-v4-flash",
            inputTokens = 10,
            cachedInputTokens = 4,
            outputTokens = 5,
            totalTokens = 15,
            pricingTier = "off_peak",
            totalCostUsd = 0.0001,
            priced = true,
        )
        val restored = RequestLogStore.decode(RequestLogStore.encode(listOf(first))).single()
        assertEquals(first, restored)
        assertEquals(PeakTier.OFF_PEAK, restored.tier)
        assertEquals(emptyList<RequestLogEntry>(), RequestLogStore.decode("not json"))
        assertEquals(emptyList<RequestLogEntry>(), RequestLogStore.decode(null))

        var list = emptyList<RequestLogEntry>()
        for (i in 0 until 505) list = RequestLogStore.append(list, first.copy(id = "id-$i", createdAtMs = i.toLong()))
        assertEquals(RequestLogStore.MAX_ENTRIES, list.size)
        assertEquals("id-504", list.first().id)
    }
}
