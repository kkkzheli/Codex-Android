// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import com.kkkzheli.codexandroid.app.L10n
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

enum class ProviderBalanceKind { PREPAID, SUBSCRIPTION, UNSUPPORTED }

enum class QuotaWindowType { FIVE_HOURS, WEEKLY, MONTHLY, DAILY, TOOLS, OTHER }

/** One rate/quota window of a subscription plan (e.g. 5-hour rolling window or weekly limit). */
data class ProviderQuotaWindow(
    val type: QuotaWindowType,
    val label: String? = null,
    val usedPercent: Double? = null,
    val remainingPercent: Double? = null,
    val used: Double? = null,
    val total: Double? = null,
    val remaining: Double? = null,
    val resetAt: Long? = null,
)

/**
 * Balance / quota snapshot for one custom model provider. [PREPAID] providers fill [balance],
 * [used] and [total] (money); [SUBSCRIPTION] providers fill [planName], [expiresAt] and
 * [windows]; [UNSUPPORTED] providers explain why nothing could be queried in [note]/[error].
 */
data class ProviderBalance(
    val providerId: String,
    val providerName: String = "",
    val kind: ProviderBalanceKind = ProviderBalanceKind.PREPAID,
    val currency: String = "",
    val balance: Double? = null,
    val used: Double? = null,
    val total: Double? = null,
    val planName: String? = null,
    val expiresAt: Long? = null,
    val windows: List<ProviderQuotaWindow> = emptyList(),
    val note: String? = null,
    val error: String? = null,
    val updatedAt: Long = 0L,
)

object ProviderBalanceFormat {
    fun currencySymbol(currency: String?): String = when (currency?.trim()?.uppercase()) {
        "CNY", "RMB" -> "¥"
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        "JPY" -> "¥"
        else -> currency?.trim()?.takeIf { it.isNotEmpty() }?.let { "$it " } ?: ""
    }

    fun money(currency: String?, value: Double): String =
        currencySymbol(currency) + String.format(Locale.US, "%.2f", value)

    fun percent(value: Double): String {
        val rounded = Math.round(value * 10.0) / 10.0
        return if (kotlin.math.abs(rounded - Math.round(rounded)) < 0.001) {
            "${Math.round(rounded)}%"
        } else {
            String.format(Locale.US, "%.1f%%", rounded)
        }
    }

    fun count(value: Double): String {
        val rounded = Math.round(value * 100.0) / 100.0
        return if (kotlin.math.abs(rounded - Math.round(rounded)) < 0.001) {
            String.format(Locale.US, "%,d", Math.round(rounded))
        } else {
            String.format(Locale.US, "%,.2f", rounded)
        }
    }
}

/**
 * Queries the provider's own balance/quota endpoint with the stored API key. Recognised vendors:
 * DeepSeek, Moonshot/Kimi, Kimi Code, MiniMax, Zhipu GLM Coding Plan, OpenRouter, OpenAI API
 * (legacy grants / Admin key), Anthropic (Admin key) and generic OpenAI-compatible relay billing.
 * API keys never leave the app except in the provider's own Authorization header.
 */
object ProviderBalanceFetcher {
    internal data class HttpResult(val status: Int, val body: String)

    fun fetch(provider: CustomModelProvider, proxyUrl: String? = null): ProviderBalance {
        val now = System.currentTimeMillis()
        val key = provider.apiKey.trim()
        return try {
            val host = runCatching { URI(provider.baseUrl.trim()).host }.getOrNull()?.lowercase().orEmpty()
            val base = provider.baseUrl.trim().trimEnd('/')
            if (key.isEmpty() && !isLoopback(host)) {
                return unsupported(
                    provider,
                    L10n.t("未填写 API Key，无法查询余额", "未填寫 API Key，無法查詢餘額", "No API key set; cannot query balance"),
                    now,
                )
            }
            val result = when {
                host.endsWith("deepseek.com") -> fetchDeepSeek(provider, key, base, proxyUrl)
                host.endsWith("moonshot.cn") || host.endsWith("moonshot.ai") -> fetchMoonshot(provider, key, base, host, proxyUrl)
                host == "api.kimi.com" || base.contains("kimi.com/coding") -> fetchKimiCode(provider, key, base, proxyUrl)
                host.contains("minimax") -> fetchMiniMax(provider, key, base, host, proxyUrl)
                host.contains("bigmodel.cn") || host.endsWith("z.ai") -> fetchZhipu(provider, key, base, proxyUrl)
                host.endsWith("openrouter.ai") -> fetchOpenRouter(provider, key, proxyUrl)
                host == "api.openai.com" || host.endsWith(".openai.com") -> fetchOpenAi(provider, key, proxyUrl)
                host.endsWith("anthropic.com") -> fetchAnthropic(provider, key, proxyUrl)
                host.contains("generativelanguage.googleapis.com") -> unsupported(
                    provider,
                    L10n.t("Gemini API Key 无法查询余额，请在 Google AI Studio 或 Cloud Billing 查看", "Gemini API Key 無法查詢餘額，請在 Google AI Studio 或 Cloud Billing 查看", "Gemini API keys cannot query balance; check Google AI Studio or Cloud Billing"),
                    now,
                )
                host.endsWith("x.ai") -> unsupported(
                    provider,
                    L10n.t("xAI 普通 API Key 无法查询余额，需 Management API Key 与 Team ID", "xAI 一般 API Key 無法查詢餘額，需 Management API Key 與 Team ID", "xAI inference keys cannot query balance; a Management API key and team ID are required"),
                    now,
                )
                host.contains("dashscope.aliyuncs.com") -> unsupported(
                    provider,
                    L10n.t("通义千问 / 百炼 API Key 无法查询余额与套餐，请在阿里云百炼控制台查看剩余额度与到期时间", "通義千問 / 百煉 API Key 無法查詢餘額與方案，請在阿里雲百煉控制台查看剩餘額度與到期時間", "Qwen / DashScope API keys cannot query balance or plan quota; check the Alibaba Cloud console"),
                    now,
                )
                host.endsWith("mistral.ai") -> unsupported(
                    provider,
                    L10n.t("Mistral 暂未提供 API 余额查询接口，请在控制台查看", "Mistral 暫未提供 API 餘額查詢介面，請在控制台查看", "Mistral does not expose a balance API; check the console"),
                    now,
                )
                else -> fetchGeneric(provider, key, base, proxyUrl)
            }
            result.copy(
                providerId = provider.id,
                providerName = provider.name.ifBlank { provider.id },
                updatedAt = now,
            )
        } catch (e: Exception) {
            ProviderBalance(
                providerId = provider.id,
                providerName = provider.name.ifBlank { provider.id },
                kind = ProviderBalanceKind.UNSUPPORTED,
                error = redact(e.message ?: e.javaClass.simpleName, key),
                updatedAt = now,
            )
        }
    }

    // ---- vendor fetchers -------------------------------------------------------------------

    private fun fetchDeepSeek(provider: CustomModelProvider, key: String, base: String, proxyUrl: String?): ProviderBalance {
        val origin = originOf(base)
        val res = httpGet("$origin/user/balance", bearer(key), proxyUrl)
        if (res.status !in 200..299) return error(provider, httpError(res.status, res.body, key))
        val root = parseJson(res.body) ?: return error(provider, L10n.t("返回的不是有效 JSON", "回傳的不是有效 JSON", "Response is not valid JSON"))
        return parseDeepSeek(provider, root)
    }

    private fun fetchMoonshot(provider: CustomModelProvider, key: String, base: String, host: String, proxyUrl: String?): ProviderBalance {
        val origin = originOf(base)
        val res = httpGet("$origin/v1/users/me/balance", bearer(key), proxyUrl)
        if (res.status !in 200..299) return error(provider, httpError(res.status, res.body, key))
        val root = parseJson(res.body) ?: return error(provider, L10n.t("返回的不是有效 JSON", "回傳的不是有效 JSON", "Response is not valid JSON"))
        val currency = if (host.endsWith("moonshot.ai")) "USD" else "CNY"
        return parseMoonshot(provider, root, currency)
    }

    private fun fetchKimiCode(provider: CustomModelProvider, key: String, base: String, proxyUrl: String?): ProviderBalance {
        val origin = originOf(base)
        val usages = httpGet("$origin/coding/v1/usages", bearer(key), proxyUrl)
        if (usages.status !in 200..299) return error(provider, httpError(usages.status, usages.body, key))
        val root = parseJson(usages.body) ?: return error(provider, L10n.t("返回的不是有效 JSON", "回傳的不是有效 JSON", "Response is not valid JSON"))
        val me = httpGet("$origin/coding/v1/me", bearer(key), proxyUrl)
        val meRoot = if (me.status in 200..299) parseJson(me.body) else null
        val planName = meRoot?.let { findPlanName(it) }
        return parseKimiCode(provider, root, planName)
    }

    private fun fetchMiniMax(provider: CustomModelProvider, key: String, base: String, host: String, proxyUrl: String?): ProviderBalance {
        val origin = originOf(base)
        val currency = if (host.contains(".io")) "USD" else "CNY"
        val preferBalance = key.startsWith("sk-api-")
        fun tryBalance(): ProviderBalance? {
            val res = httpGet("$origin/account/query_balance", bearer(key), proxyUrl)
            if (res.status !in 200..299) return null
            val root = parseJson(res.body) ?: return null
            return parseMiniMaxBalance(provider, root, currency)
        }
        fun tryTokenPlan(): ProviderBalance? {
            val attempts = listOf(
                "$origin/v1/token_plan/remains",
                "$origin/backend/account/token_plan/remains_percent",
            )
            for (url in attempts) {
                val res = httpGet(url, bearer(key), proxyUrl)
                if (res.status !in 200..299) continue
                val root = parseJson(res.body) ?: continue
                val parsed = parseMiniMaxTokenPlan(provider, root, currency)
                if (parsed.error == null || parsed.error.contains("1016")) return parsed
            }
            return null
        }
        val order: List<() -> ProviderBalance?> = if (preferBalance) {
            listOf({ tryBalance() }, { tryTokenPlan() })
        } else {
            listOf({ tryTokenPlan() }, { tryBalance() })
        }
        var lastError: String? = null
        for (step in order) {
            val result = step()
            if (result != null) {
                if (result.error == null) return result
                if (result.error.contains("1016")) return result
                lastError = result.error
            }
        }
        return error(
            provider,
            lastError ?: L10n.t("未找到 MiniMax 余额或 Token Plan 额度信息", "找不到 MiniMax 餘額或 Token Plan 額度資訊", "No MiniMax balance or Token Plan quota found"),
        )
    }

    private fun fetchZhipu(provider: CustomModelProvider, key: String, base: String, proxyUrl: String?): ProviderBalance {
        val origin = originOf(base)
        val quotaUrl = "$origin/api/monitor/usage/quota/limit"
        var res = httpGet(quotaUrl, bearer(key), proxyUrl)
        if (res.status == 401 || res.status == 403) {
            // The mainland BigModel endpoint accepts the bare key without "Bearer".
            val bare = httpGet(quotaUrl, mapOf("Accept" to "application/json", "Authorization" to key), proxyUrl)
            if (bare.status in 200..299) res = bare
        }
        if (res.status !in 200..299) return error(provider, httpError(res.status, res.body, key))
        val quotaRoot = parseJson(res.body) ?: return error(provider, L10n.t("返回的不是有效 JSON", "回傳的不是有效 JSON", "Response is not valid JSON"))
        val subRes = runCatching { httpGet("$origin/api/biz/subscription/list", bearer(key), proxyUrl) }.getOrNull()
        val subRoot = subRes?.takeIf { it.status in 200..299 }?.let { parseJson(it.body) }
        return parseZhipuQuota(provider, quotaRoot, subRoot)
    }

    private fun fetchOpenRouter(provider: CustomModelProvider, key: String, proxyUrl: String?): ProviderBalance {
        val credits = httpGet("https://openrouter.ai/api/v1/credits", bearer(key), proxyUrl)
        if (credits.status in 200..299) {
            parseJson(credits.body)?.let { root ->
                val parsed = parseOpenRouterCredits(provider, root)
                if (parsed.error == null) return parsed
            }
        }
        val keyRes = httpGet("https://openrouter.ai/api/v1/key", bearer(key), proxyUrl)
        if (keyRes.status !in 200..299) return error(provider, httpError(keyRes.status, keyRes.body, key))
        val root = parseJson(keyRes.body) ?: return error(provider, L10n.t("返回的不是有效 JSON", "回傳的不是有效 JSON", "Response is not valid JSON"))
        return parseOpenRouterKey(provider, root)
    }

    private fun fetchOpenAi(provider: CustomModelProvider, key: String, proxyUrl: String?): ProviderBalance {
        val grants = httpGet("https://api.openai.com/v1/dashboard/billing/credit_grants", bearer(key), proxyUrl)
        if (grants.status in 200..299) {
            parseJson(grants.body)?.let { root ->
                val parsed = parseOpenAiGrants(provider, root)
                if (parsed.error == null) return parsed
            }
        }
        if (key.startsWith("sk-admin")) {
            val start = (System.currentTimeMillis() / 1000L) - 30L * 24 * 3600
            val costs = httpGet("https://api.openai.com/v1/organization/costs?start_time=$start&bucket_width=1d&limit=31", bearer(key), proxyUrl)
            if (costs.status !in 200..299) return error(provider, httpError(costs.status, costs.body, key))
            val root = parseJson(costs.body) ?: return error(provider, L10n.t("返回的不是有效 JSON", "回傳的不是有效 JSON", "Response is not valid JSON"))
            return parseOpenAiCosts(provider, root)
        }
        if (grants.status == 401 || grants.status == 403) {
            return error(provider, httpError(grants.status, grants.body, key))
        }
        return unsupported(
            provider,
            L10n.t(
                "OpenAI API Key 无法直接查询余额；可在平台查看账单，或使用 Admin Key（sk-admin-…）查询消耗",
                "OpenAI API Key 無法直接查詢餘額；可在平台查看帳單，或使用 Admin Key（sk-admin-…）查詢消耗",
                "OpenAI API keys cannot query balance directly; check billing online or use an Admin key (sk-admin-…) for spend",
            ),
        )
    }

    private fun fetchAnthropic(provider: CustomModelProvider, key: String, proxyUrl: String?): ProviderBalance {
        if (!key.startsWith("sk-ant-admin")) {
            return unsupported(
                provider,
                L10n.t(
                    "Anthropic 普通 API Key 无法查询余额；Admin Key（sk-ant-admin…）可查询近 30 天消耗",
                    "Anthropic 一般 API Key 無法查詢餘額；Admin Key（sk-ant-admin…）可查詢近 30 天消耗",
                    "Anthropic API keys cannot query balance; an Admin key (sk-ant-admin…) can report 30-day spend",
                ),
            )
        }
        val now = System.currentTimeMillis()
        val start = isoTime(now - 30L * 24 * 3600 * 1000)
        val end = isoTime(now)
        val url = "https://api.anthropic.com/v1/organizations/cost_report?starting_at=$start&ending_at=$end&bucket_width=1d&limit=31"
        val res = httpGet(url, mapOf("x-api-key" to key, "anthropic-version" to ProviderModelFetcher.ANTHROPIC_VERSION, "Accept" to "application/json"), proxyUrl)
        if (res.status !in 200..299) return error(provider, httpError(res.status, res.body, key))
        val root = parseJson(res.body) ?: return error(provider, L10n.t("返回的不是有效 JSON", "回傳的不是有效 JSON", "Response is not valid JSON"))
        return parseAnthropicCosts(provider, root)
    }

    private fun fetchGeneric(provider: CustomModelProvider, key: String, base: String, proxyUrl: String?): ProviderBalance {
        val origin = originOf(base)
        val sub = runCatching { httpGet("$origin/v1/dashboard/billing/subscription", bearer(key), proxyUrl) }.getOrNull()
        if (sub?.status in 200..299) {
            val subRoot = parseJson(sub!!.body)
            if (subRoot != null) {
                val end = LocalDateParts.today()
                val start = LocalDateParts.daysAgo(30)
                val usage = runCatching {
                    httpGet("$origin/v1/dashboard/billing/usage?start_date=$start&end_date=$end", bearer(key), proxyUrl)
                }.getOrNull()
                val usageRoot = usage?.takeIf { it.status in 200..299 }?.let { parseJson(it.body) }
                val parsed = parseGenericBilling(provider, subRoot, usageRoot)
                if (parsed.error == null) return parsed
            }
        }
        val relay = runCatching { httpGet("$origin/user/balance", bearer(key), proxyUrl) }.getOrNull()
        if (relay?.status in 200..299) {
            parseJson(relay!!.body)?.let { root ->
                val parsed = parseDeepSeek(provider, root)
                if (parsed.error == null) return parsed
            }
        }
        return unsupported(
            provider,
            L10n.t(
                "未找到该供应商的余额查询接口（已尝试常见 OpenAI 兼容账单接口）",
                "找不到該供應商的餘額查詢介面（已嘗試常見 OpenAI 相容帳單介面）",
                "No balance endpoint found for this provider (tried common OpenAI-compatible billing endpoints)",
            ),
        )
    }

    // ---- pure parsers (unit tested) --------------------------------------------------------

    internal fun parseDeepSeek(provider: CustomModelProvider, root: JsonObject): ProviderBalance {
        val infos = (root["balance_infos"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        val info = infos.firstOrNull { it.str("currency").equals("CNY", ignoreCase = true) } ?: infos.firstOrNull()
            ?: return error(provider, L10n.t("响应中没有余额信息", "回應中沒有餘額資訊", "No balance info in response"))
        val currency = info.str("currency")?.uppercase()?.ifBlank { null } ?: "CNY"
        val total = info.num("total_balance")
        if (total == null) return error(provider, L10n.t("响应中没有 total_balance", "回應中沒有 total_balance", "No total_balance in response"))
        val notes = mutableListOf<String>()
        info.num("granted_balance")?.takeIf { it != 0.0 }?.let {
            notes += L10n.t("赠送 ${ProviderBalanceFormat.money(currency, it)}", "贈送 ${ProviderBalanceFormat.money(currency, it)}", "granted ${ProviderBalanceFormat.money(currency, it)}")
        }
        info.num("topped_up_balance")?.takeIf { it != 0.0 }?.let {
            notes += L10n.t("充值 ${ProviderBalanceFormat.money(currency, it)}", "儲值 ${ProviderBalanceFormat.money(currency, it)}", "topped up ${ProviderBalanceFormat.money(currency, it)}")
        }
        if (root.bool("is_available") == false) {
            notes += L10n.t("余额不可用", "餘額不可用", "balance unavailable")
        }
        notes += L10n.t("官方余额接口不提供累计已消耗", "官方餘額介面不提供累計已消耗", "official balance API does not report cumulative spend")
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.PREPAID,
            currency = currency,
            balance = total,
            note = notes.joinToString(" · ").ifEmpty { null },
        )
    }

    internal fun parseMoonshot(provider: CustomModelProvider, root: JsonObject, currency: String): ProviderBalance {
        val code = root.str("code")
        if (code != null && code != "0") {
            return error(provider, root.str("message") ?: root.str("msg") ?: root.str("error") ?: "code $code")
        }
        if (root.bool("status") == false) return error(provider, root.str("message") ?: root.str("msg") ?: L10n.t("账户余额查询失败", "帳戶餘額查詢失敗", "Balance query failed"))
        val data = root["data"] as? JsonObject ?: root
        val available = data.num("available_balance") ?: return error(provider, L10n.t("响应中没有 available_balance", "回應中沒有 available_balance", "No available_balance in response"))
        val notes = mutableListOf<String>()
        data.num("voucher_balance")?.takeIf { it != 0.0 }?.let {
            notes += L10n.t("代金券 ${ProviderBalanceFormat.money(currency, it)}", "代金券 ${ProviderBalanceFormat.money(currency, it)}", "vouchers ${ProviderBalanceFormat.money(currency, it)}")
        }
        data.num("cash_balance")?.takeIf { it != 0.0 }?.let {
            notes += L10n.t("现金 ${ProviderBalanceFormat.money(currency, it)}", "現金 ${ProviderBalanceFormat.money(currency, it)}", "cash ${ProviderBalanceFormat.money(currency, it)}")
        }
        notes += L10n.t("官方余额接口不提供累计已消耗", "官方餘額介面不提供累計已消耗", "official balance API does not report cumulative spend")
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.PREPAID,
            currency = currency,
            balance = available,
            note = notes.joinToString(" · ").ifEmpty { null },
        )
    }

    internal fun parseKimiCode(provider: CustomModelProvider, root: JsonObject, planName: String?): ProviderBalance {
        val windows = mutableListOf<ProviderQuotaWindow>()
        var expiresAt: Long? = null
        val usages = root["usages"] as? JsonObject
        if (usages != null) {
            fun addRatio(key: String, type: QuotaWindowType) {
                val obj = usages[key] as? JsonObject ?: return
                val ratio = obj.num("used_ratio") ?: return
                val used = (ratio * 100.0).coerceIn(0.0, 100.0)
                windows += ProviderQuotaWindow(
                    type = type,
                    usedPercent = used,
                    remainingPercent = (100.0 - used).coerceIn(0.0, 100.0),
                    resetAt = parseTime(obj["reset_time"] ?: obj["resetTime"]),
                )
            }
            addRatio("limit_5h", QuotaWindowType.FIVE_HOURS)
            addRatio("limit_7d", QuotaWindowType.WEEKLY)
            addRatio("limit_month_total", QuotaWindowType.MONTHLY)
            expiresAt = (usages["limit_month_total"] as? JsonObject)?.let { parseTime(it["reset_time"] ?: it["resetTime"]) }
        }
        if (windows.isEmpty()) {
            val usage = root["usage"] as? JsonObject
            if (usage != null) {
                val limit = usage.num("limit")
                val remaining = usage.num("remaining")
                val used = usage.num("used") ?: if (limit != null && remaining != null) limit - remaining else null
                val usedPercent = if (limit != null && limit > 0 && used != null) (used / limit * 100.0).coerceIn(0.0, 100.0) else null
                val remainingPercent = if (limit != null && limit > 0 && remaining != null) (remaining / limit * 100.0).coerceIn(0.0, 100.0) else usedPercent?.let { (100.0 - it).coerceIn(0.0, 100.0) }
                val reset = parseTime(usage["resetTime"] ?: usage["reset_time"])
                windows += ProviderQuotaWindow(
                    type = QuotaWindowType.WEEKLY,
                    usedPercent = usedPercent,
                    remainingPercent = remainingPercent,
                    used = used,
                    total = limit,
                    remaining = remaining,
                    resetAt = reset,
                )
                expiresAt = expiresAt ?: reset
            }
        }
        val limits = root["limits"] as? JsonArray
        limits?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val window = obj["window"] as? JsonObject
            val detail = obj["detail"] as? JsonObject ?: return@forEach
            val duration = window?.num("duration")
            val unit = (window?.str("timeUnit") ?: window?.str("time_unit")).orEmpty()
            val isFiveHour = duration != null && kotlin.math.abs(duration - 300.0) < 0.01 && unit.contains("MINUTE", ignoreCase = true)
            val limit = detail.num("limit")
            val remaining = detail.num("remaining")
            val used = detail.num("used") ?: if (limit != null && remaining != null) limit - remaining else null
            val usedPercent = if (limit != null && limit > 0 && used != null) (used / limit * 100.0).coerceIn(0.0, 100.0) else null
            val remainingPercent = if (limit != null && limit > 0 && remaining != null) (remaining / limit * 100.0).coerceIn(0.0, 100.0) else usedPercent?.let { (100.0 - it).coerceIn(0.0, 100.0) }
            windows += ProviderQuotaWindow(
                type = if (isFiveHour) QuotaWindowType.FIVE_HOURS else QuotaWindowType.OTHER,
                label = if (isFiveHour) null else "窗口 ${duration ?: "—"}",
                usedPercent = usedPercent,
                remainingPercent = remainingPercent,
                used = used,
                total = limit,
                remaining = remaining,
                resetAt = parseTime(detail["resetTime"] ?: detail["reset_time"]),
            )
        }
        if (windows.isEmpty()) return error(provider, L10n.t("未返回套餐用量窗口", "未回傳方案用量視窗", "No usage windows returned"))
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.SUBSCRIPTION,
            planName = planName,
            expiresAt = expiresAt,
            windows = windows,
        )
    }

    internal fun parseMiniMaxBalance(provider: CustomModelProvider, root: JsonObject, currency: String): ProviderBalance {
        val baseResp = root["base_resp"] as? JsonObject
        val code = baseResp?.num("status_code")?.toInt() ?: 0
        if (code != 0) return error(provider, baseResp?.str("status_msg") ?: "status $code")
        val amount = root.num("available_amount") ?: return error(provider, L10n.t("响应中没有 available_amount", "回應中沒有 available_amount", "No available_amount in response"))
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.PREPAID,
            currency = currency,
            balance = amount,
            note = L10n.t("官方余额接口不提供累计已消耗", "官方餘額介面不提供累計已消耗", "official balance API does not report cumulative spend"),
        )
    }

    internal fun parseMiniMaxTokenPlan(provider: CustomModelProvider, root: JsonObject, currency: String): ProviderBalance {
        val baseResp = root["base_resp"] as? JsonObject
        val code = baseResp?.num("status_code")?.toInt() ?: 0
        if (code != 0) return error(provider, baseResp?.str("status_msg") ?: "status $code")
        val entries = (root["model_remains"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        if (entries.isEmpty()) return error(provider, L10n.t("未返回 model_remains", "未回傳 model_remains", "No model_remains in response"))
        val entry = entries.firstOrNull { it.str("model_name").equals("general", ignoreCase = true) } ?: entries.first()
        val windows = mutableListOf<ProviderQuotaWindow>()
        val intervalStatus = entry.num("current_interval_status")?.toInt()
        val intervalUsed = percent(entry, "current_interval_used_percent") ?: percent(entry, "current_interval_usage_percent")
        val intervalRemaining = percent(entry, "current_interval_remaining_percent")
        if (intervalStatus != 3 && (intervalUsed != null || intervalRemaining != null)) {
            val used = intervalUsed ?: intervalRemaining?.let { (100.0 - it).coerceIn(0.0, 100.0) }
            val remaining = intervalRemaining ?: intervalUsed?.let { (100.0 - it).coerceIn(0.0, 100.0) }
            windows += ProviderQuotaWindow(
                type = QuotaWindowType.FIVE_HOURS,
                usedPercent = used,
                remainingPercent = remaining,
                resetAt = parseTime(entry["end_time"] ?: entry["end_time_ms"]),
            )
        }
        val weeklyStatus = entry.num("current_weekly_status")?.toInt()
        val weeklyUsed = percent(entry, "current_weekly_used_percent") ?: percent(entry, "current_weekly_usage_percent")
        val weeklyRemaining = percent(entry, "current_weekly_remaining_percent")
        if (weeklyStatus != 3 && (weeklyUsed != null || weeklyRemaining != null)) {
            val used = weeklyUsed ?: weeklyRemaining?.let { (100.0 - it).coerceIn(0.0, 100.0) }
            val remaining = weeklyRemaining ?: weeklyUsed?.let { (100.0 - it).coerceIn(0.0, 100.0) }
            windows += ProviderQuotaWindow(
                type = QuotaWindowType.WEEKLY,
                usedPercent = used,
                remainingPercent = remaining,
                resetAt = parseTime(entry["weekly_end_time"] ?: entry["weekly_end_time_ms"]),
            )
        }
        if (windows.isEmpty()) return error(provider, L10n.t("未返回有效的额度窗口", "未回傳有效的額度視窗", "No valid quota windows returned"))
        val expiresAt = parseTime(root["plan_end_time"] ?: root["subscription_end_time"] ?: root["expire_time"])
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.SUBSCRIPTION,
            currency = currency,
            planName = root.str("plan_name") ?: root.str("plan_type") ?: root.str("plan"),
            expiresAt = expiresAt,
            windows = windows,
        )
    }

    internal fun parseZhipuQuota(provider: CustomModelProvider, quotaRoot: JsonObject, subscriptionRoot: JsonObject?): ProviderBalance {
        val code = quotaRoot.num("code")?.toInt()
        val success = quotaRoot.bool("success")
        if (success == false || (code != null && code != 200)) {
            val message = quotaRoot.str("msg") ?: quotaRoot.str("message") ?: "code $code"
            return error(provider, message)
        }
        val data = quotaRoot["data"] as? JsonObject
            ?: return error(provider, quotaRoot.str("msg") ?: L10n.t("响应中没有 data", "回應中沒有 data", "No data in response"))
        val windows = mutableListOf<ProviderQuotaWindow>()
        (data["limits"] as? JsonArray)?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val type = obj.str("type")?.uppercase().orEmpty()
            val unit = obj.num("unit")?.toInt()
            val usedPercent = obj.num("percentage")?.coerceIn(0.0, 100.0) ?: run {
                val current = obj.num("currentValue")
                val total = obj.num("usage")
                if (current != null && total != null && total > 0) (current / total * 100.0).coerceIn(0.0, 100.0) else null
            }
            val windowType = when {
                type == "TIME_LIMIT" || unit == 5 -> QuotaWindowType.TOOLS
                unit == 3 -> QuotaWindowType.FIVE_HOURS
                unit == 6 -> QuotaWindowType.WEEKLY
                unit == 1 -> QuotaWindowType.DAILY
                else -> QuotaWindowType.OTHER
            }
            windows += ProviderQuotaWindow(
                type = windowType,
                label = if (windowType == QuotaWindowType.OTHER) type.ifBlank { "quota" } else null,
                usedPercent = usedPercent,
                remainingPercent = usedPercent?.let { (100.0 - it).coerceIn(0.0, 100.0) },
                used = obj.num("currentValue"),
                total = obj.num("usage"),
                remaining = obj.num("remaining"),
                resetAt = parseTime(obj["nextResetTime"]),
            )
        }
        var planName = data.str("level")?.takeIf { it.isNotBlank() }?.let { level ->
            when (level.lowercase()) {
                "lite" -> "Lite"
                "pro" -> "Pro"
                "max" -> "Max"
                else -> level
            }
        }
        var expiresAt: Long? = null
        if (subscriptionRoot != null) {
            val subData = subscriptionRoot["data"] ?: subscriptionRoot["result"]
            val items = when (subData) {
                is JsonArray -> subData.mapNotNull { it as? JsonObject }
                is JsonObject -> {
                    val list = (subData["list"] ?: subData["items"] ?: subData["records"] ?: subData["subscriptions"]) as? JsonArray
                    list?.mapNotNull { it as? JsonObject } ?: listOf(subData)
                }
                else -> emptyList()
            }
            val active = items.firstOrNull { item ->
                val valid = item.bool("valid")
                val status = item.str("status")?.uppercase()
                when {
                    valid == false -> false
                    valid == true -> status.isNullOrBlank() || status in ACTIVE_STATUSES
                    else -> status in ACTIVE_STATUSES
                }
            } ?: items.firstOrNull { !it.str("productName").isNullOrBlank() || !it.str("name").isNullOrBlank() }
            if (active != null) {
                active.str("productName")?.takeIf { it.isNotBlank() }?.let { planName = it }
                expiresAt = parseTime(active["renewTime"] ?: active["expireTime"] ?: active["endTime"])
            }
        }
        if (windows.isEmpty() && planName == null && expiresAt == null) {
            return error(provider, L10n.t("当前账号未开通 Coding Plan 或套餐额度", "目前帳號未開通 Coding Plan 或方案額度", "No active Coding Plan or quota on this account"))
        }
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.SUBSCRIPTION,
            planName = planName,
            expiresAt = expiresAt,
            windows = windows,
        )
    }

    internal fun parseOpenRouterCredits(provider: CustomModelProvider, root: JsonObject): ProviderBalance {
        val data = root["data"] as? JsonObject ?: root
        val total = data.num("total_credits") ?: return error(provider, L10n.t("响应中没有 total_credits", "回應中沒有 total_credits", "No total_credits in response"))
        val used = data.num("total_usage") ?: 0.0
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.PREPAID,
            currency = "USD",
            balance = total - used,
            used = used,
            total = total,
        )
    }

    internal fun parseOpenRouterKey(provider: CustomModelProvider, root: JsonObject): ProviderBalance {
        val data = root["data"] as? JsonObject ?: root
        val limit = data.num("limit")
        val remaining = data.num("limit_remaining")
        val used = data.num("usage")
        if (limit == null && remaining == null && used == null) {
            return error(provider, L10n.t("响应中没有限额或用量信息", "回應中沒有限額或用量資訊", "No limit or usage in response"))
        }
        val balance = remaining ?: if (limit != null && used != null) limit - used else null
        val note = if (limit != null) {
            L10n.t(
                "API Key 限额（非账户总余额；账户余额需 Management Key）",
                "API Key 限額（非帳戶總餘額；帳戶餘額需 Management Key）",
                "API key limit (not account balance; account balance needs a Management key)",
            )
        } else {
            L10n.t(
                "该 Key 未设限额，显示 Key 累计已消耗；账户余额需 Management Key",
                "該 Key 未設限額，顯示 Key 累計已消耗；帳戶餘額需 Management Key",
                "This key has no cap; showing key spend only (account balance needs a Management key)",
            )
        }
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.PREPAID,
            currency = "USD",
            balance = balance,
            used = used,
            total = limit,
            note = note,
        )
    }

    internal fun parseOpenAiGrants(provider: CustomModelProvider, root: JsonObject): ProviderBalance {
        val total = root.num("total_granted")
        val used = root.num("total_used")
        val available = root.num("total_available")
        if (total == null && used == null && available == null) {
            return error(provider, L10n.t("响应中没有额度字段", "回應中沒有額度欄位", "No credit fields in response"))
        }
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.PREPAID,
            currency = "USD",
            balance = available ?: if (total != null && used != null) total - used else null,
            used = used,
            total = total,
            note = L10n.t("OpenAI 额度接口", "OpenAI 額度介面", "OpenAI credit grants"),
        )
    }

    internal fun parseOpenAiCosts(provider: CustomModelProvider, root: JsonObject): ProviderBalance {
        val sums = sumCostBuckets(root, amountInCents = false)
        if (sums.isEmpty()) return error(provider, L10n.t("响应中没有消耗数据", "回應中沒有消耗資料", "No cost data in response"))
        val (currency, amount) = pickCurrency(sums)
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.PREPAID,
            currency = currency,
            used = amount,
            note = L10n.t("最近 30 天消耗（Admin API）", "最近 30 天消耗（Admin API）", "Spend in the last 30 days (Admin API)"),
        )
    }

    internal fun parseAnthropicCosts(provider: CustomModelProvider, root: JsonObject): ProviderBalance {
        val sums = sumCostBuckets(root, amountInCents = true)
        if (sums.isEmpty()) return error(provider, L10n.t("响应中没有消耗数据", "回應中沒有消耗資料", "No cost data in response"))
        val (currency, amount) = pickCurrency(sums)
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.PREPAID,
            currency = currency,
            used = amount,
            note = L10n.t("最近 30 天消耗（Admin API）", "最近 30 天消耗（Admin API）", "Spend in the last 30 days (Admin API)"),
        )
    }

    internal fun parseGenericBilling(provider: CustomModelProvider, subscriptionRoot: JsonObject, usageRoot: JsonObject?): ProviderBalance {
        val total = subscriptionRoot.num("hard_limit_usd")
            ?: subscriptionRoot.num("soft_limit_usd")
            ?: return error(provider, L10n.t("响应中没有 hard_limit_usd", "回應中沒有 hard_limit_usd", "No hard_limit_usd in response"))
        val usedCents = usageRoot?.num("total_usage")
        val used = usedCents?.let { it / 100.0 }
        return ProviderBalance(
            providerId = provider.id,
            providerName = provider.name,
            kind = ProviderBalanceKind.PREPAID,
            currency = "USD",
            balance = if (used != null) total - used else null,
            used = used,
            total = total,
            note = if (used == null) {
                L10n.t("仅获取到总额度，未获取到已消耗；30 天用量接口不可用", "僅取得總額度，未取得已消耗；30 天用量介面不可用", "Only total quota available; 30-day usage endpoint failed")
            } else {
                L10n.t("OpenAI 兼容账单接口（最近 30 天）", "OpenAI 相容帳單介面（最近 30 天）", "OpenAI-compatible billing (last 30 days)")
            },
        )
    }

    // ---- helpers ---------------------------------------------------------------------------

    private val ACTIVE_STATUSES = setOf("ACTIVE", "NORMAL", "OK")

    private fun sumCostBuckets(root: JsonObject, amountInCents: Boolean): Map<String, Double> {
        val sums = LinkedHashMap<String, Double>()
        val data = root["data"] as? JsonArray ?: return sums
        for (bucketEl in data) {
            val bucket = bucketEl as? JsonObject ?: continue
            val results = bucket["results"] as? JsonArray ?: continue
            for (resultEl in results) {
                val result = resultEl as? JsonObject ?: continue
                val amountObj = result["amount"] as? JsonObject
                val value = amountObj?.num("value") ?: result.num("amount") ?: continue
                val currency = (amountObj?.str("currency") ?: result.str("currency") ?: "usd").uppercase()
                sums[currency] = (sums[currency] ?: 0.0) + (if (amountInCents) value / 100.0 else value)
            }
        }
        return sums
    }

    private fun pickCurrency(sums: Map<String, Double>): Pair<String, Double> =
        sums["USD"]?.let { "USD" to it } ?: sums.entries.first().let { it.key to it.value }

    private fun findPlanName(root: JsonObject): String? {
        root.str("user_level_name")?.takeIf { it.isNotBlank() }?.let { return it }
        val user = root["user"] as? JsonObject
        val membership = user?.get("membership") as? JsonObject
        membership?.str("level")?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    private fun isLoopback(host: String): Boolean =
        host == "127.0.0.1" || host == "localhost" || host == "::1" || host == "[::1]"

    private fun originOf(baseUrl: String): String = runCatching {
        val uri = URI(baseUrl.trim())
        val scheme = uri.scheme ?: "https"
        val host = uri.host ?: return@runCatching baseUrl.trim().trimEnd('/')
        val defaultPort = if (scheme.equals("http", ignoreCase = true)) 80 else 443
        val port = if (uri.port > 0 && uri.port != defaultPort) ":${uri.port}" else ""
        "$scheme://$host$port"
    }.getOrDefault(baseUrl.trim().trimEnd('/'))

    private fun bearer(key: String): Map<String, String> = buildMap {
        put("Accept", "application/json")
        put("User-Agent", "kkkzheli-codex-android-balance")
        if (key.isNotBlank()) put("Authorization", "Bearer $key")
    }

    private fun httpGet(url: String, headers: Map<String, String>, proxyUrl: String?): HttpResult {
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase().orEmpty()
        val proxy = if (isLoopback(host)) Proxy.NO_PROXY else parseProxy(proxyUrl)
        val connection = (URL(url).openConnection(proxy) as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        return try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            HttpResult(status, body)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun parseProxy(raw: String?): Proxy {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return Proxy.NO_PROXY
        return runCatching {
            val uri = URI(value)
            val host = uri.host ?: return Proxy.NO_PROXY
            val port = if (uri.port > 0) uri.port else 80
            Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
        }.getOrDefault(Proxy.NO_PROXY)
    }

    private fun parseJson(body: String): JsonObject? = runCatching {
        Json.parseToJsonElement(body) as? JsonObject
    }.getOrNull()

    private fun httpError(status: Int, body: String, apiKey: String): String {
        val root = parseJson(body)
        val error = root?.get("error")
        val detail = when (error) {
            is JsonObject -> error.str("message") ?: error.str("msg") ?: error.str("type")
            is JsonPrimitive -> error.contentOrNull
            else -> root?.str("message") ?: root?.str("msg") ?: root?.str("detail")
                ?: (root?.get("base_resp") as? JsonObject)?.str("status_msg")
        }?.trim()?.takeIf { it.isNotEmpty() }
            ?: body.trim().replace(Regex("\\s+"), " ").take(200).takeIf { it.isNotEmpty() }
        val text = if (detail != null) "HTTP $status: $detail" else "HTTP $status"
        return redact(text.take(300), apiKey)
    }

    private fun redact(text: String, apiKey: String): String {
        if (apiKey.isBlank() || apiKey.length < 4) return text
        return text.replace(apiKey, "***")
    }

    private fun error(provider: CustomModelProvider, message: String): ProviderBalance = ProviderBalance(
        providerId = provider.id,
        providerName = provider.name,
        kind = ProviderBalanceKind.UNSUPPORTED,
        error = message.take(300),
    )

    private fun unsupported(provider: CustomModelProvider, note: String, updatedAt: Long = 0L): ProviderBalance = ProviderBalance(
        providerId = provider.id,
        providerName = provider.name.ifBlank { provider.id },
        kind = ProviderBalanceKind.UNSUPPORTED,
        note = note.take(300),
        updatedAt = updatedAt,
    )

    private fun percent(obj: JsonObject, key: String): Double? {
        val raw = obj.str(key) ?: return null
        return raw.trim().removeSuffix("%").removeSuffix("％").trim().toDoubleOrNull()?.coerceIn(0.0, 100.0)
    }

    internal fun parseTime(value: kotlinx.serialization.json.JsonElement?): Long? {
        val primitive = value as? JsonPrimitive ?: return null
        val text = primitive.contentOrNull?.trim() ?: return null
        if (text.isEmpty()) return null
        text.toDoubleOrNull()?.let { number ->
            if (number <= 0) return null
            val millis = if (number < 100_000_000_000.0) (number * 1000.0).toLong() else number.toLong()
            return millis
        }
        val iso = runCatching { java.time.Instant.parse(text).toEpochMilli() }.getOrNull()
        if (iso != null) return iso
        val offset = runCatching { java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
        if (offset != null) return offset
        val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd")
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(text)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun isoTime(epochMs: Long): String =
        java.time.Instant.ofEpochMilli(epochMs).toString()

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private fun JsonObject.num(key: String): Double? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive.isString) {
            return primitive.contentOrNull?.trim()?.replace(",", "")?.removeSuffix("%")?.toDoubleOrNull()
        }
        return primitive.contentOrNull?.trim()?.toDoubleOrNull()
    }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}

private object LocalDateParts {
    private fun format(daysAgo: Long): String {
        val date = Date(System.currentTimeMillis() - daysAgo * 24 * 3600 * 1000)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
    }

    fun today(): String = format(0)
    fun daysAgo(days: Long): String = format(days)
}
