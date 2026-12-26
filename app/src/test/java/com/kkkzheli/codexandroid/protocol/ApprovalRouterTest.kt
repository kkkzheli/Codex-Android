// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalRouterTest {

    private fun req(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    @Test
    fun parses_command_execution_request() {
        val raw = req(
            """{"id":7,"method":"item/commandExecution/requestApproval","params":{"itemId":"i1","threadId":"th1","turnId":"tu1","startedAtMs":1,"command":"ls -la","cwd":"/root/workspace","reason":"list files","commandActions":[]}}""",
        )

        val parsed = ApprovalRouter.parse(raw) as ApprovalRequest.CommandExecution

        assertEquals(raw["id"], parsed.requestId)
        assertEquals("item/commandExecution/requestApproval", parsed.method)
        assertEquals("i1", parsed.itemId)
        assertEquals("th1", parsed.threadId)
        assertEquals("tu1", parsed.turnId)
        assertEquals("ls -la", parsed.command)
        assertEquals("/root/workspace", parsed.cwd)
        assertEquals("list files", parsed.reason)
    }

    @Test
    fun parses_file_change_request() {
        val raw = req(
            """{"id":8,"method":"item/fileChange/requestApproval","params":{"itemId":"i2","threadId":"th1","turnId":"tu1","startedAtMs":2,"reason":"write notes","grantRoot":"/root/workspace"}}""",
        )

        val parsed = ApprovalRouter.parse(raw) as ApprovalRequest.FileChange

        assertEquals("i2", parsed.itemId)
        assertEquals("th1", parsed.threadId)
        assertEquals("tu1", parsed.turnId)
        assertEquals("write notes", parsed.reason)
        assertEquals("/root/workspace", parsed.grantRoot)

        val minimal = ApprovalRouter.parse(
            req("""{"id":9,"method":"item/fileChange/requestApproval","params":{"itemId":"i3","threadId":"th1","turnId":"tu1","startedAtMs":3}}"""),
        ) as ApprovalRequest.FileChange
        assertNull(minimal.reason)
        assertNull(minimal.grantRoot)
    }

    @Test
    fun parses_permissions_request_keeps_raw_permissions() {
        val raw = req(
            """{"id":10,"method":"item/permissions/requestApproval","params":{"itemId":"i4","threadId":"th1","turnId":"tu1","startedAtMs":4,"cwd":"/root/workspace","reason":"network","permissions":{"network":{"enabled":true},"fileSystem":{"read":["/root/workspace"],"write":null,"entries":null,"globScanMaxDepth":null}}}}""",
        )

        val parsed = ApprovalRouter.parse(raw) as ApprovalRequest.Permissions

        assertEquals("i4", parsed.itemId)
        assertEquals("th1", parsed.threadId)
        assertEquals("tu1", parsed.turnId)
        assertEquals("network", parsed.reason)
        val expected = req("""{"network":{"enabled":true},"fileSystem":{"read":["/root/workspace"],"write":null,"entries":null,"globScanMaxDepth":null}}""")
        assertEquals(expected, parsed.permissions)
    }

    @Test
    fun parses_user_input_questions_with_options() {
        val raw = req(
            """{"id":11,"method":"item/tool/requestUserInput","params":{"itemId":"i5","threadId":"th1","turnId":"tu1","isBlocking":true,"questions":[{"id":"q1","header":"语言","question":"用哪种语言？","isOther":true,"isSecret":false,"options":[{"label":"Kotlin","description":"推荐"},{"label":"Java","description":"传统"}]},{"id":"q2","header":"备注","question":"还有什么？","isOther":false,"isSecret":false,"options":null}]}}""",
        )

        val parsed = ApprovalRouter.parse(raw) as ApprovalRequest.UserInput

        assertEquals("i5", parsed.itemId)
        assertEquals(
            listOf(
                ApprovalQuestion("q1", "语言", "用哪种语言？", listOf("Kotlin" to "推荐", "Java" to "传统"), true),
                ApprovalQuestion("q2", "备注", "还有什么？", emptyList(), false),
            ),
            parsed.questions,
        )
    }

    @Test
    fun returns_null_for_non_approval_server_request() {
        val nonApproval = listOf(
            """{"id":1,"method":"item/tool/call","params":{"tool":"x"}}""",
            """{"id":2,"method":"mcpServer/elicitation/request","params":{}}""",
            """{"id":3,"method":"account/chatgptAuthTokens/refresh","params":{}}""",
            """{"id":4,"method":"unknown/method","params":{}}""",
        )
        for (json in nonApproval) {
            assertNull(ApprovalRouter.parse(req(json)))
        }
        assertNull(
            ApprovalRouter.parse(
                req("""{"method":"item/commandExecution/requestApproval","params":{"itemId":"i1","threadId":"th1","turnId":"tu1","startedAtMs":1}}"""),
            ),
        )
    }

    @Test
    fun command_and_file_decisions_match_schema_strings() {
        assertEquals("""{"decision":"accept"}""", ApprovalRouter.commandDecision(ApprovalChoice.ACCEPT).toString())
        assertEquals(
            """{"decision":"acceptForSession"}""",
            ApprovalRouter.commandDecision(ApprovalChoice.ACCEPT_FOR_SESSION).toString(),
        )
        assertEquals("""{"decision":"decline"}""", ApprovalRouter.commandDecision(ApprovalChoice.DECLINE).toString())
        assertEquals("""{"decision":"cancel"}""", ApprovalRouter.commandDecision(ApprovalChoice.CANCEL).toString())

        assertEquals("""{"decision":"accept"}""", ApprovalRouter.fileChangeDecision(ApprovalChoice.ACCEPT).toString())
        assertEquals(
            """{"decision":"acceptForSession"}""",
            ApprovalRouter.fileChangeDecision(ApprovalChoice.ACCEPT_FOR_SESSION).toString(),
        )
        assertEquals("""{"decision":"decline"}""", ApprovalRouter.fileChangeDecision(ApprovalChoice.DECLINE).toString())
        assertEquals("""{"decision":"cancel"}""", ApprovalRouter.fileChangeDecision(ApprovalChoice.CANCEL).toString())
    }

    @Test
    fun permissions_grant_echoes_requested_permissions_with_turn_scope() {
        val permissions = req("""{"network":{"enabled":true}}""")

        val grant = ApprovalRouter.permissionsGrant(permissions)

        assertEquals("""{"permissions":{"network":{"enabled":true}},"scope":"turn"}""", grant.toString())
    }

    @Test
    fun user_input_answers_map_question_ids_to_answer_arrays() {
        val answers = ApprovalRouter.userInputAnswers(linkedMapOf("q1" to "Kotlin", "q2" to "notes"))

        assertEquals(
            """{"answers":{"q1":{"answers":["Kotlin"]},"q2":{"answers":["notes"]}}}""",
            answers.toString(),
        )
    }

    @Test
    fun missing_required_fields_throw() {
        val badInputs = listOf(
            """{"id":1,"method":"item/commandExecution/requestApproval","params":{"threadId":"th1","turnId":"tu1","startedAtMs":1}}""",
            """{"id":2,"method":"item/fileChange/requestApproval","params":{"itemId":"i1","turnId":"tu1","startedAtMs":1}}""",
            """{"id":3,"method":"item/permissions/requestApproval","params":{"itemId":"i1","threadId":"th1","turnId":"tu1","startedAtMs":1}}""",
            """{"id":4,"method":"item/tool/requestUserInput","params":{"itemId":"i1","threadId":"th1","turnId":"tu1","isBlocking":true}}""",
            """{"id":5,"method":"item/tool/requestUserInput","params":{"itemId":"i1","threadId":"th1","turnId":"tu1","isBlocking":true,"questions":[{"header":"h","question":"q"}]}}""",
        )
        for (json in badInputs) {
            val failure = runCatching { ApprovalRouter.parse(req(json)) }.exceptionOrNull()
            assertTrue("expected IllegalArgumentException for $json, got $failure", failure is IllegalArgumentException)
        }
    }

    @Test
    fun question_from_parses_single_question() {
        val question = ApprovalRouter.questionFrom(
            req("""{"id":"q9","header":"H","question":"Q?"}"""),
        )
        assertEquals(ApprovalQuestion("q9", "H", "Q?", emptyList(), false), question)
    }

    @Test
    fun parse_tolerates_null_optional_fields() {
        val parsed = ApprovalRouter.parse(
            req(
                """{"id":"req-1","method":"item/commandExecution/requestApproval","params":{"itemId":"i1","threadId":"th1","turnId":"tu1","startedAtMs":1,"command":null,"cwd":null,"reason":null}}""",
            ),
        ) as ApprovalRequest.CommandExecution
        assertNull(parsed.command)
        assertNull(parsed.cwd)
        assertNull(parsed.reason)
    }
}
