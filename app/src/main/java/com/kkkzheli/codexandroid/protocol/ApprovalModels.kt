// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class ApprovalChoice { ACCEPT, ACCEPT_FOR_SESSION, DECLINE, CANCEL }

data class ApprovalQuestion(
    val id: String,
    val header: String,
    val question: String,
    val options: List<Pair<String, String>>,
    val isOther: Boolean,
)

sealed interface ApprovalRequest {
    val requestId: JsonElement
    val method: String
    val itemId: String
    val threadId: String
    val turnId: String

    data class CommandExecution(
        override val requestId: JsonElement,
        override val itemId: String,
        override val threadId: String,
        override val turnId: String,
        val command: String?,
        val cwd: String?,
        val reason: String?,
    ) : ApprovalRequest {
        override val method: String get() = METHOD_COMMAND
    }

    data class FileChange(
        override val requestId: JsonElement,
        override val itemId: String,
        override val threadId: String,
        override val turnId: String,
        val reason: String?,
        val grantRoot: String?,
    ) : ApprovalRequest {
        override val method: String get() = METHOD_FILE_CHANGE
    }

    data class Permissions(
        override val requestId: JsonElement,
        override val itemId: String,
        override val threadId: String,
        override val turnId: String,
        val permissions: JsonObject,
        val reason: String?,
    ) : ApprovalRequest {
        override val method: String get() = METHOD_PERMISSIONS
    }

    data class UserInput(
        override val requestId: JsonElement,
        override val itemId: String,
        override val threadId: String,
        override val turnId: String,
        val questions: List<ApprovalQuestion>,
    ) : ApprovalRequest {
        override val method: String get() = METHOD_USER_INPUT
    }

    companion object {
        const val METHOD_COMMAND = "item/commandExecution/requestApproval"
        const val METHOD_FILE_CHANGE = "item/fileChange/requestApproval"
        const val METHOD_PERMISSIONS = "item/permissions/requestApproval"
        const val METHOD_USER_INPUT = "item/tool/requestUserInput"
    }
}

object ApprovalRouter {

    fun parse(serverRequest: JsonObject): ApprovalRequest? {
        val method = serverRequest.string("method") ?: return null
        if (method !in APPROVAL_METHODS) return null
        val requestId = serverRequest["id"] ?: return null
        val params = serverRequest["params"] as? JsonObject
            ?: throw IllegalArgumentException("$method: missing params")
        val itemId = params.requireString("itemId", method)
        val threadId = params.requireString("threadId", method)
        val turnId = params.requireString("turnId", method)
        return when (method) {
            ApprovalRequest.METHOD_COMMAND -> ApprovalRequest.CommandExecution(
                requestId = requestId,
                itemId = itemId,
                threadId = threadId,
                turnId = turnId,
                command = params.string("command"),
                cwd = params.string("cwd"),
                reason = params.string("reason"),
            )

            ApprovalRequest.METHOD_FILE_CHANGE -> ApprovalRequest.FileChange(
                requestId = requestId,
                itemId = itemId,
                threadId = threadId,
                turnId = turnId,
                reason = params.string("reason"),
                grantRoot = params.string("grantRoot"),
            )

            ApprovalRequest.METHOD_PERMISSIONS -> ApprovalRequest.Permissions(
                requestId = requestId,
                itemId = itemId,
                threadId = threadId,
                turnId = turnId,
                permissions = params["permissions"] as? JsonObject
                    ?: throw IllegalArgumentException("$method: missing permissions"),
                reason = params.string("reason"),
            )

            else -> {
                val questions = params["questions"] as? JsonArray
                    ?: throw IllegalArgumentException("$method: missing questions")
                ApprovalRequest.UserInput(
                    requestId = requestId,
                    itemId = itemId,
                    threadId = threadId,
                    turnId = turnId,
                    questions = questions.map { element ->
                        val obj = element as? JsonObject
                            ?: throw IllegalArgumentException("$method: question is not an object")
                        questionFrom(obj)
                    },
                )
            }
        }
    }

    fun questionFrom(json: JsonObject): ApprovalQuestion {
        val id = json.requireString("id", "question")
        val header = json.requireString("header", "question")
        val question = json.requireString("question", "question")
        val options = (json["options"] as? JsonArray).orEmpty().map { element ->
            val obj = element as? JsonObject
                ?: throw IllegalArgumentException("question $id: option is not an object")
            obj.requireString("label", "option") to (obj.string("description") ?: "")
        }
        return ApprovalQuestion(
            id = id,
            header = header,
            question = question,
            options = options,
            isOther = json.bool("isOther") ?: false,
        )
    }

    fun commandDecision(choice: ApprovalChoice): JsonObject =
        buildJsonObject { put("decision", choice.wireValue()) }

    fun fileChangeDecision(choice: ApprovalChoice): JsonObject =
        buildJsonObject { put("decision", choice.wireValue()) }

    fun permissionsGrant(permissions: JsonObject): JsonObject = buildJsonObject {
        put("permissions", permissions)
        put("scope", "turn")
    }

    fun userInputAnswers(answers: Map<String, String>): JsonObject = buildJsonObject {
        put(
            "answers",
            buildJsonObject {
                for ((questionId, text) in answers) {
                    put(
                        questionId,
                        buildJsonObject {
                            put("answers", buildJsonArray { add(JsonPrimitive(text)) })
                        },
                    )
                }
            },
        )
    }

    private fun ApprovalChoice.wireValue(): String = when (this) {
        ApprovalChoice.ACCEPT -> "accept"
        ApprovalChoice.ACCEPT_FOR_SESSION -> "acceptForSession"
        ApprovalChoice.DECLINE -> "decline"
        ApprovalChoice.CANCEL -> "cancel"
    }

    private fun JsonObject.requireString(key: String, context: String): String =
        string(key) ?: throw IllegalArgumentException("$context: missing $key")

    private val APPROVAL_METHODS = setOf(
        ApprovalRequest.METHOD_COMMAND,
        ApprovalRequest.METHOD_FILE_CHANGE,
        ApprovalRequest.METHOD_PERMISSIONS,
        ApprovalRequest.METHOD_USER_INPUT,
    )
}
