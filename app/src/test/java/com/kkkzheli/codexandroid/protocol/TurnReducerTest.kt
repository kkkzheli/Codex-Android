// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnReducerTest {

    private fun msg(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    @Test
    fun agent_message_deltas_accumulate() {
        var state = TurnProgress()

        state = TurnReducer.reduce(
            state,
            msg("""{"method":"item/agentMessage/delta","params":{"delta":"CO","itemId":"i1","threadId":"t","turnId":"u"}}"""),
        )
        state = TurnReducer.reduce(
            state,
            msg("""{"method":"item/agentMessage/delta","params":{"delta":"DEX","itemId":"i1","threadId":"t","turnId":"u"}}"""),
        )

        assertEquals("CODEX", state.deltaText)
        assertFalse(state.completed)
        assertEquals("CODEX", TurnReducer.finalText(state))
    }

    @Test
    fun completed_agent_message_item_is_used() {
        var state = TurnProgress()

        state = TurnReducer.reduce(
            state,
            msg("""{"method":"item/completed","params":{"item":{"id":"i1","type":"agentMessage","text":"Hello"},"threadId":"t","turnId":"u"}}"""),
        )
        state = TurnReducer.reduce(
            state,
            msg("""{"method":"item/completed","params":{"item":{"id":"i2","type":"agentMessage","text":"World"},"threadId":"t","turnId":"u"}}"""),
        )

        assertEquals("HelloWorld", TurnReducer.finalText(state))
    }

    @Test
    fun turn_error_is_surfaced() {
        var state = TurnProgress(deltaText = "partial")

        state = TurnReducer.reduce(
            state,
            msg("""{"method":"turn/completed","params":{"threadId":"t","turn":{"id":"u","status":"failed","error":{"message":"model unavailable"}}}}"""),
        )

        assertTrue(state.completed)
        assertEquals("failed", state.status)
        assertEquals("model unavailable", state.error)
        assertEquals("partial", TurnReducer.finalText(state))
    }

    @Test
    fun unrelated_notifications_are_ignored() {
        val state = TurnProgress(deltaText = "x")
        val message = msg("""{"method":"item/started","params":{"item":{"id":"i1","type":"commandExecution"}}}""")

        assertSame(state, TurnReducer.reduce(state, message))
    }

    @Test
    fun retryable_error_is_recorded_as_warning() {
        var state = TurnProgress(deltaText = "x")

        state = TurnReducer.reduce(
            state,
            msg("""{"method":"error","params":{"error":{"message":"rate limited"},"threadId":"t","turnId":"u","willRetry":true}}"""),
        )

        assertEquals(listOf("rate limited"), state.warnings)
        assertNull(state.error)
        assertFalse(state.completed)
    }

    @Test
    fun non_retryable_error_is_surfaced() {
        var state = TurnProgress()

        state = TurnReducer.reduce(
            state,
            msg("""{"method":"error","params":{"error":{"message":"model unavailable"},"threadId":"t","turnId":"u","willRetry":false}}"""),
        )

        assertEquals("model unavailable", state.error)
        assertTrue(state.warnings.isEmpty())
    }

    @Test
    fun warning_notification_is_collected() {
        var state = TurnProgress()

        state = TurnReducer.reduce(
            state,
            msg("""{"method":"warning","params":{"message":"low disk","threadId":"t"}}"""),
        )

        assertEquals(listOf("low disk"), state.warnings)
    }
}
