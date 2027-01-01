// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KzlDiveStateTest {

    @After
    fun cleanup() {
        KzlDiveState.resetSession()
        KzlDiveState.setWorkTokens(null)
        KzlDiveState.onConsentNeeded = null
        KzlDiveState.onEmergencyStop = null
        KzlDiveState.clearEmergencyStopping()
        KzlDiveState.setActive(false)
    }

    @Test
    fun eventsGetMonotonicIdsAndCanBeReadAfterId() {
        KzlDiveState.resetSession()
        val first = KzlDiveState.addEvent("voice", "打开设置")
        val second = KzlDiveState.addEvent("voice", "打开 wifi")
        assertEquals(1L, first.id)
        assertEquals(2L, second.id)
        assertEquals(listOf(second), KzlDiveState.eventsAfter(1L))
        assertEquals(listOf(first, second), KzlDiveState.eventsAfter(0L))
    }

    @Test
    fun waitForEventReturnsExistingOrNullOnTimeout() = runBlocking {
        KzlDiveState.resetSession()
        assertNull(KzlDiveState.waitForEvent(0L, 150L))
        val event = KzlDiveState.addEvent("voice", "返回桌面")
        assertEquals(event, KzlDiveState.waitForEvent(0L, 150L))
        assertNull(KzlDiveState.waitForEvent(event.id, 150L))
    }

    @Test
    fun frameMetadataTracksLatestFrame() {
        KzlDiveState.resetSession()
        KzlDiveState.updateFrame("/tmp/a.jpg", 111L)
        KzlDiveState.updateFrame("/tmp/b.jpg", 222L)
        assertEquals("/tmp/b.jpg", KzlDiveState.latestFramePath)
        assertEquals(222L, KzlDiveState.latestFrameAt)
        assertEquals(2L, KzlDiveState.latestFrameSeq)
    }

    @Test
    fun requestConsentInvokesRegisteredCallback() {
        var calls = 0
        KzlDiveState.onConsentNeeded = { calls++ }
        assertTrue(KzlDiveState.requestConsent())
        assertEquals(1, calls)
    }

    @Test
    fun workTokensOnlyKeepsPositiveValues() {
        KzlDiveState.setWorkTokens(123456L)
        assertEquals(123456L, KzlDiveState.workTokens.value)
        KzlDiveState.setWorkTokens(0L)
        assertNull(KzlDiveState.workTokens.value)
        KzlDiveState.setWorkTokens(null)
        assertNull(KzlDiveState.workTokens.value)
    }

    @Test
    fun emergencyStopInvokesRegisteredCallbackAndTracksFlag() {
        var calls = 0
        KzlDiveState.onEmergencyStop = { calls++ }
        assertTrue(KzlDiveState.requestEmergencyStop())
        assertEquals(1, calls)
        KzlDiveState.onEmergencyStop = null

        assertTrue(!KzlDiveState.consumeEmergencyStopping())
        KzlDiveState.markEmergencyStopping()
        assertTrue(KzlDiveState.consumeEmergencyStopping())
        assertTrue(!KzlDiveState.consumeEmergencyStopping())
        KzlDiveState.markEmergencyStopping()
        KzlDiveState.clearEmergencyStopping()
        assertTrue(!KzlDiveState.consumeEmergencyStopping())
    }

    @Test
    fun workSummaryOnlyClearedByLatestSequence() {
        val first = KzlDiveState.setWork("正在处理任务…", true)
        KzlDiveState.setOverlayRequested(true)
        assertTrue(KzlDiveState.workActive.value)
        assertEquals("正在处理任务…", KzlDiveState.workSummary.value)
        assertTrue(KzlDiveState.overlayRequested.value)
        val second = KzlDiveState.setWork("✓ 当前任务已完成", false)
        KzlDiveState.clearWorkIfSeq(first)
        assertEquals("✓ 当前任务已完成", KzlDiveState.workSummary.value)
        KzlDiveState.clearWorkIfSeq(second)
        assertEquals("", KzlDiveState.workSummary.value)
        assertTrue(!KzlDiveState.workActive.value)
        assertTrue(!KzlDiveState.overlayRequested.value)
    }

    @Test
    fun workGoalTracksCurrentTaskAndClearsWithWorkReset() {
        KzlDiveState.resetSession()
        assertEquals("", KzlDiveState.workGoal.value)
        KzlDiveState.setWorkGoal("  打开设置  ")
        assertEquals("打开设置", KzlDiveState.workGoal.value)
        KzlDiveState.setWork("正在完成：打开设置", true)
        assertEquals("打开设置", KzlDiveState.workGoal.value)
        KzlDiveState.setWorkGoal("   ")
        assertEquals("", KzlDiveState.workGoal.value)
        KzlDiveState.setWorkGoal("发送消息")
        KzlDiveState.resetWork()
        assertEquals("", KzlDiveState.workGoal.value)
    }
}
