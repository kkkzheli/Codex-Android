// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavigatorTest {

    @Test
    fun initial_stack_has_single_screen() {
        val navigator = AppNavigator(Screen.Onboarding)

        assertEquals(listOf<Screen>(Screen.Onboarding), navigator.stack)
        assertEquals(Screen.Onboarding, navigator.current)
    }

    @Test
    fun push_and_pop_behave_like_a_stack() {
        val navigator = AppNavigator(Screen.Onboarding)

        navigator.push(Screen.Threads)
        navigator.push(Screen.Session("t1"))
        assertEquals(listOf<Screen>(Screen.Onboarding, Screen.Threads, Screen.Session("t1")), navigator.stack)
        assertEquals(Screen.Session("t1"), navigator.current)

        assertTrue(navigator.pop())
        assertEquals(Screen.Threads, navigator.current)
        assertTrue(navigator.pop())
        assertEquals(Screen.Onboarding, navigator.current)
        assertFalse(navigator.pop())
        assertEquals(listOf<Screen>(Screen.Onboarding), navigator.stack)
    }

    @Test
    fun replace_swaps_top_only() {
        val navigator = AppNavigator(Screen.Threads)
        navigator.push(Screen.Settings)

        navigator.replace(Screen.Session(null))

        assertEquals(listOf<Screen>(Screen.Threads, Screen.Session(null)), navigator.stack)
    }

    @Test
    fun reset_clears_stack() {
        val navigator = AppNavigator(Screen.Onboarding)
        navigator.push(Screen.Threads)
        navigator.push(Screen.Settings)

        navigator.reset(Screen.Threads)

        assertEquals(listOf<Screen>(Screen.Threads), navigator.stack)
    }

    @Test
    fun allows_pushing_same_screen_twice() {
        val navigator = AppNavigator(Screen.Threads)

        navigator.push(Screen.Session("t1"))
        navigator.push(Screen.Session("t1"))

        assertEquals(3, navigator.stack.size)
        assertTrue(navigator.pop())
        assertEquals(Screen.Session("t1"), navigator.current)
    }
}
