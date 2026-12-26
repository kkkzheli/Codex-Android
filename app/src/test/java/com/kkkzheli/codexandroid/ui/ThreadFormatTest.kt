// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.protocol.ThreadSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadFormatTest {

    private fun summary(name: String?, preview: String = ""): ThreadSummary =
        ThreadSummary(
            id = "t1",
            name = name,
            preview = preview,
            cwd = "/root/workspace",
            model = "gpt-6-luna",
            updatedAt = 0,
            createdAt = 0,
            statusType = "idle",
        )

    @Test
    fun thread_title_prefers_name_then_first_preview_line() {
        assertEquals("修复登录", threadTitle(summary("修复登录", "预览文本")))
        assertEquals("帮我写一个排序算法", threadTitle(summary(null, "帮我写一个排序算法\n第二行内容")))
        assertEquals("帮我写一个排序算法", threadTitle(summary("   ", "帮我写一个排序算法")))
        assertEquals("未命名线程", threadTitle(summary(null, "   ")))
    }

    @Test
    fun thread_title_caps_very_long_preview() {
        val title = threadTitle(summary(null, "长".repeat(200)))
        assertEquals(60, title.length)
        assertTrue(title.endsWith("…"))
    }

    @Test
    fun relative_time_covers_ranges() {
        val base = 1_700_000_000L
        assertEquals("刚刚", relativeTime(base, base))
        assertEquals("刚刚", relativeTime(base, base + 59))
        assertEquals("刚刚", relativeTime(base, base - 30))
        assertEquals("1 分钟前", relativeTime(base, base + 60))
        assertEquals("59 分钟前", relativeTime(base, base + 59 * 60))
        assertEquals("1 小时前", relativeTime(base, base + 3600))
        assertEquals("23 小时前", relativeTime(base, base + 23 * 3600))
        assertEquals("昨天", relativeTime(base, base + 24 * 3600))
        assertEquals("3 天前", relativeTime(base, base + 3 * 24 * 3600))
        assertTrue(Regex("""\d{4}-\d{2}-\d{2}""").matches(relativeTime(base, base + 10 * 24 * 3600)))
    }
}
