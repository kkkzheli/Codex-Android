// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.voice

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** Pure helpers that turn microphone RMS readings into smoothed 0..1 waveform levels. */
object VoiceAmplitude {
    private const val REFERENCE_RMS = 6_000.0
    private const val ATTACK = 0.58f
    private const val RELEASE = 0.18f

    /** Maps raw RMS to 0..1 with a square-root curve for clear response at normal speech levels. */
    fun normalize(rms: Double): Float {
        if (rms <= 0.0) return 0f
        return sqrt((rms / REFERENCE_RMS).coerceIn(0.0, 1.0)).toFloat().coerceIn(0f, 1f)
    }

    /** Fast rise while speaking, gentle fall so short pauses do not collapse the waveform. */
    fun smoothed(previous: Float, current: Float): Float {
        val target = current.coerceIn(0f, 1f)
        val prev = previous.coerceIn(0f, 1f)
        val alpha = if (target >= prev) ATTACK else RELEASE
        return (prev + (target - prev) * alpha).coerceIn(0f, 1f)
    }

    /** Height factor for bar [index] in a centered symmetric envelope driven by [level]. */
    fun barLevel(index: Int, count: Int, phase: Float, level: Float): Float {
        if (count <= 0) return 0f
        val position = if (count == 1) 0.5f else index.toFloat() / (count - 1)
        val envelope = 0.35f + 0.65f * sin(PI * position).toFloat()
        val motion = 0.55f + 0.45f * abs(sin(phase + index * 0.55f))
        val strength = level.coerceIn(0f, 1f)
        return (envelope * (0.08f + 0.92f * strength * motion)).coerceIn(0f, 1f)
    }
}
