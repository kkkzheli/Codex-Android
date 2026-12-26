// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppModeTest {
    @Test
    fun storedValuesRoundTrip() {
        assertEquals(AppMode.CHATGPT, AppMode.fromStored("chatgpt"))
        assertEquals(AppMode.CODEX, AppMode.fromStored("codex"))
        assertEquals("chatgpt", AppMode.CHATGPT.stored)
        assertEquals("codex", AppMode.CODEX.stored)
    }

    @Test
    fun unknownOrMissingValueDefaultsToCodex() {
        assertEquals(AppMode.CODEX, AppMode.fromStored(null))
        assertEquals(AppMode.CODEX, AppMode.fromStored(""))
        assertEquals(AppMode.CODEX, AppMode.fromStored("work"))
    }
}
