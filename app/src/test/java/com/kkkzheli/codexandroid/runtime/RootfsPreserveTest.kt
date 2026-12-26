// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RootfsPreserveTest {

    private fun write(file: File, content: String) {
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    @Test
    fun snapshot_and_restore_keep_login_and_workspace_across_wipe() {
        val runtimeDir = Files.createTempDirectory("codex-preserve-test").toFile()
        val rootfs = File(runtimeDir, "rootfs")
        val snapshotDir = File(runtimeDir, "rootfs-preserve")
        write(File(rootfs, "root/.codex/auth.json"), "{\"token\":\"kept\"}")
        write(File(rootfs, "root/workspace/notes.txt"), "hello")
        write(File(rootfs, "usr/bin/old-binary"), "old")

        val moved = RootfsPreserve.snapshot(rootfs, snapshotDir)

        assertTrue(moved)
        assertTrue(RootfsPreserve.hasSnapshot(snapshotDir))
        assertFalse(File(rootfs, "root/.codex/auth.json").exists())

        // Simulate a fresh extraction replacing the old rootfs.
        rootfs.deleteRecursively()
        write(File(rootfs, "usr/bin/sh"), "new")
        File(rootfs, "root/.codex").mkdirs()
        File(rootfs, "root/workspace").mkdirs()

        RootfsPreserve.restore(snapshotDir, rootfs)

        assertEquals("{\"token\":\"kept\"}", File(rootfs, "root/.codex/auth.json").readText())
        assertEquals("hello", File(rootfs, "root/workspace/notes.txt").readText())
        assertFalse(File(rootfs, "usr/bin/old-binary").exists())

        RootfsPreserve.clear(snapshotDir)
        assertFalse(RootfsPreserve.hasSnapshot(snapshotDir))
    }

    @Test
    fun snapshot_without_preserved_directories_reports_false() {
        val runtimeDir = Files.createTempDirectory("codex-preserve-empty").toFile()
        val rootfs = File(runtimeDir, "rootfs")
        write(File(rootfs, "bin/sh"), "#!/bin/sh\n")

        val moved = RootfsPreserve.snapshot(rootfs, File(runtimeDir, "rootfs-preserve"))

        assertFalse(moved)
        assertFalse(RootfsPreserve.hasSnapshot(File(runtimeDir, "rootfs-preserve")))
    }
}
