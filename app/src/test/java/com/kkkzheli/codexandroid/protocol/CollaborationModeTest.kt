// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollaborationModeTest {
    @Test
    fun plan_mode_from_resume_reads_nested_mode() {
        val plan = Json.parseToJsonElement(
            """{"collaborationMode":{"mode":"plan","settings":{"model":"gpt-5","reasoning_effort":null,"developer_instructions":null}}}""",
        ).jsonObject
        assertTrue(planModeFromResume(plan))

        val default = Json.parseToJsonElement(
            """{"collaborationMode":{"mode":"default","settings":{"model":"gpt-5","reasoning_effort":null,"developer_instructions":null}}}""",
        ).jsonObject
        assertFalse(planModeFromResume(default))
        assertFalse(planModeFromResume(Json.parseToJsonElement("{}").jsonObject))
    }

    @Test
    fun plan_mode_from_thread_settings_notification_reads_settings() {
        val plan = Json.parseToJsonElement(
            """{"threadId":"thr_1","threadSettings":{"collaborationMode":{"mode":"plan","settings":{"model":"gpt-5","reasoning_effort":null,"developer_instructions":null}}}}""",
        ).jsonObject
        assertEquals(true, planModeFromThreadSettingsNotification(plan))

        val default = Json.parseToJsonElement(
            """{"threadId":"thr_1","threadSettings":{"collaborationMode":{"mode":"default","settings":{"model":"gpt-5","reasoning_effort":null,"developer_instructions":null}}}}""",
        ).jsonObject
        assertEquals(false, planModeFromThreadSettingsNotification(default))
        assertEquals(null, planModeFromThreadSettingsNotification(Json.parseToJsonElement("{}").jsonObject))
    }

    @Test
    fun collaboration_mode_payload_serializes_wire_field_names() {
        val json = CollaborationModePayload("plan", "gpt-5", "medium").toJson()
        assertEquals("plan", json["mode"].toString().trim('"'))
        val settings = json["settings"]!!.jsonObject
        assertEquals("gpt-5", settings["model"].toString().trim('"'))
        assertEquals("medium", settings["reasoning_effort"].toString().trim('"'))
        assertEquals("null", settings["developer_instructions"].toString())
    }
}
