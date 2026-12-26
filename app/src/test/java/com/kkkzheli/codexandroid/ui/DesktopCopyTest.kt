// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.protocol.ModelInfo
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.protocol.ThreadSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopCopyTest {
    private fun thread(
        id: String,
        cwd: String,
        updatedAt: Long,
        name: String? = null,
    ) = ThreadSummary(
        id = id,
        name = name,
        preview = "preview $id",
        cwd = cwd,
        model = null,
        updatedAt = updatedAt,
        createdAt = updatedAt,
        statusType = "idle",
    )

    @Test
    fun desktop_model_name_strips_gpt_prefix_and_hyphens() {
        assertEquals("6 Luna", desktopModelName("GPT-6-Luna"))
        assertEquals("5.6 Luna", desktopModelName("GPT-5.6-Luna"))
        assertEquals("4o Mini", desktopModelName("  GPT-4o-Mini  "))
        assertEquals("o3", desktopModelName("o3"))
        assertEquals("5", desktopModelName("gpt-5"))
    }

    @Test
    fun workspace_name_uses_last_path_segment() {
        assertEquals("workspace", workspaceName("/root/workspace"))
        assertEquals("workspace", workspaceName("/root/workspace/"))
        assertEquals("project", workspaceName("project"))
        assertEquals("默认项目", workspaceName(""))
        assertEquals("默认项目", workspaceName("/"))
    }

    @Test
    fun threads_group_by_project_newest_group_first_threads_newest_first() {
        val threads = listOf(
            thread("a", "/root/workspace", 100),
            thread("b", "/root/other", 300),
            thread("c", "/root/workspace", 200),
            thread("d", "", 50),
        )
        val groups = groupThreadsByProject(threads)
        assertEquals(listOf("other", "workspace", "默认项目"), groups.map { it.name })
        assertEquals(listOf("c", "a"), groups[1].threads.map { it.id })
        assertEquals("/root/other", groups[0].cwd)
    }

    @Test
    fun composer_placeholder_matches_desktop_copy() {
        assertEquals("和 Codex 一起工作", composerPlaceholder(hasThread = true))
        assertEquals("随心输入", composerPlaceholder(hasThread = false))
    }

    @Test
    fun effort_options_come_from_selected_model() {
        val model = ModelInfo(
            id = "gpt-6",
            model = "gpt-6",
            displayName = "GPT-6-Luna",
            isDefault = true,
            hidden = false,
            defaultReasoningEffort = "medium",
            supportedReasoningEfforts = listOf("low", "medium", "high"),
        )
        assertEquals(listOf("low", "medium", "high"), effortOptions(model))
        assertEquals(emptyList<String>(), effortOptions(null))
    }

    @Test
    fun effort_index_finds_current_level_or_minus_one() {
        val efforts = listOf("low", "medium", "high")
        assertEquals(1, effortIndex(efforts, "medium"))
        assertEquals(2, effortIndex(efforts, "HIGH"))
        assertEquals(-1, effortIndex(efforts, "max"))
        assertEquals(-1, effortIndex(efforts, null))
        assertEquals(-1, effortIndex(emptyList(), "medium"))
    }

    @Test
    fun access_mode_copy_matches_desktop_permission_menu() {
        assertEquals("请求批准", accessModeTitle(RunMode.MANUAL))
        assertEquals("帮我批准", accessModeTitle(RunMode.AUTO))
        assertEquals("完全访问权限", accessModeTitle(RunMode.FULL_ACCESS))
        assertEquals("编辑外部文件和使用互联网时始终询问", accessModeDescription(RunMode.MANUAL))
        assertEquals("仅对检测到的风险操作请求批准", accessModeDescription(RunMode.AUTO))
        assertEquals("可不受限制地访问互联网和你电脑上的任何文件", accessModeDescription(RunMode.FULL_ACCESS))
        assertFalse(accessModeIsWarning(RunMode.MANUAL))
        assertFalse(accessModeIsWarning(RunMode.AUTO))
        assertTrue(accessModeIsWarning(RunMode.FULL_ACCESS))
    }

    @Test
    fun model_picker_label_tracks_selected_model_and_never_says_custom() {
        val custom = ModelInfo(
            id = "custom:deepseek:deepseek-flash",
            model = "deepseek-flash",
            displayName = "deepseek-flash",
            isDefault = true,
            hidden = false,
            defaultReasoningEffort = "high",
            supportedReasoningEfforts = listOf("none", "low", "high", "max"),
            providerId = "deepseek",
        )
        assertEquals("deepseek-flash", modelPickerLabel(custom, "deepseek-flash"))
        val official = custom.copy(
            id = "gpt-6-luna",
            model = "gpt-6-luna",
            displayName = "GPT-6-Luna",
            providerId = null,
        )
        assertEquals("6 Luna", modelPickerLabel(official, "gpt-6-luna"))
        assertEquals("deepseek-flash", modelPickerLabel(null, "deepseek-flash"))
        assertEquals("未选择模型", modelPickerLabel(null, null))
        assertEquals("未选择模型", modelPickerLabel(null, "  "))
        assertFalse(modelPickerLabel(custom, "deepseek-flash") == "自定义")
    }
}
