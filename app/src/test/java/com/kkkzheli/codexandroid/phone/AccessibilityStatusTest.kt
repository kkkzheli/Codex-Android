// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityStatusTest {

    private val pkg = "com.kkkzheli.codexandroid"
    private val cls = "com.kkkzheli.codexandroid.phone.CodexAccessibilityService"

    @Test
    fun matchesFlattenedFullClassName() {
        val list = "com.other/.Svc:com.kkkzheli.codexandroid/com.kkkzheli.codexandroid.phone.CodexAccessibilityService"
        assertTrue(AccessibilityStatus.isServiceListed(list, pkg, cls))
    }

    @Test
    fun matchesShortComponentForm() {
        val list = "com.kkkzheli.codexandroid/.phone.CodexAccessibilityService"
        assertTrue(AccessibilityStatus.isServiceListed(list, pkg, cls))
    }

    @Test
    fun ignoresOtherServicesAndBlank() {
        val list = "com.other/.Svc:com.kkkzheli.codexandroid/.MainActivity"
        assertFalse(AccessibilityStatus.isServiceListed(list, pkg, cls))
        assertFalse(AccessibilityStatus.isServiceListed("", pkg, cls))
        assertFalse(AccessibilityStatus.isServiceListed(null, pkg, cls))
    }
}
