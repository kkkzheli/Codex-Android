// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import android.content.Context
import android.net.ConnectivityManager

/**
 * Android apps honor the Wi-Fi HTTP proxy through the platform network stack, but the Codex
 * engine is a Linux binary inside PRoot that only reads proxy environment variables.
 * This reads the active network's system proxy so the engine follows the same setting.
 */
object SystemProxy {
    fun proxyUrl(host: String?, port: Int): String? {
        val trimmed = host?.trim().orEmpty()
        if (trimmed.isEmpty() || port <= 0) return null
        return "http://$trimmed:$port"
    }

    fun detect(context: Context): String? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val network = manager.activeNetwork ?: return null
        val proxy = manager.getLinkProperties(network)?.httpProxy ?: return null
        val host = runCatching { proxy.host }.getOrNull()
        val port = runCatching { proxy.port }.getOrNull() ?: -1
        return proxyUrl(host, port)
    }
}
