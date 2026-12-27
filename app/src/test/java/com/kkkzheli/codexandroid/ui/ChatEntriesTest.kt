// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.protocol.ChatItem
import com.kkkzheli.codexandroid.protocol.PlanStep
import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.protocol.TokenUsage
import com.kkkzheli.codexandroid.protocol.TurnView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatEntriesTest {
    private fun user(id: String, text: String = "hi") = ChatItem.UserMessage(id, text)
    private fun agent(id: String, text: String = "hello") = ChatItem.AgentMessage(id, text)
    private fun command(id: String) = ChatItem.CommandExecution(id, "ls", "/root/workspace", "completed")

    @Test
    fun user_message_then_turn_status_then_assistant_items() {
        val view = ThreadView(
            threadId = "t1",
            turns = listOf(
                TurnView(
                    id = "turn1",
                    status = "completed",
                    items = listOf(user("u1"), command("c1"), agent("a1")),
                ),
            ),
        )
        val entries = buildChatEntries(view)
        assertEquals(
            listOf(
                "item:u1",
                "status:turn1:completed",
                "item:c1",
                "item:a1",
            ),
            entries.map { e ->
                when (e) {
                    is ChatEntry.Item -> "item:${e.item.id}"
                    is ChatEntry.TurnStatus -> "status:${e.turnId}:${e.status}"
                    is ChatEntry.Plan -> "plan"
                    is ChatEntry.Warning -> "warning"
                    is ChatEntry.Error -> "error"
                }
            },
        )
    }

    @Test
    fun in_progress_turn_with_only_user_message_has_no_status_line() {
        val view = ThreadView(
            threadId = "t1",
            turns = listOf(TurnView(id = "turn1", status = "inProgress", items = listOf(user("u1")))),
            activeTurnId = "turn1",
        )
        val entries = buildChatEntries(view)
        assertEquals(1, entries.size)
        assertTrue(entries.single() is ChatEntry.Item)
    }

    @Test
    fun in_progress_turn_puts_status_before_streaming_assistant_item() {
        val view = ThreadView(
            threadId = "t1",
            turns = listOf(
                TurnView(
                    id = "turn1",
                    status = "inProgress",
                    items = listOf(user("u1"), agent("a1")),
                ),
            ),
            activeTurnId = "turn1",
        )
        val entries = buildChatEntries(view)
        assertEquals(3, entries.size)
        assertEquals("u1", (entries[0] as ChatEntry.Item).item.id)
        val status = entries[1] as ChatEntry.TurnStatus
        assertEquals("inProgress", status.status)
        assertEquals("a1", (entries[2] as ChatEntry.Item).item.id)
    }

    @Test
    fun completed_turn_with_only_user_message_appends_status_line() {
        val view = ThreadView(
            threadId = "t1",
            turns = listOf(TurnView(id = "turn1", status = "interrupted", items = listOf(user("u1")))),
        )
        val entries = buildChatEntries(view)
        assertEquals(2, entries.size)
        assertTrue(entries[0] is ChatEntry.Item)
        assertEquals("interrupted", (entries[1] as ChatEntry.TurnStatus).status)
    }

    @Test
    fun steer_user_message_keeps_original_order_after_assistant_items() {
        val view = ThreadView(
            threadId = "t1",
            turns = listOf(
                TurnView(
                    id = "turn1",
                    status = "completed",
                    items = listOf(user("u1"), agent("a1"), user("u2", "steer")),
                ),
            ),
        )
        val entries = buildChatEntries(view)
        assertEquals(
            listOf("item:u1", "status:turn1:completed", "item:a1", "item:u2"),
            entries.map { e ->
                when (e) {
                    is ChatEntry.Item -> "item:${e.item.id}"
                    is ChatEntry.TurnStatus -> "status:${e.turnId}:${e.status}"
                    is ChatEntry.Plan -> "plan"
                    is ChatEntry.Warning -> "warning"
                    is ChatEntry.Error -> "error"
                }
            },
        )
    }

    @Test
    fun plan_warnings_and_errors_follow_turns_and_status_carries_details() {
        val view = ThreadView(
            threadId = "t1",
            turns = listOf(
                TurnView(
                    id = "turn1",
                    status = "failed",
                    error = "boom",
                    durationMs = 1500,
                    items = listOf(user("u1"), agent("a1")),
                    plan = listOf(PlanStep("step", "inProgress")),
                ),
            ),
            warnings = listOf("warn"),
            lastError = "last",
        )
        val entries = buildChatEntries(view)
        val status = entries.filterIsInstance<ChatEntry.TurnStatus>().single()
        assertEquals("boom", status.error)
        assertEquals(1500L, status.durationMs)
        assertTrue(entries.drop(3).first() is ChatEntry.Plan)
        assertTrue(entries.any { it is ChatEntry.Warning && it.message == "warn" })
        assertTrue(entries.last() is ChatEntry.Error && (entries.last() as ChatEntry.Error).message == "last")
    }

    @Test
    fun turn_timestamp_and_token_usage_flow_into_entries() {
        val usage = TokenUsage(150, 40, 190)
        val view = ThreadView(
            threadId = "t1",
            turns = listOf(
                TurnView(
                    id = "turn1",
                    status = "inProgress",
                    startedAtMs = 1_700_000_000_000L,
                    tokenUsage = usage,
                    items = listOf(user("u1"), agent("a1")),
                ),
            ),
            activeTurnId = "turn1",
        )
        val entries = buildChatEntries(view)
        val first = entries.first() as ChatEntry.Item
        assertEquals(1_700_000_000_000L, first.turnStartedAtMs)
        val status = entries.filterIsInstance<ChatEntry.TurnStatus>().single()
        assertEquals(1_700_000_000_000L, status.startedAtMs)
        assertEquals(usage, status.tokenUsage)
    }
}
