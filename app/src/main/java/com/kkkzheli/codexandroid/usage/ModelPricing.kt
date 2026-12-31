// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.usage

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/** One row of the bundled price table (USD per million tokens). */
data class ModelPrice(
    val modelId: String,
    val displayName: String,
    val inputPerMillion: Double,
    val outputPerMillion: Double,
    val cacheReadPerMillion: Double = 0.0,
    val cacheCreationPerMillion: Double = 0.0,
)

enum class PeakTier(val storageKey: String) {
    PEAK("peak"),
    OFF_PEAK("off_peak");

    companion object {
        fun fromKey(key: String?): PeakTier? = entries.firstOrNull { it.storageKey == key }
    }
}

enum class PeakSchedule {
    /** DeepSeek official: weekdays 01:00–04:00 and 06:00–10:00 UTC, excluding CN statutory holidays. */
    DEEPSEEK,
    WEEKDAYS,
    DAILY,
    /** Ollama Cloud: weekdays 12:00–18:00 UTC. */
    OLLAMA,
}

/**
 * DeepSeek peak / off-peak billing based on public price data (MIT):
 * peak hours are 2× off-peak; only DeepSeek V4+ Flash/Pro models are time-tiered.
 * https://api-docs.deepseek.com/quick_start/pricing
 */
object PeakPricing {
    /** Effective from 2026-08-17 00:00 Beijing time; earlier requests have no tier. */
    const val STARTED_AT_SEC = 1_786_896_000L

    private data class KnownProvider(val address: String, val schedule: PeakSchedule, val defaultOn: Boolean)

    private val KNOWN_PROVIDERS = listOf(
        KnownProvider("api.deepseek.com", PeakSchedule.DEEPSEEK, true),
        KnownProvider("aliyuncs.com", PeakSchedule.DEEPSEEK, true),
        KnownProvider("api.minimax.cn", PeakSchedule.DEEPSEEK, true),
        KnownProvider("api.minimaxi.com", PeakSchedule.DEEPSEEK, true),
        KnownProvider("api.minimax.io", PeakSchedule.DEEPSEEK, true),
        KnownProvider("api.cline.bot", PeakSchedule.DEEPSEEK, true),
        KnownProvider("ollama.com", PeakSchedule.OLLAMA, true),
        KnownProvider("api.commandcode.ai", PeakSchedule.WEEKDAYS, true),
        KnownProvider("opencode.ai/zen/go", PeakSchedule.WEEKDAYS, true),
        KnownProvider("opencode.ai/inference/go", PeakSchedule.WEEKDAYS, true),
        KnownProvider("opencode.ai", PeakSchedule.WEEKDAYS, false),
        KnownProvider("aihubmix.com", PeakSchedule.DAILY, false),
        KnownProvider("teamorouter.com", PeakSchedule.WEEKDAYS, false),
        KnownProvider("volces.com", PeakSchedule.WEEKDAYS, false),
        KnownProvider("bytepluses.com", PeakSchedule.WEEKDAYS, false),
        KnownProvider("tencent.com", PeakSchedule.WEEKDAYS, false),
        KnownProvider("tencentmaas.com", PeakSchedule.WEEKDAYS, false),
        KnownProvider("tencentmaas.cn", PeakSchedule.WEEKDAYS, false),
        KnownProvider("tencentcloudmaas.com", PeakSchedule.WEEKDAYS, false),
    )

    /** CN statutory holidays that fall on Mon-Fri (off-peak all day). */
    private val HOLIDAYS = setOf(
        Triple(2026, 9, 25),
        Triple(2026, 10, 1), Triple(2026, 10, 2), Triple(2026, 10, 5), Triple(2026, 10, 6), Triple(2026, 10, 7),
        Triple(2027, 1, 1),
        Triple(2027, 2, 5), Triple(2027, 2, 8), Triple(2027, 2, 9), Triple(2027, 2, 10), Triple(2027, 2, 11), Triple(2027, 2, 12),
        Triple(2027, 4, 5),
        Triple(2027, 5, 3), Triple(2027, 5, 4), Triple(2027, 5, 5),
        Triple(2027, 6, 9),
        Triple(2027, 9, 15),
        Triple(2027, 10, 1), Triple(2027, 10, 4), Triple(2027, 10, 5), Triple(2027, 10, 6), Triple(2027, 10, 7),
    )

    private enum class Family { FLASH, PRO }

    /** Returns the family for DeepSeek V4+ Flash/Pro aliases; older V3/R1 models return null. */
    fun family(model: String): String? {
        val lower = model.lowercase(Locale.US)
        val rest = lower.substringAfterLast("deepseek-", missingDelimiterValue = "")
        if (rest.isEmpty()) return null
        val afterV4 = if (rest.startsWith("v4")) {
            val minorStripped = listOf(".1", "-1", "p1").firstNotNullOfOrNull { minor ->
                rest.removePrefix("v4").takeIf { it.startsWith(minor) }?.removePrefix(minor)
            } ?: rest.removePrefix("v4")
            minorStripped.removePrefix("-")
        } else {
            rest
        }
        val name = afterV4.split('-', ':', '[', '@').firstOrNull() ?: return null
        return when (name) {
            "flash" -> Family.FLASH.name
            "pro" -> Family.PRO.name
            else -> null
        }
    }

    fun hasPeakHours(model: String): Boolean = family(model) != null

    private fun peakRates(model: String): Triple<Double, Double, Double>? = when (family(model)) {
        Family.FLASH.name -> Triple(0.3, 1.2, 0.006)
        Family.PRO.name -> Triple(1.32, 3.96, 0.044)
        else -> null
    }

    private fun isPeakAt(schedule: PeakSchedule, epochSec: Long): Boolean {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = epochSec * 1000L }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val weekday = dow != Calendar.SATURDAY && dow != Calendar.SUNDAY
        val window = hour in 1..3 || hour in 6..9
        return when (schedule) {
            PeakSchedule.DEEPSEEK -> {
                val date = Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
                window && weekday && date !in HOLIDAYS
            }

            PeakSchedule.WEEKDAYS -> window && weekday
            PeakSchedule.DAILY -> window
            PeakSchedule.OLLAMA -> weekday && hour in 12..17
        }
    }

    fun tierAt(schedule: PeakSchedule, epochSec: Long): PeakTier? {
        if (epochSec < STARTED_AT_SEC) return null
        return if (isPeakAt(schedule, epochSec)) PeakTier.PEAK else PeakTier.OFF_PEAK
    }

    /** The time tier for a model on a provider schedule, or null when time-tiering doesn't apply. */
    fun tier(schedule: PeakSchedule?, model: String, epochSec: Long): PeakTier? {
        if (family(model) == null) return null
        return schedule?.let { tierAt(it, epochSec) }
    }

    /** Host/path match mirroring known provider lookup. */
    fun scheduleFor(baseUrl: String?): PeakSchedule? {
        val url = baseUrl?.trim().orEmpty()
        if (url.isEmpty()) return null
        val known = KNOWN_PROVIDERS.firstOrNull { matchesAddress(url, it.address) } ?: return null
        if (!known.defaultOn) return null
        return known.schedule
    }

    private fun matchesAddress(url: String, address: String): Boolean {
        val lower = url.lowercase(Locale.US)
        val rest = lower.substringAfter("://", lower)
        val cleaned = rest.takeWhile { it != '"' && it != '\'' && it != '?' && it != '#' && !it.isWhitespace() }
        val authority = cleaned.substringBefore('/')
        val path = if ('/' in cleaned) cleaned.substringAfter('/') else ""
        val host = authority.substringBefore(':')
        val (expectedHost, expectedPrefix) = if ('/' in address) {
            address.substringBefore('/') to address.substringAfter('/')
        } else {
            address to ""
        }
        val hostMatches = host == expectedHost || host.endsWith(".$expectedHost")
        if (!hostMatches) return false
        if (expectedPrefix.isEmpty()) return true
        return path == expectedPrefix || path.startsWith("$expectedPrefix/")
    }

    /** Converts a table price to [tier]. Official peak tables are halved off-peak; anything else is scaled ×2 at peak. */
    fun adjust(price: ModelPrice, model: String, tier: PeakTier): ModelPrice {
        val rates = peakRates(model) ?: return price
        val tableIsPeak = abs(price.inputPerMillion - rates.first) < 1e-9 &&
            abs(price.outputPerMillion - rates.second) < 1e-9 &&
            abs(price.cacheReadPerMillion - rates.third) < 1e-9
        val factor = when {
            tier == PeakTier.PEAK && !tableIsPeak -> 2.0
            tier == PeakTier.OFF_PEAK && tableIsPeak -> 0.5
            else -> return price
        }
        return price.copy(
            inputPerMillion = price.inputPerMillion * factor,
            outputPerMillion = price.outputPerMillion * factor,
            cacheReadPerMillion = price.cacheReadPerMillion * factor,
            cacheCreationPerMillion = price.cacheCreationPerMillion * factor,
        )
    }
}

data class EffectivePricing(
    val basePrice: ModelPrice,
    val price: ModelPrice,
    val tier: PeakTier?,
)

data class RequestCost(
    val inputCostUsd: Double,
    val outputCostUsd: Double,
    val cacheReadCostUsd: Double,
    val cacheWriteCostUsd: Double,
    val totalCostUsd: Double,
)

/** Multi-pass model price lookup with multi-pass fallbacks. */
object PricingCatalog {
    private val byId: Map<String, ModelPrice> by lazy {
        ModelPricingData.TSV.lineSequence()
            .mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size < 6) return@mapNotNull null
                val price = ModelPrice(
                    modelId = parts[0].trim().lowercase(Locale.US),
                    displayName = parts[1].trim(),
                    inputPerMillion = parts[2].trim().toDoubleOrNull() ?: 0.0,
                    outputPerMillion = parts[3].trim().toDoubleOrNull() ?: 0.0,
                    cacheReadPerMillion = parts[4].trim().toDoubleOrNull() ?: 0.0,
                    cacheCreationPerMillion = parts[5].trim().toDoubleOrNull() ?: 0.0,
                )
                price.modelId to price
            }
            .toMap()
    }

    val size: Int get() = byId.size

    /** Strips context-window suffixes such as `[1M]` / `[200K]` before display or lookup. */
    fun cleanModelId(raw: String): String =
        raw.replace(Regex("\\s*\\[[\\d.]+\\s*[KkMm]]"), "").trim()

    fun lookup(raw: String): ModelPrice? {
        val clean = cleanModelId(raw).lowercase(Locale.US)
        if (clean.isEmpty()) return null
        byId[clean]?.let { return it }
        val bare = if ('/' in clean) clean.substringAfterLast('/') else clean
        byId[bare]?.let { return it }
        val withoutSuffix = stripVariantSuffix(bare)
        byId[withoutSuffix]?.let { return it }
        val withoutDate = stripDateSuffix(withoutSuffix)
        byId[withoutDate]?.let { return it }
        val words = withoutDate.split('/', '-', '.', '_', ':')
            .filter { it.length >= 4 && it !in setOf("openai", "anthropic", "google", "meta", "deepseek") }
            .sortedByDescending { it.length }
        for (word in words) {
            val hit = byId.keys.filter { it.contains(word) }.minByOrNull { it.length }
            if (hit != null) return byId[hit]
        }
        return null
    }

    private fun stripVariantSuffix(id: String): String =
        id.replace(Regex("-(pro|lite|flash|plus|mini|nano|max|xhigh|high|medium|low|minimal)$"), "")

    private fun stripDateSuffix(id: String): String =
        id.replace(Regex("-(20\\d{6}|\\d{6}|\\d{4})$"), "")

    fun effective(model: String, baseUrl: String?, startedAtMs: Long): EffectivePricing? {
        val base = lookup(model) ?: return null
        val tier = PeakPricing.tier(PeakPricing.scheduleFor(baseUrl), model, startedAtMs / 1000L)
        val adjusted = if (tier != null) PeakPricing.adjust(base, model, tier) else base
        return EffectivePricing(basePrice = base, price = adjusted, tier = tier)
    }

    fun calculateCost(breakdown: TokenBreakdown, price: ModelPrice): RequestCost {
        val million = 1_000_000.0
        val inputCost = breakdown.freshInputTokens * price.inputPerMillion / million
        val outputCost = breakdown.outputTokens * price.outputPerMillion / million
        val cacheReadCost = breakdown.cacheReadTokens * price.cacheReadPerMillion / million
        val cacheWriteCost = breakdown.cacheWriteTokens * price.cacheCreationPerMillion / million
        return RequestCost(
            inputCostUsd = inputCost,
            outputCostUsd = outputCost,
            cacheReadCostUsd = cacheReadCost,
            cacheWriteCostUsd = cacheWriteCost,
            totalCostUsd = inputCost + outputCost + cacheReadCost + cacheWriteCost,
        )
    }
}

object UsageCostFormat {
    /** USD estimate with display precision: larger values 2dp, tiny values keep 4-6dp. */
    fun usd(value: Double): String {
        val v = value.coerceAtLeast(0.0)
        return when {
            v == 0.0 -> "$0"
            v >= 0.01 -> "$" + String.format(Locale.US, "%.2f", v)
            v >= 0.0001 -> "$" + String.format(Locale.US, "%.4f", v)
            else -> "$" + String.format(Locale.US, "%.6f", v)
        }
    }

    fun ratePerMillion(value: Double): String {
        val s = if (abs(value - value.roundToInt()) < 1e-9) value.roundToInt().toString() else {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
        return "\$$s"
    }

    fun tps(value: Double?): String =
        if (value == null || value <= 0.0) "—" else String.format(Locale.US, "%.1f tok/s", value)
}
