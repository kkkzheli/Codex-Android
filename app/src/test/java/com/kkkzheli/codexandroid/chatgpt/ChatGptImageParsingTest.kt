// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.chatgpt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGptImageParsingTest {

    @Test
    fun findsGeneratedToolImagePointer() {
        val raw = """
            {"message":{"author":{"role":"tool","name":"t2uay3k.sj1i4kz"},"content":{"content_type":"multimodal_text","parts":[
              {"content_type":"image_asset_pointer","asset_pointer":"sediment://file_abc123","width":1254,"height":1254,
               "metadata":{"generation":{"gen_id":"g1","orientation":"square"}}}
            ]}}}
        """.trimIndent()
        assertEquals(listOf("sediment://file_abc123"), ChatGptParsing.findGeneratedImagePointers(raw, requireGeneration = true))
    }

    @Test
    fun ignoresAttachmentWithoutGenerationMetadataWhenRequired() {
        val raw = """
            {"content":{"content_type":"multimodal_text","parts":[
              {"content_type":"image_asset_pointer","asset_pointer":"sediment://file_input","metadata":{}},
              {"content_type":"image_asset_pointer","asset_pointer":"file-service://file_out","metadata":{"generation":{"gen_id":"g2"}}}
            ]}}
        """.trimIndent()
        assertEquals(listOf("file-service://file_out"), ChatGptParsing.findGeneratedImagePointers(raw, requireGeneration = true))
        assertTrue(ChatGptParsing.findGeneratedImagePointers(raw, requireGeneration = false).containsAll(listOf("sediment://file_input", "file-service://file_out")))
    }

    @Test
    fun extractsAssetFileIdAndRejectsOtherPointers() {
        assertEquals("file_abc123", ChatGptParsing.assetFileId("sediment://file_abc123"))
        assertEquals("file_abc", ChatGptParsing.assetFileId("file-service://file_abc"))
        assertNull(ChatGptParsing.assetFileId("file_upload"))
        assertTrue(ChatGptParsing.isImagePointer("sediment://file_x"))
        assertTrue(!ChatGptParsing.isImagePointer("file_upload"))
    }
}
