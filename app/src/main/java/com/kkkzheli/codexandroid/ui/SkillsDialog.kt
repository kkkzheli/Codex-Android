// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.protocol.SkillInfo
import com.kkkzheli.codexandroid.ui.theme.CodexColors

@Composable
fun SkillsDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onInstall: (String) -> Unit,
    onUseTemplate: (String) -> Unit,
) {
    var repoInput by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = {
            Text(L10n.t("Codex 技能", "Codex 技能", "Codex skills"), fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = L10n.t(
                        "技能是可复用的指令与脚本包，在对话中用 \$技能名 调用。可以直接创建、从 GitHub 安装，或点击下方技能插入到输入框。",
                        "技能是可重用的指令與腳本包，在對話中用 \$技能名 呼叫。可以直接建立、從 GitHub 安裝，或點擊下方技能插入到輸入框。",
                        "Skills are reusable instruction and script bundles, invoked in chat with \$skill-name. Create one, install from GitHub, or tap a skill below to insert it.",
                    ),
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onUseTemplate("\$skill-creator ") }) {
                        Text(L10n.t("创建技能", "建立技能", "Create skill"), color = CodexColors.Accent)
                    }
                    TextButton(onClick = { onUseTemplate("\$skill-installer ") }) {
                        Text(L10n.t("用安装器安装", "用安裝器安裝", "Use skill installer"), color = CodexColors.Accent)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        placeholder = { Text("owner/repo 或 GitHub 链接", fontSize = 12.sp) },
                        singleLine = true,
                        colors = codexTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    TextButton(
                        onClick = { onInstall(repoInput.trim()) },
                        enabled = !state.skillsLoading && repoInput.isNotBlank(),
                    ) {
                        Text(L10n.t("安装", "安裝", "Install"), color = if (state.skillsLoading) CodexColors.TextMuted else CodexColors.Accent)
                    }
                }
                state.skillsMessage?.let {
                    Text(it, fontSize = 12.sp, color = CodexColors.AccentSoft, modifier = Modifier.padding(top = 4.dp))
                }
                state.skillsError?.let {
                    Text(it, fontSize = 12.sp, color = CodexColors.Danger, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = CodexColors.Divider)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = L10n.t("已发现技能（${state.skills.size}）", "已發現技能（${state.skills.size}）", "Skills found (${state.skills.size})"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.skillsLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = CodexColors.Accent)
                    }
                }
                Spacer(Modifier.height(4.dp))
                when {
                    state.skillsLoading && state.skills.isEmpty() -> {
                        Text(L10n.t("正在加载技能…", "正在載入技能…", "Loading skills…"), fontSize = 13.sp)
                    }
                    state.skills.isEmpty() -> {
                        Text(
                            L10n.t("尚未发现任何技能", "尚未發現任何技能", "No skills found yet"),
                            fontSize = 13.sp,
                        )
                    }
                    else -> state.skills.forEachIndexed { index, skill ->
                        if (index > 0) HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 4.dp))
                        SkillRow(skill = skill, onClick = { onUseTemplate("\$${skill.name} ") })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(L10n.t("关闭", "關閉", "Close"), color = CodexColors.AccentSoft)
            }
        },
        dismissButton = {
            TextButton(onClick = onRefresh, enabled = !state.skillsLoading) {
                Text(L10n.t("刷新", "重新整理", "Refresh"), color = CodexColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun SkillRow(skill: SkillInfo, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = skill.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = CodexColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            val scopeLabel = when (skill.scope.lowercase()) {
                "system" -> L10n.t("内置", "內建", "built-in")
                "user" -> L10n.t("用户", "使用者", "user")
                "repo" -> L10n.t("项目", "專案", "repo")
                "admin" -> L10n.t("管理员", "管理員", "admin")
                else -> skill.scope
            }
            if (scopeLabel.isNotBlank()) {
                Text(scopeLabel, fontSize = 11.sp, color = CodexColors.TextMuted)
            }
        }
        if (skill.description.isNotBlank()) {
            Text(
                text = skill.description,
                fontSize = 12.sp,
                color = CodexColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
