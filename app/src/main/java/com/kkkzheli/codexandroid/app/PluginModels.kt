// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class PluginEntry(
    val id: String,
    val name: String,
    val description: String,
    val installed: Boolean,
    val enabled: Boolean,
    val marketplace: String,
    val logoUrl: String? = null,
    val developer: String? = null,
)

sealed interface CodeReviewTarget {
    data object UncommittedChanges : CodeReviewTarget
    data class BaseBranch(val branch: String) : CodeReviewTarget
    data class Commit(val sha: String, val title: String? = null) : CodeReviewTarget
    data class Custom(val instructions: String) : CodeReviewTarget

    fun toJson(): JsonObject = when (this) {
        UncommittedChanges -> kotlinx.serialization.json.buildJsonObject {
            put("type", JsonPrimitive("uncommittedChanges"))
        }

        is BaseBranch -> kotlinx.serialization.json.buildJsonObject {
            put("type", JsonPrimitive("baseBranch"))
            put("branch", JsonPrimitive(branch))
        }

        is Commit -> kotlinx.serialization.json.buildJsonObject {
            put("type", JsonPrimitive("commit"))
            put("sha", JsonPrimitive(sha))
            if (!title.isNullOrBlank()) put("title", JsonPrimitive(title))
        }

        is Custom -> kotlinx.serialization.json.buildJsonObject {
            put("type", JsonPrimitive("custom"))
            put("instructions", JsonPrimitive(instructions))
        }
    }
}

object PluginParsing {
    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.bool(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() == true

    /** Parses the `plugin/list` result into flat entries across all marketplaces. */
    fun parseList(result: JsonObject): List<PluginEntry> {
        val marketplaces = result["marketplaces"] as? JsonArray ?: return emptyList()
        val out = ArrayList<PluginEntry>()
        for (marketEl in marketplaces) {
            val market = marketEl as? JsonObject ?: continue
            val marketName = market.str("name").orEmpty()
            val plugins = market["plugins"] as? JsonArray ?: continue
            for (pluginEl in plugins) {
                val plugin = pluginEl as? JsonObject ?: continue
                val id = plugin.str("id") ?: continue
                val iface = plugin["interface"] as? JsonObject
                val name = iface?.str("displayName")?.takeIf { it.isNotBlank() }
                    ?: plugin.str("name")
                    ?: id
                val description = iface?.str("shortDescription")?.takeIf { it.isNotBlank() }
                    ?: iface?.str("longDescription").orEmpty()
                    ?: plugin.str("description").orEmpty()
                out.add(
                    PluginEntry(
                        id = id,
                        name = name,
                        description = plugin.str("description") ?: description,
                        installed = plugin.bool("installed"),
                        enabled = plugin.bool("enabled"),
                        marketplace = marketName,
                        logoUrl = iface?.str("logoUrl")?.takeIf { it.isNotBlank() }
                            ?: iface?.str("composerIconUrl")?.takeIf { it.isNotBlank() },
                        developer = iface?.str("developerName")?.takeIf { it.isNotBlank() },
                    ),
                )
            }
        }
        return out
    }
}
