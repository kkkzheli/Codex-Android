// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonObject

enum class RunMode(val storageKey: String, val approvalPolicy: String, val autoApproves: Boolean) {
    MANUAL("manual", "untrusted", autoApproves = false),
    AUTO("auto", "untrusted", autoApproves = true),
    FULL_ACCESS("full", "never", autoApproves = true);

    companion object {
        fun fromStored(value: String?): RunMode = entries.firstOrNull { it.storageKey == value } ?: MANUAL
    }
}

fun autoApprovalResult(request: ApprovalRequest): JsonObject? = when (request) {
    is ApprovalRequest.CommandExecution -> ApprovalRouter.commandDecision(ApprovalChoice.ACCEPT)
    is ApprovalRequest.FileChange -> ApprovalRouter.fileChangeDecision(ApprovalChoice.ACCEPT)
    is ApprovalRequest.Permissions -> ApprovalRouter.permissionsGrant(request.permissions)
    is ApprovalRequest.UserInput -> null
}
