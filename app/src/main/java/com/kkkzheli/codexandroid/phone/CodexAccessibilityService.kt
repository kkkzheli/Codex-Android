// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Accessibility service that gives the `kzlphoneuse` MCP the ability to actually operate apps
 * on this phone: tap / long-press / swipe, type text into the focused field, navigate
 * back/home/recents, and dump the on-screen UI hierarchy as text so the model can decide where
 * to act (the text view stands in for a screenshot; pixels arrive later via MediaProjection).
 *
 * The user must enable this service once in Settings → Accessibility; the bridge returns
 * `accessibility_enabled = false` until then.
 */
class CodexAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    fun tap(x: Float, y: Float): Boolean = gesture(Path().apply { moveTo(x, y) }, 60L)

    fun longPress(x: Float, y: Float): Boolean = gesture(Path().apply { moveTo(x, y) }, 800L)

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean =
        gesture(Path().apply { moveTo(x1, y1); lineTo(x2, y2) }, durationMs.coerceIn(50L, 3000L))

    private fun gesture(path: Path, durationMs: Long): Boolean {
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val description = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(description, null, null)
    }

    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        try {
            val editable = findFocusedEditable(root) ?: return false
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            return editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } finally {
            root.recycle()
        }
    }

    fun back(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun home(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun recents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    /** Dumps the on-screen accessibility tree as an indented text description. */
    fun readScreen(maxNodes: Int = 160): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        try {
            dump(root, sb, 0, maxNodes.coerceIn(1, 500), intArrayOf(0))
        } finally {
            root.recycle()
        }
        return sb.toString()
    }

    private fun dump(node: AccessibilityNodeInfo, sb: StringBuilder, depth: Int, max: Int, count: IntArray) {
        if (count[0] >= max) return
        count[0]++
        val indent = "  ".repeat(depth.coerceAtMost(12))
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val label = when {
            text.isNotEmpty() -> "\"${text.take(80)}\""
            desc.isNotEmpty() -> "\"[${desc.take(80)}]\""
            else -> ""
        }
        val cls = node.className?.toString()?.substringAfterLast('.') ?: ""
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val flags = buildString {
            if (node.isClickable) append("C")
            if (node.isScrollable) append("S")
            if (node.isEditable) append("E")
            if (node.isLongClickable) append("L")
        }
        sb.append(indent)
            .append(if (label.isNotEmpty()) "$label " else "")
            .append("[$cls] (${rect.left},${rect.top})-(${rect.right},${rect.bottom})")
            .append(if (flags.isNotEmpty()) " [$flags]" else "")
            .append('\n')
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            dump(child, sb, depth + 1, max, count)
            child.recycle()
        }
    }

    private fun findFocusedEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isFocused) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFocusedEditable(child)
            if (found != null) return found
            child.recycle()
        }
        return null
    }

    companion object {
        @Volatile
        var instance: CodexAccessibilityService? = null
    }
}
