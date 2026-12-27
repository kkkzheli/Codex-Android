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
 * Process-wide owner of the floating work bubble shared by kzldive and kzlphoneuse. It reacts
 * to [KzlDiveState] so the bubble can appear for a kzlphoneuse turn even when kzldive's
 * foreground service is not running (the accessibility binding keeps the process alive).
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
                    lastAnimating = snap.working
                    if (transientToken == 0) render(lastVisible, lastText, lastAnimating)
                }
        }
    }

    /** Re-applies the latest state, e.g. right after the user returns from overlay permission. */
    fun refresh(context: Context) {
        start(context)
        mainHandler.post {
            if (transientToken != 0) return@post
            val active = KzlDiveState.active.value || KzlDiveState.overlayRequested.value
            val summary = KzlDiveState.workSummary.value
            val text = when {
                summary.isNotBlank() -> summary
                KzlDiveState.active.value -> kzlDiveListeningText()
                else -> ""
            }
            render(active, text, KzlDiveState.workActive.value)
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
            bubble.update(text, false)
            mainHandler.postDelayed({
                if (token != transientToken) return@postDelayed
                transientToken = 0
                val active = KzlDiveState.active.value || KzlDiveState.overlayRequested.value
                val summary = KzlDiveState.workSummary.value
                if (active) {
                    render(true, summary.ifBlank { kzlDiveListeningText() }, KzlDiveState.workActive.value)
                } else {
                    render(false, "", false)
                }
            }, durationMs.coerceAtLeast(500L))
        }
    }

    private fun render(visible: Boolean, text: String, animating: Boolean) {
        val bubble = overlay ?: return
        if (!visible) {
            bubble.hide()
            return
        }
        bubble.show()
        bubble.update(text, animating)
    }

    private data class Snapshot(
        val active: Boolean,
        val requested: Boolean,
        val summary: String,
        val working: Boolean,
    )
}
