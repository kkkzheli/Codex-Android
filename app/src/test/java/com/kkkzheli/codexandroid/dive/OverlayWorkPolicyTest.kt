// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayWorkPolicyTest {
    @Test
    fun only_structural_events_refresh_the_overlay_summary() {
        assertTrue(OverlayWorkPolicy.isOverlayEvent("turn/started"))
        assertTrue(OverlayWorkPolicy.isOverlayEvent("turn/completed"))
        assertTrue(OverlayWorkPolicy.isOverlayEvent("item/started"))
        assertTrue(OverlayWorkPolicy.isOverlayEvent("item/completed"))
        assertTrue(OverlayWorkPolicy.isOverlayEvent("turn/plan/updated"))
        assertFalse(OverlayWorkPolicy.isOverlayEvent("item/agentMessage/delta"))
        assertFalse(OverlayWorkPolicy.isOverlayEvent("item/reasoning/summaryTextDelta"))
        assertFalse(OverlayWorkPolicy.isOverlayEvent("item/reasoning/textDelta"))
        assertFalse(OverlayWorkPolicy.isOverlayEvent("item/mcpToolCall/progress"))
        assertFalse(OverlayWorkPolicy.isOverlayEvent("item/commandExecution/outputDelta"))
        assertFalse(OverlayWorkPolicy.isOverlayEvent("thread/tokenUsage/updated"))
        assertFalse(OverlayWorkPolicy.isOverlayEvent(null))
    }

    @Test
    fun listener_polling_tools_do_not_override_the_visible_goal() {
        assertTrue(OverlayWorkPolicy.isListenerTool("kzldive", "next_event"))
        assertTrue(OverlayWorkPolicy.isListenerTool("kzldive", "stop_session"))
        assertFalse(OverlayWorkPolicy.isListenerTool("kzldive", "start_session"))
        assertFalse(OverlayWorkPolicy.isListenerTool("kzlphoneuse", "tap"))
        assertFalse(OverlayWorkPolicy.isListenerTool("other", "next_event"))
    }

    @Test
    fun mcp_tools_map_to_coarse_task_stages() {
        assertEquals(OverlayTaskStage.LISTENING, OverlayWorkPolicy.stageForMcp("kzldive", "next_event"))
        assertEquals(OverlayTaskStage.STARTING, OverlayWorkPolicy.stageForMcp("kzldive", "start_session"))
        assertEquals(OverlayTaskStage.READING_SCREEN, OverlayWorkPolicy.stageForMcp("kzlphoneuse", "read_screen"))
        assertEquals(OverlayTaskStage.OPERATING_PHONE, OverlayWorkPolicy.stageForMcp("kzlphoneuse", "tap"))
        assertEquals(OverlayTaskStage.OPERATING_PHONE, OverlayWorkPolicy.stageForMcp("kzlphoneuse", "swipe"))
        assertEquals(OverlayTaskStage.TYPING, OverlayWorkPolicy.stageForMcp("kzlphoneuse", "type_text"))
        assertEquals(OverlayTaskStage.OPENING_APP, OverlayWorkPolicy.stageForMcp("kzlphoneuse", "open_app"))
        assertEquals(OverlayTaskStage.OPENING_APP, OverlayWorkPolicy.stageForMcp("kzlphoneuse", "open_url"))
        assertEquals(OverlayTaskStage.CHECKING_ACCESSIBILITY, OverlayWorkPolicy.stageForMcp("kzlphoneuse", "accessibility_status"))
        assertEquals(OverlayTaskStage.GENERATING_IMAGE, OverlayWorkPolicy.stageForMcp("kzlphoneuse", "generate_image"))
        assertEquals(OverlayTaskStage.RUNNING_TOOL, OverlayWorkPolicy.stageForMcp("github", "search"))
    }

    @Test
    fun goal_extraction_unwraps_phone_prompts_and_skips_listener_boilerplate() {
        assertEquals(
            "打开设置",
            OverlayWorkPolicy.extractGoal("请使用 kzlphoneuse 手机操控 MCP 完成：打开设置（先调用 accessibility_status 检查无障碍；如未开启请调用 open_accessibility_settings 引导我授权）"),
        )
        assertEquals(
            "open settings",
            OverlayWorkPolicy.extractGoal("Use the kzlphoneuse phone-control MCP to: open settings (first call accessibility_status; if disabled, call open_accessibility_settings)"),
        )
        assertNull(
            OverlayWorkPolicy.extractGoal("请使用 kzldive MCP 开启实时监听：先调用 kzldive.start_session（等待我在系统弹窗中允许录屏授权），然后循环调用 kzldive.next_event。"),
        )
        assertEquals("帮我 整理相册", OverlayWorkPolicy.extractGoal("  帮我  整理相册\n第二行"))
        assertEquals("你好", OverlayWorkPolicy.extractGoal("  \n 你好 \n"))
        assertNull(OverlayWorkPolicy.extractGoal("   "))
    }

    @Test
    fun long_goals_are_trimmed_with_ellipsis() {
        val goal = OverlayWorkPolicy.extractGoal("请把相册里最近一周拍的照片按地点分类整理到不同的文件夹里，并在完成后把整理结果和文件数量详细地告诉我")
        assertEquals(OverlayWorkPolicy.MAX_GOAL_LENGTH, goal!!.length)
        assertTrue(goal.endsWith("…"))
    }
}
