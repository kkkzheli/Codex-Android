// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

enum class LayoutClass { Compact, Medium, Expanded }

fun layoutClass(widthDp: Int): LayoutClass = when {
    widthDp < 600 -> LayoutClass.Compact
    widthDp < 840 -> LayoutClass.Medium
    else -> LayoutClass.Expanded
}
