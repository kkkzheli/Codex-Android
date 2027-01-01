// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.voice

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAmplitudeTest {
    @Test
    fun normalize_maps_rms_into_zero_to_one_with_sensitivity() {
        assertEquals(0f, VoiceAmplitude.normalize(0.0), 0.0001f)
        assertEquals(1f, VoiceAmplitude.normalize(50_000.0), 0.0001f)
        assertEquals(0f, VoiceAmplitude.normalize(-100.0), 0.0001f)
        val quiet = VoiceAmplitude.normalize(400.0)
        val normal = VoiceAmplitude.normalize(1800.0)
        val loud = VoiceAmplitude.normalize(6000.0)
        assertTrue(quiet < normal)
        assertTrue(normal < loud)
        assertTrue(loud > 0.7f)
    }

    @Test
    fun smoothing_attacks_quickly_and_releases_gently() {
        val rising = VoiceAmplitude.smoothed(previous = 0f, current = 1f)
        assertTrue(rising in 0.45f..0.75f)
        val falling = VoiceAmplitude.smoothed(previous = 1f, current = 0f)
        assertTrue(falling in 0.65f..0.95f)
        assertTrue(falling > 1f - rising)
        assertEquals(0.3f, VoiceAmplitude.smoothed(previous = 0.3f, current = 0.3f), 0.0001f)
    }

    @Test
    fun bar_levels_follow_volume_and_stay_bounded() {
        val phase = (PI / 2).toFloat()
        var quietTotal = 0f
        var loudTotal = 0f
        repeat(28) { i ->
            val quiet = VoiceAmplitude.barLevel(i, 28, phase, 0.05f)
            val loud = VoiceAmplitude.barLevel(i, 28, phase, 0.95f)
            assertTrue(quiet in 0f..1f)
            assertTrue(loud in 0f..1f)
            quietTotal += quiet
            loudTotal += loud
        }
        assertTrue(loudTotal > quietTotal * 2.5f)
        assertTrue(quietTotal / 28f < 0.2f)
    }
}
