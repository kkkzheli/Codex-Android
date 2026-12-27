// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalLanguageTriggersTest {

    @Test
    fun kzldive_is_triggered_by_slash_free_phrases() {
        assertTrue(NaturalLanguageTriggers.parse("开启实时监听") is NaturalTrigger.KzldiveStart)
        assertTrue(NaturalLanguageTriggers.parse("帮我启动 kzldive 实时操控") is NaturalTrigger.KzldiveStart)
        assertTrue(NaturalLanguageTriggers.parse("start live listening") is NaturalTrigger.KzldiveStart)
        assertEquals(NaturalTrigger.KzldiveStop, NaturalLanguageTriggers.parse("停止实时监听"))
        assertEquals(NaturalTrigger.KzldiveStop, NaturalLanguageTriggers.parse("关闭 kzldive"))
        assertEquals(NaturalTrigger.KzldiveStop, NaturalLanguageTriggers.parse("stop live listening"))
        assertEquals(NaturalTrigger.KzldiveStop, NaturalLanguageTriggers.parse("kzldive 停止"))
        assertEquals(NaturalTrigger.KzldiveStop, NaturalLanguageTriggers.parse("kzldive stop"))
    }

    @Test
    fun kzlphoneuse_is_triggered_by_operation_phrases() {
        val a = NaturalLanguageTriggers.parse("帮我操作手机：打开设置")
        assertTrue(a is NaturalTrigger.PhoneUse)
        assertEquals("帮我操作手机：打开设置", (a as NaturalTrigger.PhoneUse).instruction)
        assertTrue(NaturalLanguageTriggers.parse("用手机打开设置") is NaturalTrigger.PhoneUse)
        assertTrue(NaturalLanguageTriggers.parse("帮我点击屏幕上的设置按钮") is NaturalTrigger.PhoneUse)
        assertTrue(NaturalLanguageTriggers.parse("use kzlphoneuse to open settings") is NaturalTrigger.PhoneUse)
    }

    @Test
    fun slash_commands_and_normal_chat_are_not_hijacked() {
        assertNull(NaturalLanguageTriggers.parse("/kzldive"))
        assertNull(NaturalLanguageTriggers.parse("/kzlphoneuse 打开设置"))
        assertNull(NaturalLanguageTriggers.parse("你好，今天天气怎么样？"))
        assertNull(NaturalLanguageTriggers.parse("如何实现一个实时监听的功能？"))
    }
}
