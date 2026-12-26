// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun compact_below_600dp() {
        assertEquals(LayoutClass.Compact, layoutClass(0))
        assertEquals(LayoutClass.Compact, layoutClass(320))
        assertEquals(LayoutClass.Compact, layoutClass(599))
    }

    @Test
    fun medium_from_600_to_839dp() {
        assertEquals(LayoutClass.Medium, layoutClass(600))
        assertEquals(LayoutClass.Medium, layoutClass(720))
        assertEquals(LayoutClass.Medium, layoutClass(839))
    }

    @Test
    fun expanded_from_840dp() {
        assertEquals(LayoutClass.Expanded, layoutClass(840))
        assertEquals(LayoutClass.Expanded, layoutClass(1080))
        assertEquals(LayoutClass.Expanded, layoutClass(1440))
    }
}
