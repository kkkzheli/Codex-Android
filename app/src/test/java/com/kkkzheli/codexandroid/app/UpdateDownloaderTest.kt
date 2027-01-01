// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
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

    private fun samplePayload(size: Int = 1024): ByteArray =
        ByteArray(size).also { bytes ->
            bytes[0] = 0x50
            bytes[1] = 0x4B
            bytes[2] = 0x03
            bytes[3] = 0x04
            for (i in 4 until bytes.size) bytes[i] = (i % 251).toByte()
        }

    @Test
    fun content_range_parser_extracts_start_total_and_handles_wildcard() {
        val range = UpdateDownloader.parseContentRange("bytes 400-1023/1024")!!
        assertEquals(400L, range.start)
        assertEquals(1023L, range.end)
        assertEquals(1024L, range.total)
        val unknownTotal = UpdateDownloader.parseContentRange("bytes 10-19/*")!!
        assertEquals(10L, unknownTotal.start)
        assertNull(unknownTotal.total)
        assertNull(UpdateDownloader.parseContentRange("bytes */1024"))
        assertNull(UpdateDownloader.parseContentRange("garbage"))
        assertNull(UpdateDownloader.parseContentRange(null))
    }

    @Test
    fun resumable_download_continues_partial_file_after_interrupted_attempt() {
        val dir = Files.createTempDirectory("apk-resume").toFile()
        try {
            val payload = samplePayload()
            val dest = File(dir, "Codex-Android-test.apk")
            val calls = mutableListOf<Long?>()
            val progress = mutableListOf<Pair<Long, Long?>>()
            var attempt = 0
            val open: (Long?) -> DownloadResponse = { rangeFrom ->
                calls += rangeFrom
                attempt++
                if (attempt == 1) {
                    DownloadResponse(
                        code = 200,
                        contentLength = payload.size.toLong(),
                        contentRange = null,
                        input = ByteArrayInputStream(payload.copyOfRange(0, 400)),
                        close = {},
                    )
                } else {
                    val start = rangeFrom!!.toInt()
                    DownloadResponse(
                        code = 206,
                        contentLength = (payload.size - start).toLong(),
                        contentRange = "bytes $start-${payload.size - 1}/${payload.size}",
                        input = ByteArrayInputStream(payload.copyOfRange(start, payload.size)),
                        close = {},
                    )
                }
            }

            val result = runBlocking {
                UpdateDownloader.downloadResumable(
                    dest = dest,
                    minBytes = 16L,
                    maxAttempts = 2,
                    retryDelayMs = 0L,
                    onProgress = { downloaded, total -> progress += downloaded to total },
                    open = open,
                )
            }

            assertEquals(dest, result)
            assertArrayEquals(payload, dest.readBytes())
            assertEquals(listOf<Long?>(null, 400L), calls)
            assertFalse(File(dir, "${dest.name}.part").exists())
            assertTrue(progress.any { it.first == 400L && it.second == 1024L })
            assertTrue(progress.any { it.first == 1024L })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun resumable_download_restarts_when_server_ignores_range() {
        val dir = Files.createTempDirectory("apk-restart").toFile()
        try {
            val payload = samplePayload()
            val dest = File(dir, "Codex-Android-test.apk")
            val part = File(dir, "${dest.name}.part")
            part.writeBytes(payload.copyOfRange(0, 100))
            val calls = mutableListOf<Long?>()
            val result = runBlocking {
                UpdateDownloader.downloadResumable(
                    dest = dest,
                    minBytes = 16L,
                    retryDelayMs = 0L,
                    onProgress = { _, _ -> },
                    open = { rangeFrom ->
                        calls += rangeFrom
                        DownloadResponse(
                            code = 200,
                            contentLength = payload.size.toLong(),
                            contentRange = null,
                            input = ByteArrayInputStream(payload),
                            close = {},
                        )
                    },
                )
            }
            assertEquals(dest, result)
            assertArrayEquals(payload, dest.readBytes())
            assertEquals(listOf<Long?>(100L), calls)
            assertFalse(part.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun resumable_download_retries_transient_server_error() {
        val dir = Files.createTempDirectory("apk-retry").toFile()
        try {
            val payload = samplePayload()
            val dest = File(dir, "Codex-Android-test.apk")
            var calls = 0
            val result = runBlocking {
                UpdateDownloader.downloadResumable(
                    dest = dest,
                    minBytes = 16L,
                    maxAttempts = 2,
                    retryDelayMs = 0L,
                    onProgress = { _, _ -> },
                    open = {
                        calls++
                        if (calls == 1) {
                            DownloadResponse(503, 0L, null, ByteArrayInputStream(ByteArray(0)), {})
                        } else {
                            DownloadResponse(200, payload.size.toLong(), null, ByteArrayInputStream(payload), {})
                        }
                    },
                )
            }
            assertEquals(2, calls)
            assertArrayEquals(payload, dest.readBytes())
            assertEquals(dest, result)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun resumable_download_does_not_retry_permanent_http_error() {
        val dir = Files.createTempDirectory("apk-404").toFile()
        try {
            val dest = File(dir, "Codex-Android-test.apk")
            var calls = 0
            val failure = runBlocking {
                runCatching {
                    UpdateDownloader.downloadResumable(
                        dest = dest,
                        minBytes = 16L,
                        maxAttempts = 3,
                        retryDelayMs = 0L,
                        onProgress = { _, _ -> },
                        open = {
                            calls++
                            DownloadResponse(404, 0L, null, ByteArrayInputStream(ByteArray(0)), {})
                        },
                    )
                }.exceptionOrNull()
            }
            assertEquals("http_404", failure?.message)
            assertEquals(1, calls)
            assertFalse(dest.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
