package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.protocol.ApprovalChoice
import com.kkkzheli.codexandroid.protocol.ApprovalQuestion
import com.kkkzheli.codexandroid.protocol.ApprovalRequest
import com.kkkzheli.codexandroid.protocol.ApprovalRouter
import com.kkkzheli.codexandroid.protocol.ChatItem
import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.runtime.PendingApproval
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApprovalSheet(
    pending: PendingApproval,
    threadView: ThreadView?,
    onApprove: (JsonElement, JsonObject) -> Unit,
    onReject: (JsonElement, String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { /* approvals require an explicit choice */ },
        sheetState = sheetState,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (val request = pending.request) {
                is ApprovalRequest.CommandExecution -> CommandApproval(
                    request = request,
                    item = threadView?.findItem(request.itemId) as? ChatItem.CommandExecution,
                    onApprove = onApprove,
                )

                is ApprovalRequest.FileChange -> FileChangeApproval(
                    request = request,
                    item = threadView?.findItem(request.itemId) as? ChatItem.FileChange,
                    onApprove = onApprove,
                )

                is ApprovalRequest.Permissions -> PermissionsApproval(request, onApprove, onReject)
                is ApprovalRequest.UserInput -> UserInputApproval(request, onApprove, onReject)
            }
        }
    }
}

@Composable
private fun CommandApproval(
    request: ApprovalRequest.CommandExecution,
    item: ChatItem.CommandExecution?,
    onApprove: (JsonElement, JsonObject) -> Unit,
) {
    Title(stringResource(R.string.approval_command_title))
    request.reason?.takeIf { it.isNotBlank() }?.let { ReasonText(it) }
    (request.cwd ?: item?.cwd)?.takeIf { it.isNotBlank() }?.let { InfoText(stringResource(R.string.approval_cwd, it)) }
    val command = request.command?.takeIf { it.isNotBlank() } ?: item?.command?.takeIf { it.isNotBlank() }
    if (command != null) {
        CodeSurface(command)
    } else {
        Text(
            text = stringResource(R.string.approval_command_unknown),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Text(
        text = stringResource(R.string.approval_command_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(
        onClick = { onApprove(request.requestId, ApprovalRouter.commandDecision(ApprovalChoice.ACCEPT)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_allow_once))
    }
    OutlinedButton(
        onClick = { onApprove(request.requestId, ApprovalRouter.commandDecision(ApprovalChoice.ACCEPT_FOR_SESSION)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_allow_session))
    }
    OutlinedButton(
        onClick = { onApprove(request.requestId, ApprovalRouter.commandDecision(ApprovalChoice.DECLINE)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_decline), color = MaterialTheme.colorScheme.error)
    }
    TextButton(
        onClick = { onApprove(request.requestId, ApprovalRouter.commandDecision(ApprovalChoice.CANCEL)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_cancel))
    }
}

@Composable
private fun FileChangeApproval(
    request: ApprovalRequest.FileChange,
    item: ChatItem.FileChange?,
    onApprove: (JsonElement, JsonObject) -> Unit,
) {
    Title(stringResource(R.string.approval_file_title))
    Text(
        text = stringResource(R.string.approval_file_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    request.reason?.takeIf { it.isNotBlank() }?.let { ReasonText(it) }
    request.grantRoot?.takeIf { it.isNotBlank() }?.let { InfoText(stringResource(R.string.approval_grant_root, it)) }
    val changes = item?.changes.orEmpty()
    if (changes.isNotEmpty()) {
        Text(
            text = stringResource(R.string.approval_file_changes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        changes.forEach { change ->
            CodeSurface("${change.kind.ifBlank { "update" }} ${change.path}")
            if (change.diff.isNotBlank()) {
                val lines = change.diff.split("\n")
                val shown = lines.takeLast(MAX_PREVIEW_LINES)
                CodeSurface(shown.joinToString("\n"))
                if (lines.size > MAX_PREVIEW_LINES) {
                    InfoText(stringResource(R.string.session_command_truncated, MAX_PREVIEW_LINES))
                }
            }
        }
    }
    Button(
        onClick = { onApprove(request.requestId, ApprovalRouter.fileChangeDecision(ApprovalChoice.ACCEPT)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_allow_once))
    }
    OutlinedButton(
        onClick = { onApprove(request.requestId, ApprovalRouter.fileChangeDecision(ApprovalChoice.ACCEPT_FOR_SESSION)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_allow_session))
    }
    OutlinedButton(
        onClick = { onApprove(request.requestId, ApprovalRouter.fileChangeDecision(ApprovalChoice.DECLINE)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_decline), color = MaterialTheme.colorScheme.error)
    }
    TextButton(
        onClick = { onApprove(request.requestId, ApprovalRouter.fileChangeDecision(ApprovalChoice.CANCEL)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_cancel))
    }
}

@Composable
private fun PermissionsApproval(
    request: ApprovalRequest.Permissions,
    onApprove: (JsonElement, JsonObject) -> Unit,
    onReject: (JsonElement, String) -> Unit,
) {
    Title(stringResource(R.string.approval_permissions_title))
    Text(
        text = stringResource(R.string.approval_permissions_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    request.reason?.takeIf { it.isNotBlank() }?.let { ReasonText(it) }
    val pretty = remember(request.permissions) {
        Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), request.permissions)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text = pretty,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
    Button(
        onClick = { onApprove(request.requestId, ApprovalRouter.permissionsGrant(request.permissions)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_allow))
    }
    OutlinedButton(
        onClick = { onReject(request.requestId, "User declined permissions") },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_decline), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun UserInputApproval(
    request: ApprovalRequest.UserInput,
    onApprove: (JsonElement, JsonObject) -> Unit,
    onReject: (JsonElement, String) -> Unit,
) {
    var answers by remember(request.requestId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    Title(stringResource(R.string.approval_user_input_title))
    request.questions.forEach { question ->
        QuestionBlock(
            question = question,
            answer = answers[question.id].orEmpty(),
            onAnswer = { value -> answers = answers + (question.id to value) },
        )
    }
    val allAnswered = request.questions.all { question ->
        val answer = answers[question.id].orEmpty()
        if (question.options.isEmpty()) answer.isNotBlank() else answer.isNotEmpty()
    }
    Button(
        onClick = { onApprove(request.requestId, ApprovalRouter.userInputAnswers(answers)) },
        enabled = allAnswered,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_submit))
    }
    TextButton(
        onClick = { onReject(request.requestId, "User cancelled") },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.approval_cancel))
    }
}

@Composable
private fun QuestionBlock(
    question: ApprovalQuestion,
    answer: String,
    onAnswer: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = question.header,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = question.question, style = MaterialTheme.typography.bodyMedium)
        val optionLabels = question.options.map { it.first }.toSet()
        question.options.forEach { (label, description) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = answer == label, onClick = { onAnswer(label) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = answer == label, onClick = { onAnswer(label) })
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(text = label, style = MaterialTheme.typography.bodyMedium)
                    if (description.isNotBlank()) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (question.isOther || question.options.isEmpty()) {
            val text = if (optionLabels.isEmpty()) answer else answer.takeIf { it !in optionLabels }.orEmpty()
            OutlinedTextField(
                value = text,
                onValueChange = onAnswer,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.approval_other_placeholder)) },
                maxLines = 4,
            )
        }
    }
}

private const val MAX_PREVIEW_LINES = 80

@Composable
private fun CodeSurface(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text = text,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
}

private fun ThreadView.findItem(itemId: String): ChatItem? =
    turns.asSequence().flatMap { it.items.asSequence() }.firstOrNull { it.id == itemId }

@Composable
private fun Title(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun ReasonText(reason: String) {
    Text(
        text = stringResource(R.string.approval_reason, reason),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun InfoText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
