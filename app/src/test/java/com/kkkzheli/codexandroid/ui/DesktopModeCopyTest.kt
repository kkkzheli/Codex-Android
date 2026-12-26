// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.AppMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopModeCopyTest {
    @Test
    fun modeLabelsAndDescriptionsMatchDesktopDropdown() {
        assertEquals("ChatGPT", modeLabel(AppMode.CHATGPT))
        assertEquals("创建、学习和探索", modeDescription(AppMode.CHATGPT))
        assertEquals("Codex", modeLabel(AppMode.CODEX))
        assertEquals("构建、调试和发布", modeDescription(AppMode.CODEX))
    }

    @Test
    fun chatGptSidebarHasNoCodeReviewEntry() {
        val chat = sidebarNavFor(AppMode.CHATGPT)
        assertEquals(
            listOf(SidebarNav.NEW_CHAT, SidebarNav.LIBRARY, SidebarNav.PLUGINS, SidebarNav.FINANCE, SidebarNav.MORE),
            chat,
        )
        assertFalse(chat.contains(SidebarNav.CODE_REVIEW))
        val codex = sidebarNavFor(AppMode.CODEX)
        assertEquals(
            listOf(
                SidebarNav.NEW_CHAT,
                SidebarNav.LIBRARY,
                SidebarNav.CODE_REVIEW,
                SidebarNav.PLUGINS,
                SidebarNav.FINANCE,
                SidebarNav.MORE,
            ),
            codex,
        )
    }

    @Test
    fun chatGptChatCopyMatchesDesktop() {
        assertEquals("随时可以开始。", chatGptEmptyTitle())
        assertEquals("我们要做什么?", workEmptyTitle())
        assertEquals("询问 ChatGPT", chatGptPlaceholder())
        assertEquals("使用 ChatGPT 工作", workPlaceholder())
    }

    @Test
    fun chatGptModelLabels() {
        assertEquals("Auto", chatGptModelLabel("auto"))
        assertEquals("6", chatGptModelLabel("gpt-6"))
        assertEquals("6", chatGptModelLabel("GPT-6"))
        assertEquals("5.6", chatGptModelLabel("gpt-5.6-luna-wm"))
        assertEquals("auto", chatGptModelLabel("auto").lowercase())
    }

    @Test
    fun defaultConversationTitleIsLocalized() {
        assertEquals("新聊天", chatGptConversationTitle("New chat"))
        assertEquals("新聊天", chatGptConversationTitle("  "))
        assertEquals("示例对话标题", chatGptConversationTitle("示例对话标题"))
    }

    @Test
    fun workPlusMenuHasDesktopEntriesPlusInstalledPluginsOnly() {
        val labels = workAddMenuItems(plugins = listOf("Browser Use" to "Browse and automate websites")).map { it.first }
        assertTrue(labels.containsAll(listOf("文件和文件夹", "在项目中工作", "绘图", "目标", "计划模式", "Browser Use")))
        assertFalse(workAddMenuItems().map { it.first }.contains("Hugging Face"))
        assertFalse(workAddMenuItems().map { it.first }.contains("Canva"))
    }

    @Test
    fun installedPluginItemsFiltersToInstalledAndEnabled() {
        val items = installedPluginItems(
            listOf(
                com.kkkzheli.codexandroid.app.PluginEntry("a", "Browser Use", " Browse and automate websites ", true, true, "m"),
                com.kkkzheli.codexandroid.app.PluginEntry("b", "Canva", "x", false, true, "m"),
                com.kkkzheli.codexandroid.app.PluginEntry("c", "Disabled", "y", true, false, "m"),
            ),
        )
        assertEquals(listOf("Browser Use" to "Browse and automate websites"), items)
    }
}
