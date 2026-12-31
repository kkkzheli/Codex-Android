// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull

/** One Codex skill as reported by the engine's `skills/list` RPC. */
data class SkillInfo(
    val name: String,
    val description: String = "",
    val scope: String = "",
    val path: String = "",
    val enabled: Boolean = true,
)

object SkillParsing {
    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    /**
     * Parses `skills/list` result: `{ data: [ { cwd, skills: [ { name, description, path,
     * scope, enabled } ], errors: [...] } ] }`. Tolerates a flat `skills` array as well.
     */
    fun parse(result: JsonObject): List<SkillInfo> {
        val skills = mutableListOf<SkillInfo>()
        val data = result["data"] as? JsonArray
        if (data != null) {
            for (entry in data) {
                val obj = entry as? JsonObject ?: continue
                val list = (obj["skills"] as? JsonArray) ?: (obj["items"] as? JsonArray) ?: continue
                skills += list.mapNotNull { parseSkill(it as? JsonObject ?: return@mapNotNull null) }
            }
        }
        if (skills.isEmpty()) {
            val flat = (result["skills"] as? JsonArray) ?: (result["data"] as? JsonArray) ?: JsonArray(emptyList())
            skills += flat.mapNotNull { parseSkill(it as? JsonObject ?: return@mapNotNull null) }
        }
        return skills.distinctBy { it.name }.sortedWith(compareBy({ scopeRank(it.scope) }, { it.name.lowercase() }))
    }

    private fun parseSkill(obj: JsonObject): SkillInfo? {
        val name = obj.str("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return SkillInfo(
            name = name,
            description = obj.str("description")?.trim().orEmpty(),
            scope = obj.str("scope")?.trim().orEmpty(),
            path = obj.str("path")?.trim().orEmpty(),
            enabled = obj.bool("enabled") ?: true,
        )
    }

    private fun scopeRank(scope: String): Int = when (scope.lowercase()) {
        "repo" -> 0
        "user" -> 1
        "system" -> 2
        "admin" -> 3
        else -> 4
    }
}
