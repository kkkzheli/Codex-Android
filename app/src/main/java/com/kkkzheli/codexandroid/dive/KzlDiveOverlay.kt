// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.kkkzheli.codexandroid.app.L10n
import kotlin.math.abs
import kotlin.math.sin

/**
 * Floating progress bubble for kzldive and kzlphoneuse (requires the "Display over other apps"
 * permission). It is a real system overlay window (TYPE_APPLICATION_OVERLAY) so it stays on top
 * while the agent switches to other apps. Shows a concise task summary, animated wave bars and
 * a live elapsed timer; never shows reasoning content.
 */
class KzlDiveOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var root: LinearLayout? = null
    private var wave: WaveBarsView? = null
    private var label: TextView? = null
    private var timer: TextView? = null
    private var visibleSinceElapsed = 0L
    private var lastElapsedMs = 0L
    private var timerRunning = false

    private val ticker = object : Runnable {
        override fun run() {
            if (root == null || !timerRunning) return
            lastElapsedMs = (SystemClock.elapsedRealtime() - visibleSinceElapsed).coerceAtLeast(0L)
            renderTimer()
            handler.postDelayed(this, 500L)
        }
    }

    fun show() {
        if (root != null) return
        if (!Settings.canDrawOverlays(context)) return
        val manager = windowManager ?: return
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), dp(8), dp(13), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(Color.argb(238, 28, 28, 30))
                setStroke(dp(1).coerceAtLeast(1), Color.argb(70, 255, 255, 255))
            }
            elevation = dp(8).toFloat()
        }
        val bars = WaveBarsView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(16)).apply { rightMargin = dp(8) }
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val text = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(220)
            includeFontPadding = false
        }
        val elapsed = TextView(context).apply {
            setTextColor(Color.argb(190, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            includeFontPadding = false
            visibility = View.GONE
        }
        content.addView(text)
        content.addView(elapsed)
        container.addView(bars)
        container.addView(content)

        val statusBarHeight = runCatching {
            val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) context.resources.getDimensionPixelSize(id) else dp(24)
        }.getOrDefault(dp(24))
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10)
            y = statusBarHeight + dp(10)
        }
        runCatching {
            manager.addView(container, params)
            root = container
            wave = bars
            label = text
            timer = elapsed
            visibleSinceElapsed = SystemClock.elapsedRealtime()
            lastElapsedMs = 0L
            timerRunning = false
        }.onFailure {
            root = null
            wave = null
            label = null
            timer = null
        }
    }

    /**
     * Updates the bubble visual state. [timerRunning] keeps the elapsed clock ticking;
     * [initialElapsedMs] seeds the clock (used for a completion bubble after the task ended).
     */
    fun update(text: String, animating: Boolean, timerRunning: Boolean = false, initialElapsedMs: Long? = null) {
        if (root == null) show()
        if (root == null) return
        if (initialElapsedMs != null) {
            lastElapsedMs = initialElapsedMs.coerceAtLeast(0L)
            visibleSinceElapsed = SystemClock.elapsedRealtime() - lastElapsedMs
        }
        label?.text = text
        wave?.setAnimating(animating)
        this.timerRunning = timerRunning
        handler.removeCallbacks(ticker)
        if (timerRunning) {
            ticker.run()
        } else {
            lastElapsedMs = (SystemClock.elapsedRealtime() - visibleSinceElapsed).coerceAtLeast(0L)
            renderTimer()
        }
    }

    /** Elapsed millis currently shown (live while the timer is running). */
    fun currentElapsedMs(): Long =
        if (root != null && timerRunning) {
            (SystemClock.elapsedRealtime() - visibleSinceElapsed).coerceAtLeast(0L)
        } else {
            lastElapsedMs
        }

    private fun renderTimer() {
        val view = timer ?: return
        val showTimer = timerRunning || lastElapsedMs > 0L
        view.visibility = if (showTimer) View.VISIBLE else View.GONE
        if (showTimer) view.text = formatOverlayElapsed(lastElapsedMs)
    }

    fun hide() {
        handler.removeCallbacks(ticker)
        timerRunning = false
        val view = root ?: return
        runCatching { windowManager?.removeView(view) }
        root = null
        wave = null
        label = null
        timer = null
    }
}

private fun formatOverlayElapsed(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/** Animated wave bars shown while the agent is working. */
private class WaveBarsView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private var animating = false
    private val density = resources.displayMetrics.density

    fun setAnimating(value: Boolean) {
        if (animating == value) return
        animating = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bars = 4
        val barWidth = 2.6f * density
        val gap = 3.2f * density
        val totalWidth = bars * barWidth + (bars - 1) * gap
        val startX = (width - totalWidth) / 2f
        val centerY = height / 2f
        val maxHalf = height * 0.46f
        val minHalf = 2.2f * density
        val t = SystemClock.uptimeMillis() / 170.0
        for (i in 0 until bars) {
            val half = if (animating) {
                val wave = abs(sin(t + i * 0.85))
                minHalf + (maxHalf - minHalf) * wave.toFloat()
            } else {
                if (i % 2 == 0) minHalf * 1.6f else minHalf * 2.4f
            }
            val left = startX + i * (barWidth + gap)
            canvas.drawRoundRect(left, centerY - half, left + barWidth, centerY + half, barWidth / 2f, barWidth / 2f, paint)
        }
        if (animating) postInvalidateOnAnimation()
    }
}

/** Default listening text for the bubble when no task is running. */
fun kzlDiveListeningText(): String =
    L10n.t("kzldive 实时监听中 · 正在听你说话", "kzldive 即時監聽中 · 正在聽你說話", "kzldive live · listening")
