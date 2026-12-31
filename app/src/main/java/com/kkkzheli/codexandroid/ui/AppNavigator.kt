// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

sealed interface Screen {
    data object Onboarding : Screen
    data object Threads : Screen
    data class Session(val threadId: String?) : Screen
    data object Settings : Screen
    data object Providers : Screen
}

class AppNavigator(initial: Screen = Screen.Onboarding) {
    private val items = ArrayDeque<Screen>().apply { addLast(initial) }

    val stack: List<Screen> get() = items.toList()
    val current: Screen get() = items.last()

    fun push(screen: Screen) {
        items.addLast(screen)
    }

    fun pop(): Boolean {
        if (items.size <= 1) return false
        items.removeLast()
        return true
    }

    fun replace(screen: Screen) {
        items.removeLast()
        items.addLast(screen)
    }

    fun reset(screen: Screen) {
        items.clear()
        items.addLast(screen)
    }
}
