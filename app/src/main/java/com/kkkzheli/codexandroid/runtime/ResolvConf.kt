// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

object ResolvConf {
    val FALLBACK = listOf("8.8.8.8", "1.1.1.1")

    private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun servers(raw: List<String>): List<String> =
        raw.map { it.trim() }
            .filter { IPV4.matches(it) }
            .distinct()
            .ifEmpty { FALLBACK }

    fun render(servers: List<String>): String =
        servers.joinToString(separator = "\n", postfix = "\n") { "nameserver $it" }
}
