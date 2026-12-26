// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.chatgpt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGptSseTest {
    @Test
    fun assistantDeltaCarriesTextIdsAndStatus() {
        val event = ChatGptParsing.parseSsePayload(
            """{"message":{"id":"m1","author":{"role":"assistant"},"content":{"content_type":"text","parts":["你好"]},"status":"in_progress","recipient":"all"},"conversation_id":"c1","error":null}""",
        )
        assertEquals(ChatGptStreamEvent.MessageDelta("你好", "m1", "c1", done = false), event)
    }

    @Test
    fun finishedAssistantMessageIsDone() {
        val event = ChatGptParsing.parseSsePayload(
            """{"message":{"id":"m2","author":{"role":"assistant"},"content":{"content_type":"text","parts":["你好！"]},"status":"finished_successfully","recipient":"all"},"conversation_id":"c1","error":null}""",
        )
        assertEquals(ChatGptStreamEvent.MessageDelta("你好！", "m2", "c1", done = true), event)
    }

    @Test
    fun userEchoAndToolTrafficAreIgnored() {
        val userEcho = """{"message":{"id":"u1","author":{"role":"user"},"content":{"content_type":"text","parts":["hi"]},"status":"finished_successfully"},"conversation_id":"c1"}"""
        assertEquals(ChatGptStreamEvent.Ignore, ChatGptParsing.parseSsePayload(userEcho))
        val toolCall = """{"message":{"id":"t1","author":{"role":"assistant"},"content":{"content_type":"code","text":"print(1)","parts":["print(1)"]},"recipient":"python","status":"finished_successfully"},"conversation_id":"c1"}"""
        assertEquals(ChatGptStreamEvent.Ignore, ChatGptParsing.parseSsePayload(toolCall))
        val emptyInProgress = """{"message":{"id":"m1","author":{"role":"assistant"},"content":{"content_type":"text","parts":[]},"status":"in_progress","recipient":"all"},"conversation_id":"c1"}"""
        assertEquals(ChatGptStreamEvent.Ignore, ChatGptParsing.parseSsePayload(emptyInProgress))
    }

    @Test
    fun doneMarkerAndErrors() {
        assertEquals(ChatGptStreamEvent.Done, ChatGptParsing.parseSsePayload("[DONE]"))
        val error = ChatGptParsing.parseSsePayload("""{"detail":"Unusual activity has been detected"}""")
        assertTrue(error is ChatGptStreamEvent.Error)
        val errorObj = ChatGptParsing.parseSsePayload("""{"error":{"message":"rate limited","code":"rate_limit"}}""")
        assertEquals(ChatGptStreamEvent.Error("rate limited"), errorObj)
        assertEquals(ChatGptStreamEvent.Ignore, ChatGptParsing.parseSsePayload("not json"))
    }

    @Test
    fun multilineSseDataLinesAreJoined() {
        val raw = listOf(
            """data: {"message":{"id":"m1","author":{"role":"assistant"},""",
            """data: "content":{"content_type":"text","parts":["Hi"]},"status":"finished_successfully","recipient":"all"},"conversation_id":"c1"}""",
            "",
            "data: [DONE]",
            "",
            ": keep-alive",
            "",
        )
        val events = ChatGptParsing.parseSseLines(raw.asSequence())
        assertEquals(2, events.size)
        assertEquals(ChatGptStreamEvent.MessageDelta("Hi", "m1", "c1", done = true), events[0])
        assertEquals(ChatGptStreamEvent.Done, events[1])
    }
}
