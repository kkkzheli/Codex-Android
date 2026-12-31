// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import java.io.RandomAccessFile
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDownloaderTest {
    @Test
    fun apk_header_requires_zip_local_file_signature() {
        assertTrue(UpdateDownloader.looksLikeApk(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertFalse(UpdateDownloader.looksLikeApk(byteArrayOf(0x50, 0x4B, 0x03)))
        assertFalse(UpdateDownloader.looksLikeApk("PK\u0003\u0004".toByteArray(Charsets.ISO_8859_1).copyOf(4).also { it[0] = 0 }))
        assertFalse(UpdateDownloader.looksLikeApk("hello".toByteArray()))
    }

    @Test
    fun validate_apk_file_rejects_missing_small_and_non_apk_files() {
        val dir = Files.createTempDirectory("apk-check").toFile()
        try {
            assertEquals("missing", UpdateDownloader.validateApkFile(java.io.File(dir, "none.apk")))

            val small = java.io.File(dir, "small.apk")
            small.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3))
            assertEquals("too_small", UpdateDownloader.validateApkFile(small))

            val notApk = java.io.File(dir, "not.apk")
            RandomAccessFile(notApk, "rw").use {
                it.setLength(UpdateDownloader.MIN_APK_BYTES)
                it.seek(0)
                it.write("not a zip".toByteArray())
            }
            assertEquals("not_apk", UpdateDownloader.validateApkFile(notApk))

            val valid = java.io.File(dir, "valid.apk")
            RandomAccessFile(valid, "rw").use {
                it.setLength(UpdateDownloader.MIN_APK_BYTES)
                it.seek(0)
                it.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
            }
            assertNull(UpdateDownloader.validateApkFile(valid))
        } finally {
            dir.deleteRecursively()
        }
    }
}
