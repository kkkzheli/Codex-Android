// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Process-wide owner of the system floating work bubble shared by kzldive and kzlphoneuse.
 * The bubble is a TYPE_APPLICATION_OVERLAY window, so it stays on top while the agent switches
 * to other apps. It reacts to [KzlDiveState] and keeps its elapsed timer across updates.
 */
object KzlOverlayCoordinator {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var started = false
    private var overlay: KzlDiveOverlay? = null
    private var scope: CoroutineScope? = null
    private var lastVisible = false
    private var lastText = ""
    private var lastAnimating = false
    // All access happens on the main thread.
    private var transientToken = 0
    private var lastSessionElapsedMs = 0L

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        mainHandler.post {
            if (overlay == null) overlay = KzlDiveOverlay(app)
            refresh(app)
        }
        val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = coroutineScope
        coroutineScope.launch {
            combine(
                KzlDiveState.active,
                KzlDiveState.overlayRequested,
                KzlDiveState.workSummary,
                KzlDiveState.workActive,
            ) { active, requested, summary, working -> Snapshot(active, requested, summary, working) }
                .collect { snap ->
                    lastVisible = snap.active || snap.requested
                    lastText = when {
                        snap.summary.isNotBlank() -> snap.summary
                        snap.active -> kzlDiveListeningText()
                        else -> ""
                    }
                    val listening = snap.active && snap.summary.isBlank()
                    lastAnimating = snap.working || listening
                    if (transientToken == 0) {
                        render(lastVisible, lastText, lastAnimating, timerRunning = snap.working || listening)
                    }
                }
        }
    }

    /** Re-applies the latest state, e.g. right after the user returns from overlay permission. */
    fun refresh(context: Context) {
        start(context)
        mainHandler.post {
            if (transientToken != 0) return@post
            val activeState = KzlDiveState.active.value
            val active = activeState || KzlDiveState.overlayRequested.value
            val summary = KzlDiveState.workSummary.value
            val text = when {
                summary.isNotBlank() -> summary
                activeState -> kzlDiveListeningText()
                else -> ""
            }
            val listening = activeState && summary.isBlank()
            render(active, text, KzlDiveState.workActive.value || listening, timerRunning = KzlDiveState.workActive.value || listening)
        }
    }

    /** Shows a one-off message (e.g. "✓ 当前任务已完成" when kzldive stops) for [durationMs]. */
    fun showTransientCompletion(context: Context, text: String, durationMs: Long = 4000L) {
        start(context)
        mainHandler.post {
            transientToken += 1
            val token = transientToken
            val bubble = overlay
            if (bubble == null) {
                transientToken = 0
                return@post
            }
            bubble.show()
            bubble.update(text, false, timerRunning = false, initialElapsedMs = lastSessionElapsedMs)
            mainHandler.postDelayed({
                if (token != transientToken) return@postDelayed
                transientToken = 0
                val activeState = KzlDiveState.active.value
                val active = activeState || KzlDiveState.overlayRequested.value
                val summary = KzlDiveState.workSummary.value
                if (active) {
                    val listening = activeState && summary.isBlank()
                    render(
                        true,
                        summary.ifBlank { kzlDiveListeningText() },
                        KzlDiveState.workActive.value || listening,
                        timerRunning = KzlDiveState.workActive.value || listening,
                    )
                } else {
                    render(false, "", false, timerRunning = false)
                }
            }, durationMs.coerceAtLeast(500L))
        }
    }

    private fun render(visible: Boolean, text: String, animating: Boolean, timerRunning: Boolean) {
        val bubble = overlay ?: return
        if (!visible) {
            if (lastVisible) lastSessionElapsedMs = bubble.currentElapsedMs()
            bubble.hide()
            return
        }
        bubble.show()
        bubble.update(text, animating, timerRunning = timerRunning)
    }

    private data class Snapshot(
        val active: Boolean,
        val requested: Boolean,
        val summary: String,
        val working: Boolean,
    )
}
