// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelSyncRulesTest {

    @Test
    fun `auto refresh interval matches engine remote catalog ttl`() {
        // codex-rs models-manager keeps a remote catalog TTL of ~5 minutes; a slower app-side
        // cadence would serve stale plan-scoped lists between cloud updates.
        assertEquals(300_000L, ModelSyncRules.AUTO_REFRESH_INTERVAL_MS)
    }

    @Test
    fun `notification throttle is below the engine ttl`() {
        assertTrue(ModelSyncRules.NOTIFICATION_REFRESH_THROTTLE_MS < ModelSyncRules.AUTO_REFRESH_INTERVAL_MS)
    }

    @Test
    fun `plan and model availability errors suggest a refresh`() {
        assertTrue(
            ModelSyncRules.errorSuggestsModelListRefresh(
                "Model gpt-6.3-astra is not available for your account",
            ),
        )
        assertTrue(
            ModelSyncRules.errorSuggestsModelListRefresh(
                "You need to upgrade your plan to access this model",
            ),
        )
        assertTrue(
            ModelSyncRules.errorSuggestsModelListRefresh(
                "当前套餐不支持该模型，请升级后再试",
            ),
        )
        assertTrue(
            ModelSyncRules.errorSuggestsModelListRefresh(
                "model 'gpt-6.2-sol' is not included in the ChatGPT Plus plan",
            ),
        )
    }

    @Test
    fun `unrelated errors do not suggest a refresh`() {
        assertFalse(ModelSyncRules.errorSuggestsModelListRefresh(null))
        assertFalse(ModelSyncRules.errorSuggestsModelListRefresh(""))
        assertFalse(ModelSyncRules.errorSuggestsModelListRefresh("Network timeout while connecting to 127.0.0.1"))
        assertFalse(ModelSyncRules.errorSuggestsModelListRefresh("Connection reset by peer"))
    }

    @Test
    fun `throttle allows the first refresh then waits for the interval`() {
        assertTrue(ModelSyncRules.shouldAutoRefresh(lastAttemptAt = 0L, now = 1_000L))
        assertFalse(
            ModelSyncRules.shouldAutoRefresh(
                lastAttemptAt = 1_000L,
                now = 1_000L + ModelSyncRules.NOTIFICATION_REFRESH_THROTTLE_MS - 1,
            ),
        )
        assertTrue(
            ModelSyncRules.shouldAutoRefresh(
                lastAttemptAt = 1_000L,
                now = 1_000L + ModelSyncRules.NOTIFICATION_REFRESH_THROTTLE_MS,
            ),
        )
    }
}
