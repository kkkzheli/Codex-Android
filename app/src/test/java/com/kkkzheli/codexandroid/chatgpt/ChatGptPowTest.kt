// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.chatgpt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGptPowTest {
    @Test
    fun fnvMatchesWebClientVectors() {
        assertEquals("888d766e", ChatGptPow.fnv1a32Hex("hello"))
        assertEquals("40746504", ChatGptPow.fnv1a32Hex("0.7211664326920544[]"))
        assertEquals("9d1f3ec1", ChatGptPow.fnv1a32Hex("abc123"))
        assertEquals("fa8ef507", ChatGptPow.fnv1a32Hex("中文测试"))
    }

    @Test
    fun solvesProofOfWorkLikeTheWebClient() {
        val base = { iteration: Int, _: Int -> "[null,null,null,$iteration,null,null,null,null,null,0,null]" }
        val token = ChatGptPow.solvePow(seed = "0.7211664326920544", difficulty = "0fff", baseJson = base, maxIterations = 5000)
        assertEquals(
            "gAAAAABW251bGwsbnVsbCxudWxsLDQsbnVsbCxudWxsLG51bGwsbnVsbCxudWxsLDAsbnVsbF0=~S",
            token,
        )
    }

    @Test
    fun tokenSatisfiesDifficultyCheck() {
        val base = { iteration: Int, _: Int -> "[0,${iteration * 7 % 1000},$iteration]" }
        val seed = "0.999"
        val difficulty = "0ff"
        val token = ChatGptPow.solvePow(seed, difficulty, base, maxIterations = 100_000)
        assertNotNull(token)
        val payload = token!!.removePrefix("gAAAAAB").removeSuffix("~S")
        assertTrue(ChatGptPow.fnv1a32Hex(seed + payload).take(difficulty.length) <= difficulty)
    }

    @Test
    fun givesUpAfterMaxIterations() {
        val base = { _: Int, _: Int -> "[]" }
        assertNull(ChatGptPow.solvePow("0.1", "0000", base, maxIterations = 5))
    }

    @Test
    fun base64JsonMatchesBrowserBtoa() {
        assertEquals("W251bGwsbnVsbCxudWxsLDQsbnVsbCxudWxsLG51bGwsbnVsbCxudWxsLDAsbnVsbF0=", ChatGptPow.base64Json("[null,null,null,4,null,null,null,null,null,0,null]"))
    }
}
