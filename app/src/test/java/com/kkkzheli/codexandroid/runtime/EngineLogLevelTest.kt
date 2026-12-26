// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import org.junit.Assert.assertEquals
import org.junit.Test

class EngineLogLevelTest {
    @Test
    fun recoverable_stderr_lines_are_warnings() {
        assertEquals("WARN", classifyEngineLogLevel("stderr: 2026 ERROR codex_app_server: Codex could not find bubblewrap on PATH. Install bubblewrap with your OS package manager."))
        assertEquals("WARN", classifyEngineLogLevel("stderr: 2026 ERROR codex_models_manager::manager: failed to refresh available models: request timed out"))
        assertEquals("WARN", classifyEngineLogLevel("stderr: model catalog refresh after auth change failed or timed out"))
        assertEquals("WARN", classifyEngineLogLevel("stderr: Model metadata for `foo` not found. Defaulting to fallback metadata; this can degrade performance and cause issues."))
    }

    @Test
    fun real_errors_stay_errors() {
        assertEquals("ERROR", classifyEngineLogLevel("stderr: ERROR codex_core: request failed: connection refused"))
        assertEquals("ERROR", classifyEngineLogLevel("启动失败：boom"))
        assertEquals("INFO", classifyEngineLogLevel("initialize succeeded"))
        assertEquals("WARN", classifyEngineLogLevel("Warning: something"))
    }
}
