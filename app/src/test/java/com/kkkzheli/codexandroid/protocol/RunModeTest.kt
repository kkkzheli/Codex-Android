// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunModeTest {

    @Test
    fun from_stored_maps_known_keys_and_defaults_to_manual() {
        assertEquals(RunMode.MANUAL, RunMode.fromStored(null))
        assertEquals(RunMode.MANUAL, RunMode.fromStored("unknown"))
        assertEquals(RunMode.MANUAL, RunMode.fromStored("manual"))
        assertEquals(RunMode.AUTO, RunMode.fromStored("auto"))
        assertEquals(RunMode.FULL_ACCESS, RunMode.fromStored("full"))
    }

    @Test
    fun approval_policy_per_mode() {
        assertEquals("untrusted", RunMode.MANUAL.approvalPolicy)
        assertEquals("untrusted", RunMode.AUTO.approvalPolicy)
        assertEquals("never", RunMode.FULL_ACCESS.approvalPolicy)
    }

    @Test
    fun should_auto_approve_depends_on_mode() {
        assertFalse(RunMode.MANUAL.autoApproves)
        assertTrue(RunMode.AUTO.autoApproves)
        assertTrue(RunMode.FULL_ACCESS.autoApproves)
    }

    @Test
    fun auto_approval_result_maps_requests() {
        val raw = Json.parseToJsonElement(
            """{"id":1,"method":"item/commandExecution/requestApproval","params":{"itemId":"i","threadId":"t","turnId":"u","startedAtMs":1,"command":"ls"}}""",
        ).jsonObject
        val command = ApprovalRouter.parse(raw)!!
        assertEquals("""{"decision":"accept"}""", autoApprovalResult(command).toString())

        val fileChange = ApprovalRequest.FileChange(JsonPrimitive(2), "i", "t", "u", null, null)
        assertEquals("""{"decision":"accept"}""", autoApprovalResult(fileChange).toString())

        val permissions = ApprovalRequest.Permissions(
            requestId = JsonPrimitive(3),
            itemId = "i",
            threadId = "t",
            turnId = "u",
            permissions = Json.parseToJsonElement("""{"network":{"enabled":true}}""").jsonObject,
            reason = null,
        )
        assertEquals(
            """{"permissions":{"network":{"enabled":true}},"scope":"turn"}""",
            autoApprovalResult(permissions).toString(),
        )

        val userInput = ApprovalRequest.UserInput(JsonPrimitive(4), "i", "t", "u", emptyList())
        assertNull(autoApprovalResult(userInput))
    }
}
