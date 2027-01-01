// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Wire payload for app-server `collaborationMode` (native default / plan modes). */
data class CollaborationModePayload(
    val mode: String,
    val model: String,
    val reasoningEffort: String? = null,
    val developerInstructions: String? = null,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("mode", mode)
        put(
            "settings",
            buildJsonObject {
                put("model", model)
                put("reasoning_effort", reasoningEffort?.let { JsonPrimitive(it) } ?: JsonNull)
                put("developer_instructions", developerInstructions?.let { JsonPrimitive(it) } ?: JsonNull)
            },
        )
    }

    companion object {
        fun plan(model: String, reasoningEffort: String? = null): CollaborationModePayload =
            CollaborationModePayload("plan", model, reasoningEffort)

        fun default(model: String, reasoningEffort: String? = null): CollaborationModePayload =
            CollaborationModePayload("default", model, reasoningEffort)
    }
}

/** True when a `thread/resume` response reports the thread's active mode as plan. */
fun planModeFromResume(response: JsonObject): Boolean =
    ((response["collaborationMode"] as? JsonObject)?.get("mode") as? JsonPrimitive)?.contentOrNull == "plan"

/** Reads the active plan-mode flag from a `thread/settings/updated` notification, or null if absent. */
fun planModeFromThreadSettingsNotification(params: JsonObject): Boolean? {
    val mode = (((params["threadSettings"] as? JsonObject)?.get("collaborationMode") as? JsonObject)?.get("mode") as? JsonPrimitive)
        ?.contentOrNull
        ?: return null
    return mode == "plan"
}
