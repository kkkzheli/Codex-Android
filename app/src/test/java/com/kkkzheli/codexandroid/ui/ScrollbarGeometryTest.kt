// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollbarGeometryTest {
    @Test
    fun shortContentFillsTheWholeTrack() {
        val (top, height) = scrollbarThumb(viewportPx = 1000f, contentPx = 800f, scrollPx = 0f, minThumbPx = 48f)
        assertEquals(0f, top, 0.01f)
        assertEquals(1000f, height, 0.01f)
    }

    @Test
    fun thumbHeightIsProportionalToViewportOverContent() {
        val (top, height) = scrollbarThumb(viewportPx = 1000f, contentPx = 4000f, scrollPx = 0f, minThumbPx = 48f)
        assertEquals(250f, height, 0.01f)
        assertEquals(0f, top, 0.01f)
    }

    @Test
    fun thumbReachesBottomAtEndOfContent() {
        val (top, height) = scrollbarThumb(viewportPx = 1000f, contentPx = 4000f, scrollPx = 3000f, minThumbPx = 48f)
        assertEquals(750f, top, 0.01f)
        assertEquals(1000f, top + height, 0.01f)
    }

    @Test
    fun thumbIsCenteredMidway() {
        val (top, height) = scrollbarThumb(viewportPx = 1000f, contentPx = 3000f, scrollPx = 1000f, minThumbPx = 48f)
        assertEquals(1000f * 1000f / 3000f, height, 0.01f)
        assertEquals((1000f - height) / 2f, top, 0.01f)
    }

    @Test
    fun thumbNeverGetsShorterThanMinimum() {
        val (_, height) = scrollbarThumb(viewportPx = 1000f, contentPx = 100_000f, scrollPx = 0f, minThumbPx = 48f)
        assertEquals(48f, height, 0.01f)
    }

    @Test
    fun scrollIsClampedToTrack() {
        val (topStart, _) = scrollbarThumb(viewportPx = 1000f, contentPx = 2000f, scrollPx = -500f, minThumbPx = 48f)
        val (topEnd, height) = scrollbarThumb(viewportPx = 1000f, contentPx = 2000f, scrollPx = 99_000f, minThumbPx = 48f)
        assertEquals(0f, topStart, 0.01f)
        assertTrue(topEnd + height <= 1000.01f)
        assertEquals(500f, topEnd, 0.01f)
    }
}
