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

class SessionReducerTest {

    private fun msg(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    private fun started(threadId: String = "t1", turnId: String = "u1"): ThreadView =
        ThreadEventReducer.apply(
            ThreadView(threadId),
            msg("""{"method":"turn/started","params":{"threadId":"$threadId","turn":{"id":"$turnId","status":"inProgress","items":[]}}}"""),
        )

    private fun itemCompleted(turnId: String, itemJson: String, completedAtMs: Long = 5L): JsonObject =
        msg("""{"method":"item/completed","params":{"threadId":"t1","turnId":"$turnId","item":$itemJson,"completedAtMs":$completedAtMs}}""")

    @Test
    fun agent_message_delta_appends_and_item_completed_replaces() {
        val v1 = started()
        assertEquals("u1", v1.activeTurnId)
        assertEquals("inProgress", v1.turns.single().status)

        val v2 = ThreadEventReducer.apply(
            v1,
            msg("""{"method":"item/agentMessage/delta","params":{"threadId":"t1","turnId":"u1","itemId":"m1","delta":"Hel"}}"""),
        )
        val v3 = ThreadEventReducer.apply(
            v2,
            msg("""{"method":"item/agentMessage/delta","params":{"threadId":"t1","turnId":"u1","itemId":"m1","delta":"lo"}}"""),
        )
        val streaming = v3.turns.single().items.single() as ChatItem.AgentMessage
        assertEquals("Hello", streaming.text)
        assertTrue(streaming.streaming)

        val v4 = ThreadEventReducer.apply(
            v3,
            itemCompleted("u1", """{"id":"m1","type":"agentMessage","text":"Hello world"}"""),
        )
        val done = v4.turns.single().items.single() as ChatItem.AgentMessage
        assertEquals("Hello world", done.text)
        assertFalse(done.streaming)
    }

    @Test
    fun reasoning_summary_parts_and_deltas_accumulate() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/started","params":{"threadId":"t1","turnId":"u1","item":{"id":"r1","type":"reasoning","summary":[],"content":[]},"startedAtMs":1}}"""),
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/reasoning/summaryPartAdded","params":{"threadId":"t1","turnId":"u1","itemId":"r1","summaryIndex":0}}"""),
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/reasoning/summaryTextDelta","params":{"threadId":"t1","turnId":"u1","itemId":"r1","summaryIndex":0,"delta":"Thinking"}}"""),
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/reasoning/summaryPartAdded","params":{"threadId":"t1","turnId":"u1","itemId":"r1","summaryIndex":1}}"""),
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/reasoning/summaryTextDelta","params":{"threadId":"t1","turnId":"u1","itemId":"r1","summaryIndex":1,"delta":"More"}}"""),
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/reasoning/textDelta","params":{"threadId":"t1","turnId":"u1","itemId":"r1","contentIndex":0,"delta":"raw"}}"""),
        )
        val reasoning = v.turns.single().items.single() as ChatItem.Reasoning
        assertEquals(listOf("Thinking", "More"), reasoning.summary)
        assertEquals(listOf("raw"), reasoning.content)
        assertTrue(reasoning.streaming)

        val completed = ThreadEventReducer.apply(
            v,
            itemCompleted(
                "u1",
                """{"id":"r1","type":"reasoning","summary":[{"type":"summary_text","text":"Final thought"}],"content":[{"type":"reasoning_text","text":"full"}]}""",
            ),
        )
        val final = completed.turns.single().items.single() as ChatItem.Reasoning
        assertEquals(listOf("Final thought"), final.summary)
        assertEquals(listOf("full"), final.content)
        assertFalse(final.streaming)
    }

    @Test
    fun reasoning_completion_without_text_keeps_streamed_chain() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/reasoning/summaryTextDelta","params":{"threadId":"t1","turnId":"u1","itemId":"r1","summaryIndex":0,"delta":"streamed thought"}}"""),
        )
        v = ThreadEventReducer.apply(
            v,
            itemCompleted("u1", """{"id":"r1","type":"reasoning","summary":[],"content":[]}"""),
        )
        val final = v.turns.single().items.single() as ChatItem.Reasoning
        assertEquals(listOf("streamed thought"), final.summary)
        assertFalse(final.streaming)
    }

    @Test
    fun reasoning_tracks_segment_start_and_completed_duration() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/started","params":{"threadId":"t1","turnId":"u1","startedAtMs":1000,"item":{"id":"r1","type":"reasoning","summary":[],"content":[]}}}"""),
            nowMs = 1000L,
        )
        val running = v.turns.single().items.single() as ChatItem.Reasoning
        assertEquals(1000L, running.startedAtMs)
        assertNull(running.durationMs)
        assertTrue(running.streaming)

        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/reasoning/summaryTextDelta","params":{"threadId":"t1","turnId":"u1","itemId":"r1","summaryIndex":0,"delta":"Working"}}"""),
            nowMs = 2200L,
        )
        val streaming = v.turns.single().items.single() as ChatItem.Reasoning
        assertEquals(1000L, streaming.startedAtMs)
        assertNull(streaming.durationMs)

        v = ThreadEventReducer.apply(
            v,
            itemCompleted(
                "u1",
                """{"id":"r1","type":"reasoning","summary":[{"type":"summary_text","text":"Finished"}],"content":[]}""",
                completedAtMs = 4300L,
            ),
            nowMs = 4300L,
        )
        val done = v.turns.single().items.single() as ChatItem.Reasoning
        assertEquals(4300L - 1000L, done.durationMs)
        assertEquals(1000L, done.startedAtMs)
        assertFalse(done.streaming)
    }

    @Test
    fun reasoning_created_from_stream_delta_uses_delta_time_and_completion_time() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/reasoning/summaryTextDelta","params":{"threadId":"t1","turnId":"u1","itemId":"r2","summaryIndex":0,"delta":"Thinking"}}"""),
            nowMs = 5000L,
        )
        assertEquals(5000L, (v.turns.single().items.single() as ChatItem.Reasoning).startedAtMs)

        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/completed","params":{"threadId":"t1","turnId":"u1","item":{"id":"r2","type":"reasoning","summary":[],"content":[]}}}"""),
            nowMs = 7250L,
        )
        val done = v.turns.single().items.single() as ChatItem.Reasoning
        assertEquals(2250L, done.durationMs)
        assertFalse(done.streaming)
    }

    @Test
    fun reasoning_item_json_parses_explicit_duration() {
        val parsed = ThreadEventReducer.parseItem(
            msg("""{"id":"r3","type":"reasoning","summary":[],"content":[],"startedAtMs":1000,"durationMs":2500}"""),
        ) as ChatItem.Reasoning
        assertEquals(1000L, parsed.startedAtMs)
        assertEquals(2500L, parsed.durationMs)
    }

    @Test
    fun command_execution_output_and_status_update() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            msg(
                """{"method":"item/started","params":{"threadId":"t1","turnId":"u1","startedAtMs":1,"item":{"id":"c1","type":"commandExecution","command":"ls -la","cwd":"/root/workspace","status":"inProgress","commandActions":[],"aggregatedOutput":null,"exitCode":null,"durationMs":null}}}""",
            ),
        )
        val running = v.turns.single().items.single() as ChatItem.CommandExecution
        assertEquals("ls -la", running.command)
        assertEquals("/root/workspace", running.cwd)
        assertEquals("inProgress", running.status)
        assertEquals("", running.output)

        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/commandExecution/outputDelta","params":{"threadId":"t1","turnId":"u1","itemId":"c1","delta":"total 0\n"}}"""),
        )
        assertEquals("total 0\n", (v.turns.single().items.single() as ChatItem.CommandExecution).output)

        v = ThreadEventReducer.apply(
            v,
            itemCompleted(
                "u1",
                """{"id":"c1","type":"commandExecution","command":"ls -la","cwd":"/root/workspace","status":"completed","commandActions":[],"aggregatedOutput":"total 0\nfile\n","exitCode":0,"durationMs":12}""",
            ),
        )
        val done = v.turns.single().items.single() as ChatItem.CommandExecution
        assertEquals("completed", done.status)
        assertEquals(0, done.exitCode)
        assertEquals("total 0\nfile\n", done.output)
        assertEquals(12L, done.durationMs)
    }

    @Test
    fun file_change_changes_parse() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            msg(
                """{"method":"item/started","params":{"threadId":"t1","turnId":"u1","startedAtMs":1,"item":{"id":"f1","type":"fileChange","status":"inProgress","changes":[]}}}""",
            ),
        )
        val running = v.turns.single().items.single() as ChatItem.FileChange
        assertEquals("inProgress", running.status)
        assertTrue(running.changes.isEmpty())

        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/fileChange/outputDelta","params":{"threadId":"t1","turnId":"u1","itemId":"f1","delta":"applying"}}"""),
        )
        assertEquals("applying", (v.turns.single().items.single() as ChatItem.FileChange).output)

        v = ThreadEventReducer.apply(
            v,
            itemCompleted(
                "u1",
                """{"id":"f1","type":"fileChange","status":"completed","changes":[{"path":"notes.txt","kind":{"type":"add"},"diff":"@@ -0,0 +1 @@\n+hello"},{"path":"a.txt","kind":{"type":"update","move_path":null},"diff":"-a\n+b"}]}""",
            ),
        )
        val done = v.turns.single().items.single() as ChatItem.FileChange
        assertEquals("completed", done.status)
        assertEquals(
            listOf(
                FileChangeEntry("notes.txt", "add", "@@ -0,0 +1 @@\n+hello"),
                FileChangeEntry("a.txt", "update", "-a\n+b"),
            ),
            done.changes,
        )
    }

    @Test
    fun plan_deltas_and_plan_updated_replace_steps() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/started","params":{"threadId":"t1","turnId":"u1","startedAtMs":1,"item":{"id":"p1","type":"plan","text":""}}}"""),
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/plan/delta","params":{"threadId":"t1","turnId":"u1","itemId":"p1","delta":"1. 检查"}}"""),
        )
        assertEquals("1. 检查", (v.turns.single().items.single() as ChatItem.Plan).text)

        v = ThreadEventReducer.apply(
            v,
            itemCompleted("u1", """{"id":"p1","type":"plan","text":"1. 检查\n2. 修改"}"""),
        )
        assertEquals("1. 检查\n2. 修改", (v.turns.single().items.single() as ChatItem.Plan).text)

        v = ThreadEventReducer.apply(
            v,
            msg(
                """{"method":"turn/plan/updated","params":{"threadId":"t1","turnId":"u1","explanation":"计划","plan":[{"step":"检查","status":"completed"},{"step":"修改","status":"inProgress"}]}}""",
            ),
        )
        assertEquals(
            listOf(PlanStep("检查", "completed"), PlanStep("修改", "inProgress")),
            v.turns.single().plan,
        )
    }

    @Test
    fun turn_completed_updates_status_error_duration_and_clears_active() {
        var v = ThreadEventReducer.apply(started(turnId = "u1"), itemCompleted("u1", """{"id":"m1","type":"agentMessage","text":"done"}"""))
        v = ThreadEventReducer.apply(
            v,
            msg(
                """{"method":"turn/completed","params":{"threadId":"t1","turn":{"id":"u1","status":"completed","items":[{"id":"m1","type":"agentMessage","text":"done"}],"error":null,"durationMs":1234}}}""",
            ),
        )
        assertNull(v.activeTurnId)
        val turn = v.turns.single()
        assertEquals("completed", turn.status)
        assertEquals(1234L, turn.durationMs)
        assertNull(turn.error)
        assertEquals(ChatItem.AgentMessage("m1", "done"), turn.items.single())

        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"turn/started","params":{"threadId":"t1","turn":{"id":"u2","status":"inProgress","items":[]}}}"""),
        )
        assertEquals("u2", v.activeTurnId)
        v = ThreadEventReducer.apply(
            v,
            msg(
                """{"method":"turn/completed","params":{"threadId":"t1","turn":{"id":"u2","status":"failed","items":[],"error":{"message":"boom"},"durationMs":5}}}""",
            ),
        )
        assertNull(v.activeTurnId)
        val failed = v.turns[1]
        assertEquals("failed", failed.status)
        assertEquals("boom", failed.error)
        assertEquals(5L, failed.durationMs)
    }

    @Test
    fun turn_completed_merges_items_instead_of_replacing() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            itemCompleted("u1", """{"id":"m0","type":"userMessage","content":[{"type":"text","text":"hi"}]}"""),
        )
        v = ThreadEventReducer.apply(v, itemCompleted("u1", """{"id":"m1","type":"agentMessage","text":"ok"}"""))
        v = ThreadEventReducer.apply(
            v,
            msg(
                """{"method":"turn/completed","params":{"threadId":"t1","turn":{"id":"u1","status":"completed","items":[{"id":"m1","type":"agentMessage","text":"ok"}],"error":null,"durationMs":10}}}""",
            ),
        )
        assertEquals(
            listOf(ChatItem.UserMessage("m0", "hi"), ChatItem.AgentMessage("m1", "ok")),
            v.turns.single().items,
        )
    }

    @Test
    fun turn_started_with_partial_items_keeps_existing_items() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            itemCompleted("u1", """{"id":"m0","type":"userMessage","content":[{"type":"text","text":"hi"}]}"""),
        )
        v = ThreadEventReducer.apply(
            v,
            msg(
                """{"method":"turn/started","params":{"threadId":"t1","turn":{"id":"u1","status":"inProgress","items":[{"id":"m1","type":"agentMessage","text":"x"}]}}}""",
            ),
        )
        assertEquals(
            listOf(ChatItem.UserMessage("m0", "hi"), ChatItem.AgentMessage("m1", "x")),
            v.turns.single().items,
        )
    }

    @Test
    fun retryable_error_and_warning_append_warnings_nonretryable_sets_last_error() {
        val v0 = ThreadView("t1")
        val v1 = ThreadEventReducer.apply(
            v0,
            msg("""{"method":"error","params":{"threadId":"t1","turnId":"u1","willRetry":true,"error":{"message":"reconnecting"}}}"""),
        )
        assertEquals(listOf("reconnecting"), v1.warnings)
        assertNull(v1.lastError)

        val v2 = ThreadEventReducer.apply(v1, msg("""{"method":"warning","params":{"message":"slow"}}"""))
        assertEquals(listOf("reconnecting", "slow"), v2.warnings)

        val v3 = ThreadEventReducer.apply(
            v2,
            msg("""{"method":"error","params":{"threadId":"t1","turnId":"u1","willRetry":false,"error":{"message":"quota"}}}"""),
        )
        assertEquals("quota", v3.lastError)
        assertEquals(listOf("reconnecting", "slow"), v3.warnings)

        val ignored = ThreadEventReducer.apply(v2, msg("""{"method":"warning","params":{"message":"other","threadId":"t2"}}"""))
        assertEquals(listOf("reconnecting", "slow"), ignored.warnings)
    }

    @Test
    fun token_usage_updated_sets_totals() {
        val v = ThreadEventReducer.apply(
            ThreadView("t1"),
            msg(
                """{"method":"thread/tokenUsage/updated","params":{"threadId":"t1","turnId":"u1","tokenUsage":{"total":{"inputTokens":10,"outputTokens":20,"totalTokens":30,"cachedInputTokens":0,"reasoningOutputTokens":0},"last":{"inputTokens":1,"outputTokens":2,"totalTokens":3,"cachedInputTokens":0,"reasoningOutputTokens":0}}}}""",
            ),
        )
        // The turn footer shows the latest request's usage (last), not the thread-wide total.
        assertEquals(TokenUsage(1, 2, 3), v.tokenUsage)
    }

    @Test
    fun turn_timestamps_and_per_turn_token_deltas() {
        var v = ThreadEventReducer.apply(
            ThreadView("t1"),
            msg("""{"method":"turn/started","params":{"threadId":"t1","turn":{"id":"u1","status":"inProgress","items":[]}}}"""),
            nowMs = 1_000L,
        )
        assertEquals(1_000L, v.turns.single().startedAtMs)
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"thread/tokenUsage/updated","params":{"threadId":"t1","turnId":"u1","tokenUsage":{"total":{"inputTokens":100,"outputTokens":20,"totalTokens":120},"last":{"inputTokens":100,"outputTokens":20,"totalTokens":120}}}}"""),
        )
        assertEquals(TokenUsage(100, 20, 120), v.turns.single().tokenUsage)
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"thread/tokenUsage/updated","params":{"threadId":"t1","turnId":"u1","tokenUsage":{"total":{"inputTokens":220,"outputTokens":50,"totalTokens":270},"last":{"inputTokens":120,"outputTokens":30,"totalTokens":150}}}}"""),
        )
        assertEquals(TokenUsage(220, 50, 270), v.turns.single().tokenUsage)
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"turn/completed","params":{"threadId":"t1","turn":{"id":"u1","status":"completed","items":[],"error":null,"durationMs":5000}}}"""),
        )
        assertEquals(1_000L, v.turns.single().startedAtMs)
        assertEquals(TokenUsage(220, 50, 270), v.turns.single().tokenUsage)

        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"turn/started","params":{"threadId":"t1","turn":{"id":"u2","status":"inProgress","items":[]}}}"""),
            nowMs = 2_000L,
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"thread/tokenUsage/updated","params":{"threadId":"t1","turnId":"u2","tokenUsage":{"total":{"inputTokens":340,"outputTokens":80,"totalTokens":420},"last":{"inputTokens":120,"outputTokens":30,"totalTokens":150}}}}"""),
        )
        val second = v.turns.first { it.id == "u2" }
        assertEquals(2_000L, second.startedAtMs)
        assertEquals(TokenUsage(120, 30, 150), second.tokenUsage)
    }

    @Test
    fun per_turn_token_delta_keeps_cache_and_reasoning_breakdowns() {
        var v = ThreadEventReducer.apply(
            ThreadView("t1"),
            msg("""{"method":"turn/started","params":{"threadId":"t1","turn":{"id":"u1","status":"inProgress","items":[]}}}"""),
            nowMs = 1_000L,
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"thread/tokenUsage/updated","params":{"threadId":"t1","turnId":"u1","tokenUsage":{"total":{"inputTokens":1000,"cachedInputTokens":900,"cacheWriteInputTokens":20,"outputTokens":80,"reasoningOutputTokens":30,"totalTokens":1080},"last":{"inputTokens":1000,"cachedInputTokens":900,"cacheWriteInputTokens":20,"outputTokens":80,"reasoningOutputTokens":30,"totalTokens":1080}}}}"""),
        )
        assertEquals(
            TokenUsage(1000, 80, 1080, cachedInputTokens = 900, cacheWriteInputTokens = 20, reasoningOutputTokens = 30),
            v.turns.single().tokenUsage,
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"thread/tokenUsage/updated","params":{"threadId":"t1","turnId":"u1","tokenUsage":{"total":{"inputTokens":1500,"cachedInputTokens":1400,"cacheWriteInputTokens":20,"outputTokens":150,"reasoningOutputTokens":60,"totalTokens":1650},"last":{"inputTokens":500,"cachedInputTokens":500,"cacheWriteInputTokens":0,"outputTokens":70,"reasoningOutputTokens":30,"totalTokens":570}}}}"""),
        )
        assertEquals(
            TokenUsage(1500, 150, 1650, cachedInputTokens = 1400, cacheWriteInputTokens = 20, reasoningOutputTokens = 60),
            v.turns.single().tokenUsage,
        )
    }

    @Test
    fun first_event_of_non_first_turn_derives_baseline_when_thread_was_not_seeded() {
        var v = ThreadEventReducer.apply(
            ThreadView("t1", turns = listOf(TurnView("u0", "completed"), TurnView("u1", "inProgress")), activeTurnId = "u1"),
            msg("""{"method":"thread/tokenUsage/updated","params":{"threadId":"t1","turnId":"u1","tokenUsage":{"total":{"inputTokens":1300,"cachedInputTokens":1000,"outputTokens":250,"reasoningOutputTokens":50,"totalTokens":1550},"last":{"inputTokens":300,"cachedInputTokens":250,"outputTokens":50,"reasoningOutputTokens":20,"totalTokens":350}}}}"""),
        )
        val turn = v.turns.first { it.id == "u1" }
        assertEquals(TokenUsage(300, 50, 350, cachedInputTokens = 250, reasoningOutputTokens = 20), turn.tokenUsage)
        assertEquals(
            TokenUsage(1000, 200, 1200, cachedInputTokens = 750, reasoningOutputTokens = 30),
            v.turnTokenBaselines["u1"],
        )

        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"thread/tokenUsage/updated","params":{"threadId":"t1","turnId":"u1","tokenUsage":{"total":{"inputTokens":1600,"cachedInputTokens":1250,"outputTokens":320,"reasoningOutputTokens":70,"totalTokens":1920},"last":{"inputTokens":300,"cachedInputTokens":250,"outputTokens":70,"reasoningOutputTokens":20,"totalTokens":370}}}}"""),
        )
        assertEquals(
            TokenUsage(600, 120, 720, cachedInputTokens = 500, reasoningOutputTokens = 40),
            v.turns.first { it.id == "u1" }.tokenUsage,
            )
    }

    @Test
    fun per_turn_tokens_use_seeded_cumulative_baseline_for_loaded_threads() {
        var v = ThreadEventReducer.apply(
            ThreadView("t1", cumulativeTokens = TokenUsage(1000, 200, 1200)),
            msg("""{"method":"turn/started","params":{"threadId":"t1","turn":{"id":"u9","status":"inProgress","items":[]}}}"""),
            nowMs = 5_000L,
        )
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"thread/tokenUsage/updated","params":{"threadId":"t1","turnId":"u9","tokenUsage":{"total":{"inputTokens":1100,"outputTokens":250,"totalTokens":1350},"last":{"inputTokens":100,"outputTokens":50,"totalTokens":150}}}}"""),
        )
        assertEquals(TokenUsage(100, 50, 150), v.turns.first { it.id == "u9" }.tokenUsage)
    }

    @Test
    fun other_thread_notifications_are_ignored() {
        val v = started(threadId = "t1")
        val ignored = listOf(
            """{"method":"turn/started","params":{"threadId":"t2","turn":{"id":"x","status":"inProgress","items":[]}}}""",
            """{"method":"item/agentMessage/delta","params":{"threadId":"t2","turnId":"u1","itemId":"m1","delta":"x"}}""",
            """{"method":"item/completed","params":{"threadId":"t2","turnId":"u1","item":{"id":"m1","type":"agentMessage","text":"x"},"completedAtMs":5}}""",
            """{"method":"turn/completed","params":{"threadId":"t2","turn":{"id":"u1","status":"completed","items":[]}}}""",
            """{"method":"error","params":{"threadId":"t2","turnId":"u1","willRetry":false,"error":{"message":"x"}}}""",
            """{"method":"thread/tokenUsage/updated","params":{"threadId":"t2","turnId":"u1","tokenUsage":{"total":{"inputTokens":1,"outputTokens":1,"totalTokens":2},"last":{"inputTokens":1,"outputTokens":1,"totalTokens":2}}}}""",
            """{"method":"item/mcpToolCall/progress","params":{"threadId":"t2","turnId":"u1","itemId":"x","message":"y"}}""",
            """{"method":"turn/diff/updated","params":{"threadId":"t1","turnId":"u1","diff":"x"}}""",
        )
        for (json in ignored) {
            assertSame(json, v, ThreadEventReducer.apply(v, msg(json)))
        }
        assertSame(v, ThreadEventReducer.apply(v, msg("""{"result":{}}""")))
    }

    @Test
    fun unknown_item_type_becomes_unknown_item() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            itemCompleted("u1", """{"id":"x1","type":"someFutureItem","foo":1}"""),
        )
        assertEquals(ChatItem.Unknown("x1", "someFutureItem"), v.turns.single().items.single())
    }

    @Test
    fun item_started_does_not_clobber_existing_item() {
        var v = started()
        v = ThreadEventReducer.apply(
            v,
            msg("""{"method":"item/agentMessage/delta","params":{"threadId":"t1","turnId":"u1","itemId":"m1","delta":"abc"}}"""),
        )
        v = ThreadEventReducer.apply(
            v,
            msg(
                """{"method":"item/started","params":{"threadId":"t1","turnId":"u1","startedAtMs":1,"item":{"id":"m1","type":"agentMessage","text":""}}}""",
            ),
        )
        assertEquals("abc", (v.turns.single().items.single() as ChatItem.AgentMessage).text)
    }

    @Test
    fun seed_from_thread_history_builds_turns_items() {
        val thread = msg(
            """{"id":"t1","turns":[{"id":"u1","status":"completed","items":[{"id":"m0","type":"userMessage","content":[{"type":"text","text":"hi"}]},{"id":"m1","type":"agentMessage","text":"hello"},{"id":"c1","type":"commandExecution","command":"ls","cwd":"/root/workspace","status":"completed","commandActions":[],"aggregatedOutput":"out","exitCode":0,"durationMs":3}],"error":null,"durationMs":100}],"preview":""}""",
        )

        val v = ThreadEventReducer.seedFromThread(thread)

        assertEquals("t1", v.threadId)
        assertNull(v.activeTurnId)
        val turn = v.turns.single()
        assertEquals("u1", turn.id)
        assertEquals("completed", turn.status)
        assertEquals(100L, turn.durationMs)
        assertNull(turn.error)
        assertEquals(3, turn.items.size)
        assertEquals(ChatItem.UserMessage("m0", "hi"), turn.items[0])
        assertEquals(ChatItem.AgentMessage("m1", "hello"), turn.items[1])
        val command = turn.items[2] as ChatItem.CommandExecution
        assertEquals("out", command.output)
        assertEquals(0, command.exitCode)
    }

    @Test
    fun context_compaction_shows_progress_until_completed() {
        val v0 = started()
        val v1 = ThreadEventReducer.apply(
            v0,
            msg("""{"method":"item/started","params":{"threadId":"t1","turnId":"u1","item":{"id":"c1","type":"contextCompaction"}}}"""),
        )
        val inProgress = v1.turns.single().items.single() as ChatItem.ContextCompaction
        assertFalse(inProgress.completed)
        assertFalse(inProgress.failed)

        val v2 = ThreadEventReducer.apply(
            v1,
            itemCompleted("u1", """{"id":"c1","type":"contextCompaction"}"""),
        )
        val completed = v2.turns.single().items.single() as ChatItem.ContextCompaction
        assertTrue(completed.completed)
        assertFalse(completed.failed)

        val v3 = ThreadEventReducer.apply(
            started(),
            msg("""{"method":"item/started","params":{"threadId":"t1","turnId":"u1","item":{"id":"c2","type":"contextCompaction"}}}"""),
        )
        val v4 = ThreadEventReducer.apply(
            v3,
            msg("""{"method":"turn/completed","params":{"threadId":"t1","turn":{"id":"u1","status":"failed","items":[{"id":"c2","type":"contextCompaction"}],"error":{"message":"boom"}}}}"""),
        )
        val failed = v4.turns.single().items.single() as ChatItem.ContextCompaction
        assertTrue(failed.completed)
        assertTrue(failed.failed)
    }
}
