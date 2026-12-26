// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.chatgpt

import java.util.Base64

/**
 * Proof-of-work for chatgpt.com's sentinel chat-requirements, mirroring the web client
 * (32-bit FNV-style hash of `seed + base64(json(fingerprint))` below the difficulty prefix).
 */
object ChatGptPow {
    fun fnv1a32Hex(input: String): String {
        var t = 0x811C9DC5L
        for (ch in input) {
            t = (t xor ch.code.toLong()) and 0xFFFFFFFFL
            t = (t * 0x01000193L) and 0xFFFFFFFFL
        }
        t = (t xor (t ushr 16)) and 0xFFFFFFFFL
        t = (t * 0x85EBCA6BL) and 0xFFFFFFFFL
        t = (t xor (t ushr 13)) and 0xFFFFFFFFL
        t = (t * 0xC2B2AE35L) and 0xFFFFFFFFL
        t = (t xor (t ushr 16)) and 0xFFFFFFFFL
        return t.toString(16).padStart(8, '0')
    }

    fun base64Json(json: String): String =
        Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))

    fun solvePow(
        seed: String,
        difficulty: String,
        baseJson: (iteration: Int, elapsedMs: Int) -> String,
        maxIterations: Int = 500_000,
        clock: () -> Long = { System.nanoTime() },
    ): String? {
        if (difficulty.isEmpty()) return null
        val start = clock()
        for (iteration in 0 until maxIterations) {
            val elapsedMs = ((clock() - start) / 1_000_000L).toInt().coerceAtLeast(0)
            val payload = base64Json(baseJson(iteration, elapsedMs))
            if (fnv1a32Hex(seed + payload).take(difficulty.length) <= difficulty) {
                return "gAAAAAB$payload~S"
            }
        }
        return null
    }
}
