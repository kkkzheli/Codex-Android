// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopParserTest {

    @Test
    fun `explicit interval with unit suffix`() {
        assertEquals(
            LoopAction.Start(300_000L, "检查构建状态"),
            LoopParser.parse("5m 检查构建状态"),
        )
        assertEquals(
            LoopAction.Start(30_000L, "ping"),
            LoopParser.parse("30s ping"),
        )
        assertEquals(
            LoopAction.Start(3_600_000L, "总结进度"),
            LoopParser.parse("1h 总结进度"),
        )
    }

    @Test
    fun `english and chinese interval phrases`() {
        assertEquals(
            LoopAction.Start(600_000L, "/status"),
            LoopParser.parse("every 10 minutes /status"),
        )
        assertEquals(
            LoopAction.Start(120_000L, "检查部署"),
            LoopParser.parse("每2分钟 检查部署"),
        )
        assertEquals(
            LoopAction.Start(45_000L, "检查部署"),
            LoopParser.parse("每隔45秒 检查部署"),
        )
    }

    @Test
    fun `prompt without interval uses default ten minutes`() {
        assertEquals(
            LoopAction.Start(LoopParser.DEFAULT_INTERVAL_MS, "盯着日志"),
            LoopParser.parse("盯着日志"),
        )
    }

    @Test
    fun `stop and status keywords`() {
        assertEquals(LoopAction.Stop, LoopParser.parse("stop"))
        assertEquals(LoopAction.Stop, LoopParser.parse("停止"))
        assertEquals(LoopAction.Stop, LoopParser.parse("off"))
        assertEquals(LoopAction.Status, LoopParser.parse("status"))
        assertEquals(LoopAction.Status, LoopParser.parse("状态"))
        assertEquals(LoopAction.Status, LoopParser.parse(""))
    }

    @Test
    fun `interval only is invalid and intervals clamp`() {
        assertEquals(LoopAction.Invalid, LoopParser.parse("5m"))
        val tooSmall = LoopParser.parse("1s ping") as LoopAction.Start
        assertEquals(LoopParser.MIN_INTERVAL_MS, tooSmall.intervalMs)
        val huge = LoopParser.parse("99h ping") as LoopAction.Start
        assertEquals(LoopParser.MAX_INTERVAL_MS, huge.intervalMs)
    }

    @Test
    fun `formatting helpers`() {
        assertTrue(LoopParser.formatInterval(300_000L).contains("5"))
        assertEquals("10s", LoopParser.formatInterval(10_000L))
        assertEquals("5m", LoopParser.formatInterval(300_000L))
        assertEquals("2h", LoopParser.formatInterval(7_200_000L))
    }
}
