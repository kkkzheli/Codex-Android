// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerAttachmentTest {

    private fun attachment(ref: String) = ComposerAttachment(
        id = ref,
        displayName = "report.pdf",
        mimeType = "application/pdf",
        localPath = "/tmp/report.pdf",
        workspaceRef = ref,
    )

    @Test
    fun emptyAttachmentsReturnTextUnchanged() {
        assertEquals("hello", composeMessageText("hello", emptyList()))
        assertEquals("", composeMessageText("", emptyList()))
    }

    @Test
    fun blankTextWithAttachmentsReturnsRefsOnly() {
        val refs = listOf(attachment("@uploads/a"), attachment("@uploads/b"))
        assertEquals("@uploads/a @uploads/b", composeMessageText("", refs))
        assertEquals("@uploads/a @uploads/b", composeMessageText("   ", refs))
    }

    @Test
    fun textAndAttachmentsJoinWithNewline() {
        val refs = listOf(attachment("@uploads/a"), attachment("@uploads/b"))
        assertEquals("hello\n@uploads/a @uploads/b", composeMessageText("hello", refs))
    }

    @Test
    fun imageDetectionAndExtension() {
        val img = ComposerAttachment("1", "photo.png", "image/png", "/p/photo.png", "@uploads/photo.png")
        assertTrue(img.isImage)
        assertEquals("PNG", img.extension)

        val doc = ComposerAttachment("2", "report", "application/octet-stream", "/p/report", "@uploads/report")
        assertFalse(doc.isImage)
        assertEquals("FILE", doc.extension)
    }
}
