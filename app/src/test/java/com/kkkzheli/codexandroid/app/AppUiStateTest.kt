// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.usage.ThreadTokenUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AppUiStateTest {
    @Test
    fun without_active_thread_clears_conversation_view_and_context_usage() {
        val state = AppUiState(
            threadView = ThreadView("t1"),
            threadLoading = true,
            threadError = "boom",
            threadTokenUsage = ThreadTokenUsage(totalTokens = 190_000, contextWindow = 258_000, lastTotalTokens = 120_000),
            sending = true,
        )

        val cleared = state.withoutActiveThread()

        assertNull(cleared.threadView)
        assertNull(cleared.threadTokenUsage)
        assertNull(cleared.threadError)
        assertFalse(cleared.threadLoading)
        assertEquals(emptyList<Any>(), cleared.pendingApprovals)
        assertEquals(true, cleared.sending)
    }
}
