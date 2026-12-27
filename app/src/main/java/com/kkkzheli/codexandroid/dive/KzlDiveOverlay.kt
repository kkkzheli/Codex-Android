// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.kkkzheli.codexandroid.app.L10n
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

enum class KzlOverlayMode { KZLDIVE, PHONE_USE }

/**
 * Draggable system floating bubble (TYPE_APPLICATION_OVERLAY, requires the "Display over other
 * apps" permission) shared by kzldive and kzlphoneuse. kzldive shows the microphone-listening wave
 * bars; kzlphoneuse shows no leading icon. The bubble has a fixed size so summary refreshes never
 * make it jump; updates cross-fade the text in place. Also shows the elapsed timer, current
 * conversation token count and an emergency stop button that interrupts the active task.
 */
class KzlDiveOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var root: LinearLayout? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var wave: WaveBarsView? = null
    private var label: TextView? = null
    private var meta: TextView? = null
    private var visibleSinceElapsed = 0L
    private var lastElapsedMs = 0L
    private var timerRunning = false
    private var tokens: Long? = null
    private var savedX = Int.MIN_VALUE
    private var savedY = Int.MIN_VALUE
    private var displayListener: DisplayManager.DisplayListener? = null

    private val ticker = object : Runnable {
        override fun run() {
            if (root == null || !timerRunning) return
            lastElapsedMs = (SystemClock.elapsedRealtime() - visibleSinceElapsed).coerceAtLeast(0L)
            renderMeta()
            handler.postDelayed(this, 500L)
        }
    }

    fun show() {
        if (root != null) return
        if (!Settings.canDrawOverlays(context)) return
        val manager = windowManager ?: return
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()
        val (screenWidth, screenHeight) = realScreenSize()

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(Color.argb(238, 28, 28, 30))
                setStroke(dp(1).coerceAtLeast(1), Color.argb(70, 255, 255, 255))
            }
            elevation = dp(8).toFloat()
        }
        val dragArea = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
        }
        val bars = WaveBarsView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(16)).apply { rightMargin = dp(8) }
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val text = TextView(context).apply {
            setText(" ")
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            minLines = 2
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        }
        val metaText = TextView(context).apply {
            setText(" ")
            setTextColor(Color.argb(200, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            minLines = 1
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        }
        content.addView(
            text,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        content.addView(
            metaText,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        dragArea.addView(bars)
        dragArea.addView(
            content,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        val stopButton = TextView(context).apply {
            setText("■")
            contentDescription = L10n.t("紧急停止", "緊急停止", "Emergency stop")
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(214, 64, 56))
            }
            minWidth = dp(30)
            minHeight = dp(30)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            isClickable = true
            isFocusable = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = dp(7) }
            setOnClickListener { KzlDiveState.requestEmergencyStop() }
        }
        container.addView(
            dragArea,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        container.addView(stopButton)

        val statusBarHeight = runCatching {
            val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) context.resources.getDimensionPixelSize(id) else dp(24)
        }.getOrDefault(dp(24))
        val params = WindowManager.LayoutParams(
            dp(244),
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            // Touchable so the user can drag the bubble and press the emergency-stop button;
            // NOT_FOCUSABLE keeps the keyboard and back key on the app underneath.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (savedX != Int.MIN_VALUE) savedX else screenWidth - dp(10)
            y = if (savedY != Int.MIN_VALUE) savedY else statusBarHeight + dp(10)
        }

        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        dragArea.setOnTouchListener(object : View.OnTouchListener {
            private var downRawX = 0f
            private var downRawY = 0f
            private var startX = 0
            private var startY = 0
            private var dragging = false

            override fun onTouch(v: View?, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startX = params.x
                        startY = params.y
                        dragging = false
                        return true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - downRawX).toInt()
                        val dy = (event.rawY - downRawY).toInt()
                        if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) dragging = true
                        if (dragging) {
                            val (screenW, screenH) = realScreenSize()
                            val maxX = (screenW - container.width).coerceAtLeast(0)
                            val maxY = (screenH - container.height).coerceAtLeast(0)
                            val nextX = (startX + dx).coerceIn(0, maxX)
                            val nextY = (startY + dy).coerceIn(0, maxY)
                            if (nextX != params.x || nextY != params.y) {
                                params.x = nextX
                                params.y = nextY
                                savedX = nextX
                                savedY = nextY
                                runCatching { manager.updateViewLayout(container, params) }
                            }
                        }
                        return true
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        dragging = false
                        return true
                    }
                }
                return false
            }
        })

        runCatching {
            manager.addView(container, params)
            root = container
            windowParams = params
            wave = bars
            label = text
            meta = metaText
            visibleSinceElapsed = SystemClock.elapsedRealtime()
            lastElapsedMs = 0L
            timerRunning = false
            container.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                    clampToScreen()
                }
            }
            container.post { clampToScreen() }
            val displays = context.getSystemService(DisplayManager::class.java)
            val listener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = Unit
                override fun onDisplayRemoved(displayId: Int) = Unit
                override fun onDisplayChanged(displayId: Int) {
                    // Rotation or density change alters the real screen bounds; re-clamp so the
                    // fixed-width bubble (and its stop button) never ends up off-screen.
                    container.post { clampToScreen() }
                }
            }
            if (displays != null && runCatching { displays.registerDisplayListener(listener, handler) }.isSuccess) {
                displayListener = listener
            }
        }.onFailure {
            root = null
            windowParams = null
            wave = null
            label = null
            meta = null
            unregisterDisplayListener()
        }
    }

    private fun unregisterDisplayListener() {
        val listener = displayListener ?: return
        displayListener = null
        runCatching { context.getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(listener) }
    }

    private fun realScreenSize(): Pair<Int, Int> {
        val manager = windowManager
        if (manager != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = manager.maximumWindowMetrics.bounds
                if (bounds.width() > 0 && bounds.height() > 0) return bounds.width() to bounds.height()
            } else {
                val metrics = android.util.DisplayMetrics()
                @Suppress("DEPRECATION")
                manager.defaultDisplay.getRealMetrics(metrics)
                if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
                    return metrics.widthPixels to metrics.heightPixels
                }
            }
        }
        val metrics = context.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    /** Keeps the bubble fully visible after its text width changes or the user drags it. */
    private fun clampToScreen() {
        val view = root ?: return
        val params = windowParams ?: return
        val manager = windowManager ?: return
        if (view.width <= 0) return
        val metrics = context.resources.displayMetrics
        val margin = (10 * metrics.density).toInt()
        val (screenWidth, screenHeight) = realScreenSize()
        val maxX = (screenWidth - view.width - margin).coerceAtLeast(0)
        val maxY = (screenHeight - view.height - margin).coerceAtLeast(0)
        val nextX = params.x.coerceIn(0, maxX)
        val nextY = params.y.coerceIn(0, maxY)
        if (nextX != params.x || nextY != params.y) {
            params.x = nextX
            params.y = nextY
            savedX = nextX
            savedY = nextY
            runCatching { manager.updateViewLayout(view, params) }
        }
    }

    /**
     * Updates the bubble visual state. [mode] selects the kzldive microphone-wave icon or the
     * neutral kzlphoneuse dot; [timerRunning] keeps the elapsed clock ticking; [tokens] is the
     * current conversation's cumulative token consumption.
     */
    fun update(
        text: String,
        animating: Boolean,
        timerRunning: Boolean = false,
        initialElapsedMs: Long? = null,
        mode: KzlOverlayMode = KzlOverlayMode.KZLDIVE,
        tokens: Long? = null,
    ) {
        if (root == null) show()
        if (root == null) return
        if (initialElapsedMs != null) {
            lastElapsedMs = initialElapsedMs.coerceAtLeast(0L)
            visibleSinceElapsed = SystemClock.elapsedRealtime() - lastElapsedMs
        }
        label?.let { target ->
            if (target.text.toString() != text) {
                target.animate().cancel()
                target.text = text
                target.alpha = 0.55f
                target.animate().alpha(1f).setDuration(160L).start()
            }
        }
        this.tokens = tokens
        val kzldiveMode = mode == KzlOverlayMode.KZLDIVE
        wave?.let {
            it.visibility = if (kzldiveMode) View.VISIBLE else View.GONE
            it.setAnimating(animating)
        }
        this.timerRunning = timerRunning
        handler.removeCallbacks(ticker)
        if (timerRunning) {
            ticker.run()
        } else {
            lastElapsedMs = (SystemClock.elapsedRealtime() - visibleSinceElapsed).coerceAtLeast(0L)
            renderMeta()
        }
        root?.post { clampToScreen() }
    }

    /** Elapsed millis currently shown (live while the timer is running). */
    fun currentElapsedMs(): Long =
        if (root != null && timerRunning) {
            (SystemClock.elapsedRealtime() - visibleSinceElapsed).coerceAtLeast(0L)
        } else {
            lastElapsedMs
        }

    private fun renderMeta() {
        val view = meta ?: return
        val showTimer = timerRunning || lastElapsedMs > 0L
        val parts = ArrayList<String>(2)
        if (showTimer) parts += formatOverlayElapsed(lastElapsedMs)
        tokens?.takeIf { it > 0L }?.let { count ->
            parts += "${formatOverlayTokens(count)} tokens"
        }
        view.text = parts.joinToString(" · ").ifEmpty { " " }
    }

    fun hide() {
        handler.removeCallbacks(ticker)
        unregisterDisplayListener()
        timerRunning = false
        val view = root ?: return
        runCatching { windowManager?.removeView(view) }
        root = null
        windowParams = null
        wave = null
        label = null
        meta = null
    }
}

private fun formatOverlayElapsed(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private fun formatOverlayTokens(tokens: Long): String {
    val digits = tokens.coerceAtLeast(0L).toString()
    val out = StringBuilder()
    digits.forEachIndexed { index, ch ->
        if (index > 0 && (digits.length - index) % 3 == 0) out.append(',')
        out.append(ch)
    }
    return out.toString()
}

/** Microphone-listening wave bars, shown only in kzldive mode. */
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
