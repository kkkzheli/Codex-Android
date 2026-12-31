// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityKeeperTest {

    private val pkg = "com.kkkzheli.codexandroid"
    private val cls = "com.kkkzheli.codexandroid.phone.CodexAccessibilityService"
    private val id = "$pkg/$cls"

    @Test
    fun `adds service when list is empty or null`() {
        assertEquals(id, AccessibilityKeeper.withServiceEnabled(null, pkg, cls))
        assertEquals(id, AccessibilityKeeper.withServiceEnabled("", pkg, cls))
    }

    @Test
    fun `appends service after existing entries`() {
        val existing = "com.android.talkback/com.android.talkback.TalkBackService"
        assertEquals("$existing:$id", AccessibilityKeeper.withServiceEnabled(existing, pkg, cls))
    }

    @Test
    fun `is idempotent for full and short component forms`() {
        val short = "$pkg/.phone.CodexAccessibilityService"
        assertEquals("$pkg/.phone.CodexAccessibilityService", AccessibilityKeeper.withServiceEnabled(short, pkg, cls))
        assertEquals("$pkg/.phone.CodexAccessibilityService", AccessibilityKeeper.withServiceEnabled("$short:$id", pkg, cls))
        assertEquals(id, AccessibilityKeeper.withServiceEnabled(id, pkg, cls))
    }

    @Test
    fun `unrelated service from same package is kept and ours appended`() {
        val other = "$pkg/.phone.OtherService"
        assertEquals("$other:$id", AccessibilityKeeper.withServiceEnabled(other, pkg, cls))
    }

    @Test
    fun `adb grant command targets package`() {
        val command = AccessibilityKeeper.adbGrantCommand(pkg)
        assertTrue(command.contains("pm grant"))
        assertTrue(command.contains(pkg))
        assertTrue(command.contains("android.permission.WRITE_SECURE_SETTINGS"))
    }

    @Test
    fun `guard preference key is stable`() {
        assertEquals("accessibility_guard_enabled", AccessibilityKeeper.KEY_GUARD_ENABLED)
        assertEquals("codex_settings", AccessibilityKeeper.PREFS_NAME)
    }
}
