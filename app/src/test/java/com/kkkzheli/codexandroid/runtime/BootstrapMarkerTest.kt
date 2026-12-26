// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootstrapMarkerTest {

    private fun fixture(): Pair<File, File> {
        val runtimeDir = Files.createTempDirectory("codex-bootstrap-test").toFile()
        val rootfs = File(runtimeDir, "rootfs")
        val marker = File(runtimeDir, ".bootstrap")
        File(rootfs, "bin").mkdirs()
        File(rootfs, "bin/sh").writeText("#!/bin/sh\n")
        File(rootfs, "usr/local/lib/codex/vendor/aarch64-unknown-linux-musl/bin").mkdirs()
        File(rootfs, ProotCommand.CODEX_BIN.removePrefix("/")).writeText("binary")
        return Pair(marker, rootfs)
    }

    @Test
    fun marker_matches_only_exact_revision() {
        val (marker, rootfs) = fixture()

        marker.writeText(BootstrapMarker.REVISION + "\n")
        assertTrue(BootstrapMarker.isReady(marker, rootfs))

        marker.writeText("codex-0.179.0-old\n")
        assertFalse(BootstrapMarker.isReady(marker, rootfs))

        marker.writeText("")
        assertFalse(BootstrapMarker.isReady(marker, rootfs))

        marker.delete()
        assertFalse(BootstrapMarker.isReady(marker, rootfs))
    }

    @Test
    fun missing_rootfs_or_codex_is_not_ready() {
        val (marker, rootfs) = fixture()
        marker.writeText(BootstrapMarker.REVISION + "\n")

        val shell = File(rootfs, "bin/sh")
        shell.delete()
        assertFalse(BootstrapMarker.isReady(marker, rootfs))
        File(rootfs, "bin/sh").writeText("#!/bin/sh\n")
        assertTrue(BootstrapMarker.isReady(marker, rootfs))

        File(rootfs, ProotCommand.CODEX_BIN.removePrefix("/")).delete()
        assertFalse(BootstrapMarker.isReady(marker, rootfs))
    }
}
