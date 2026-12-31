// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

/**
 * Rules that keep the model picker aligned with the OpenAI cloud catalog instead of a hardcoded
 * list: the engine's remote catalog is plan-scoped (free/plus/pro), refreshed from the cloud, and
 * changes when the subscription changes. These constants and predicates drive when the app asks
 * the app-server for a fresh `model/list` and which errors mean the current list is stale.
 */
object ModelSyncRules {
    /**
     * codex-rs models-manager keeps a remote catalog TTL of ~5 minutes, so an app-side refresh
     * every 5 minutes always lands on a fresh cloud fetch rather than a cached reply.
     */
    const val AUTO_REFRESH_INTERVAL_MS: Long = 5 * 60 * 1000L

    /** Minimum gap between notification/error-triggered refreshes so event storms stay cheap. */
    const val NOTIFICATION_REFRESH_THROTTLE_MS: Long = 30_000L

    private val ERROR_HINTS = listOf(
        "model", "plan", "upgrade", "not available", "unavailable", "no access", "not included",
        "unsupported", "permission", "quota", "模型", "套餐", "升级", "升級", "无权", "無權", "订阅", "訂閱",
    )

    /**
     * True when a turn/send error most likely stems from the selected model not being usable on
     * the current account (plan changed, model retired, renamed, or gated) — the model picker
     * should be refreshed from the cloud so the stale option disappears.
     */
    fun errorSuggestsModelListRefresh(message: String?): Boolean {
        val text = message?.lowercase() ?: return false
        if (text.isBlank()) return false
        return ERROR_HINTS.any { text.contains(it) }
    }

    fun shouldAutoRefresh(lastAttemptAt: Long, now: Long, minIntervalMs: Long = NOTIFICATION_REFRESH_THROTTLE_MS): Boolean =
        lastAttemptAt <= 0L || now - lastAttemptAt >= minIntervalMs
}
