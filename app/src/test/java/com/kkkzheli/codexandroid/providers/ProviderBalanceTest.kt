// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderBalanceTest {
    private val provider = CustomModelProvider(
        id = "demo",
        name = "Demo",
        baseUrl = "https://api.example.com/v1",
        apiKey = "sk-demo-secret",
    )

    private fun obj(json: String): JsonObject = Json.parseToJsonElement(json) as JsonObject

    @Test
    fun `deepseek balance parses cny total and notes`() {
        val balance = ProviderBalanceFetcher.parseDeepSeek(
            provider,
            obj("""{"is_available":true,"balance_infos":[{"currency":"USD","total_balance":"3.00","granted_balance":"0.00","topped_up_balance":"3.00"},{"currency":"CNY","total_balance":"110.00","granted_balance":"10.00","topped_up_balance":"100.00"}]}"""),
        )
        assertEquals(ProviderBalanceKind.PREPAID, balance.kind)
        assertEquals("CNY", balance.currency)
        assertEquals(110.0, balance.balance!!, 0.001)
        assertNull(balance.error)
        assertNotNull(balance.note)
        assertTrue(balance.note!!.contains("10.00"))
    }

    @Test
    fun `moonshot balance reads available balance and validates status`() {
        val balance = ProviderBalanceFetcher.parseMoonshot(
            provider,
            obj("""{"code":0,"status":true,"data":{"available_balance":12.5,"voucher_balance":2.5,"cash_balance":10.0}}"""),
            "CNY",
        )
        assertEquals(ProviderBalanceKind.PREPAID, balance.kind)
        assertEquals(12.5, balance.balance!!, 0.001)
        assertEquals("CNY", balance.currency)

        val failed = ProviderBalanceFetcher.parseMoonshot(provider, obj("""{"code":401,"status":false,"message":"bad key"}"""), "CNY")
        assertNotNull(failed.error)
    }

    @Test
    fun `kimi code ratio payload maps 5h weekly and monthly windows`() {
        val balance = ProviderBalanceFetcher.parseKimiCode(
            provider,
            obj(
                """
                {"usages":{
                  "limit_5h":{"used_ratio":0.25,"reset_time":"2026-12-31T12:00:00Z"},
                  "limit_7d":{"used_ratio":0.5,"reset_time":"2027-01-03T00:00:00Z"},
                  "limit_month_total":{"used_ratio":0.1,"reset_time":"2027-01-15T00:00:00Z"}
                }}
                """.trimIndent(),
            ),
            "Allegretto",
        )
        assertEquals(ProviderBalanceKind.SUBSCRIPTION, balance.kind)
        assertEquals("Allegretto", balance.planName)
        assertEquals(3, balance.windows.size)
        val fiveHour = balance.windows.first { it.type == QuotaWindowType.FIVE_HOURS }
        assertEquals(25.0, fiveHour.usedPercent!!, 0.001)
        assertEquals(75.0, fiveHour.remainingPercent!!, 0.001)
        assertEquals(1798718400000L, fiveHour.resetAt)
        val monthly = balance.windows.first { it.type == QuotaWindowType.MONTHLY }
        assertEquals(90.0, monthly.remainingPercent!!, 0.001)
        assertEquals(1799971200000L, balance.expiresAt)
    }

    @Test
    fun `kimi code counted payload maps weekly usage and 5h limits`() {
        val balance = ProviderBalanceFetcher.parseKimiCode(
            provider,
            obj(
                """
                {"usage":{"limit":"100","used":"58","resetTime":"2027-01-03T00:00:00Z"},
                 "limits":[{"window":{"duration":300,"timeUnit":"TIME_UNIT_MINUTE"},
                            "detail":{"limit":"100","remaining":"42","resetTime":"2026-12-31T12:00:00Z"}}]}
                """.trimIndent(),
            ),
            null,
        )
        assertEquals(2, balance.windows.size)
        val weekly = balance.windows.first { it.type == QuotaWindowType.WEEKLY }
        assertEquals(58.0, weekly.usedPercent!!, 0.001)
        assertEquals(42.0, weekly.remainingPercent!!, 0.001)
        val fiveHour = balance.windows.first { it.type == QuotaWindowType.FIVE_HOURS }
        assertEquals(58.0, fiveHour.usedPercent!!, 0.001)
        assertEquals(42.0, fiveHour.remainingPercent!!, 0.001)
    }

    @Test
    fun `minimax payg balance and token plan percentages parse`() {
        val payg = ProviderBalanceFetcher.parseMiniMaxBalance(
            provider,
            obj("""{"base_resp":{"status_code":0,"status_msg":"success"},"available_amount":25.5}"""),
            "CNY",
        )
        assertEquals(ProviderBalanceKind.PREPAID, payg.kind)
        assertEquals(25.5, payg.balance!!, 0.001)
        assertEquals("CNY", payg.currency)

        val plan = ProviderBalanceFetcher.parseMiniMaxTokenPlan(
            provider,
            obj(
                """
                {"base_resp":{"status_code":0},"model_remains":[{
                  "model_name":"general",
                  "current_interval_used_percent":"8%","current_interval_status":1,"end_time":1770648402389,
                  "current_weekly_used_percent":"19%","current_weekly_status":1,"weekly_end_time":1771000000000
                }]}
                """.trimIndent(),
            ),
            "CNY",
        )
        assertEquals(ProviderBalanceKind.SUBSCRIPTION, plan.kind)
        assertEquals(2, plan.windows.size)
        val fiveHour = plan.windows.first { it.type == QuotaWindowType.FIVE_HOURS }
        assertEquals(8.0, fiveHour.usedPercent!!, 0.001)
        assertEquals(92.0, fiveHour.remainingPercent!!, 0.001)
        assertEquals(1770648402389L, fiveHour.resetAt)
        val weekly = plan.windows.first { it.type == QuotaWindowType.WEEKLY }
        assertEquals(19.0, weekly.usedPercent!!, 0.001)
        assertEquals(81.0, weekly.remainingPercent!!, 0.001)
    }

    @Test
    fun `zhipu quota maps windows and subscription expiry`() {
        val balance = ProviderBalanceFetcher.parseZhipuQuota(
            provider,
            obj(
                """
                {"code":200,"success":true,"data":{"level":"pro","limits":[
                  {"type":"TOKENS_LIMIT","unit":3,"number":5,"percentage":10,"nextResetTime":1770648402389},
                  {"type":"TOKENS_LIMIT","unit":6,"number":1,"percentage":35,"nextResetTime":1771000000000},
                  {"type":"TIME_LIMIT","unit":5,"percentage":5,"usage":100,"remaining":95}
                ]}}
                """.trimIndent(),
            ),
            obj("""{"code":200,"data":[{"productName":"GLM Coding Plan","valid":true,"status":"ACTIVE","renewTime":1893456000000}]}"""),
        )
        assertEquals(ProviderBalanceKind.SUBSCRIPTION, balance.kind)
        assertEquals("GLM Coding Plan", balance.planName)
        assertEquals(1893456000000L, balance.expiresAt)
        assertEquals(3, balance.windows.size)
        val fiveHour = balance.windows.first { it.type == QuotaWindowType.FIVE_HOURS }
        assertEquals(10.0, fiveHour.usedPercent!!, 0.001)
        assertEquals(90.0, fiveHour.remainingPercent!!, 0.001)
        val weekly = balance.windows.first { it.type == QuotaWindowType.WEEKLY }
        assertEquals(35.0, weekly.usedPercent!!, 0.001)
        val tools = balance.windows.first { it.type == QuotaWindowType.TOOLS }
        assertEquals(95.0, tools.remaining!!, 0.001)
    }

    @Test
    fun `openrouter credits and key fallback parse`() {
        val credits = ProviderBalanceFetcher.parseOpenRouterCredits(
            provider,
            obj("""{"data":{"total_credits":50.0,"total_usage":12.5}}"""),
        )
        assertEquals(ProviderBalanceKind.PREPAID, credits.kind)
        assertEquals(37.5, credits.balance!!, 0.001)
        assertEquals(12.5, credits.used!!, 0.001)
        assertEquals("USD", credits.currency)

        val key = ProviderBalanceFetcher.parseOpenRouterKey(
            provider,
            obj("""{"data":{"label":"k","limit":20.0,"limit_remaining":5.0,"usage":15.0,"limit_reset":"monthly"}}"""),
        )
        assertEquals(5.0, key.balance!!, 0.001)
        assertEquals(15.0, key.used!!, 0.001)
        assertEquals(20.0, key.total!!, 0.001)
        assertNotNull(key.note)
    }

    @Test
    fun `openai legacy grants admin costs anthropic and generic billing parse`() {
        val grants = ProviderBalanceFetcher.parseOpenAiGrants(
            provider,
            obj("""{"object":"credit_summary","total_granted":100.0,"total_used":25.5,"total_available":74.5}"""),
        )
        assertEquals(74.5, grants.balance!!, 0.001)
        assertEquals(25.5, grants.used!!, 0.001)

        val openAiCosts = ProviderBalanceFetcher.parseOpenAiCosts(
            provider,
            obj("""{"object":"page","data":[{"results":[{"amount":{"value":1.25,"currency":"usd"}}]},{"results":[{"amount":{"value":2.75,"currency":"usd"}}]}]}"""),
        )
        assertEquals(4.0, openAiCosts.used!!, 0.001)
        assertNull(openAiCosts.balance)

        val anthropic = ProviderBalanceFetcher.parseAnthropicCosts(
            provider,
            obj("""{"data":[{"results":[{"amount":"1250","currency":"USD"}]}]}"""),
        )
        assertEquals(12.5, anthropic.used!!, 0.001)
        assertNull(anthropic.balance)

        val generic = ProviderBalanceFetcher.parseGenericBilling(
            provider,
            obj("""{"object":"billing_subscription","hard_limit_usd":100.0}"""),
            obj("""{"object":"list","total_usage":1234.5}"""),
        )
        assertEquals(87.655, generic.balance!!, 0.001)
        assertEquals(12.345, generic.used!!, 0.001)
        assertEquals(100.0, generic.total!!, 0.001)
    }

    @Test
    fun `parse time accepts epoch ms seconds and iso strings`() {
        assertEquals(1770648402389L, ProviderBalanceFetcher.parseTime(kotlinx.serialization.json.JsonPrimitive(1770648402389L)))
        assertEquals(1770648402000L, ProviderBalanceFetcher.parseTime(kotlinx.serialization.json.JsonPrimitive(1770648402L)))
        assertEquals(1798718400000L, ProviderBalanceFetcher.parseTime(kotlinx.serialization.json.JsonPrimitive("2026-12-31T12:00:00Z")))
        assertNull(ProviderBalanceFetcher.parseTime(kotlinx.serialization.json.JsonPrimitive("")))
    }
}
