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
 * Floating progress bubble for kzldive (requires the "Display over other apps" permission).
 * Shows a concise summary of the current task while working (animated wave bars) and a
 * "task completed" reminder when a turn ends. Never shows reasoning content.
 */
class KzlDiveOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var root: LinearLayout? = null
    private var wave: WaveBarsView? = null
    private var label: TextView? = null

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
        val text = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(220)
            includeFontPadding = false
        }
        container.addView(bars)
        container.addView(text)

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
        }.onFailure {
            root = null
            wave = null
            label = null
        }
    }

    fun update(text: String, animating: Boolean) {
        if (root == null) show()
        if (root == null) return
        label?.text = text
        wave?.setAnimating(animating)
    }

    fun hide() {
        val view = root ?: return
        runCatching { windowManager?.removeView(view) }
        root = null
        wave = null
        label = null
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
