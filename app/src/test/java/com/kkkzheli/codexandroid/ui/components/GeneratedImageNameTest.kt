// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeneratedImageNameTest {

    @Test
    fun extractsNameFromGenerateImageResult() {
        val text = """{"ok": true, "path": "/root/workspace/generated/image-20261227-090444-750.png", "bytes": 940889}"""
        assertEquals("image-20261227-090444-750.png", generatedImageName("generate_image", text))
    }

    @Test
    fun extractsNameFromLegacyEscapedResult() {
        val legacy = """{"content":[{"type":"text","text":"{\"content\":[{\"type\":\"text\",\"text\":\"{\\\"ok\\\": true, \\\"path\\\": \\\"/root/workspace/generated/image-20261227-090444-750.png\\\"}\"}],\"isError\":false}"}],"isError":false}"""
        assertEquals("image-20261227-090444-750.png", generatedImageName("generate_image", legacy))
    }

    @Test
    fun rejectsOtherToolsAndUnsafePaths() {
        val text = """{"path": "/root/workspace/generated/image.png"}"""
        assertNull(generatedImageName("tap", text))
        assertNull(generatedImageName("generate_image", """{"path": "/etc/passwd"}"""))
        assertNull(generatedImageName("generate_image", """{"path": "/root/workspace/generated/../secret.png"}"""))
        assertNull(generatedImageName("generate_image", """{"ok": false, "error": "Forbidden"}"""))
    }
}
