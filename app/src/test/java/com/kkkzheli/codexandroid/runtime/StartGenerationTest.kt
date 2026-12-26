// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartGenerationTest {

    @Test
    fun callbacks_from_a_previous_run_are_stale_after_restart() {
        val generation = StartGeneration()
        val oldRun = generation.next()

        generation.invalidate()
        val newRun = generation.next()

        assertFalse(generation.isCurrent(oldRun))
        assertTrue(generation.isCurrent(newRun))
    }
}
