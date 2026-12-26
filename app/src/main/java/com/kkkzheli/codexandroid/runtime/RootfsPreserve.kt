// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import java.io.File

/**
 * Login credentials (/root/.codex) and the workspace live inside the Debian rootfs, which is
 * wiped and re-extracted whenever the bootstrap revision changes. Move them aside before the
 * wipe and put them back into the fresh tree so a runtime update keeps the user signed in.
 */
object RootfsPreserve {
    val PRESERVED_PATHS = listOf("root/.codex", "root/workspace")

    fun hasSnapshot(snapshotDir: File): Boolean =
        snapshotDir.isDirectory && snapshotDir.listFiles()?.isNotEmpty() == true

    fun snapshot(rootfs: File, snapshotDir: File): Boolean {
        var moved = false
        for (relative in PRESERVED_PATHS) {
            val source = File(rootfs, relative)
            if (!source.exists()) continue
            val target = File(snapshotDir, relative)
            target.parentFile?.mkdirs()
            deleteRecursively(target)
            if (!source.renameTo(target)) {
                source.copyRecursively(target, overwrite = true)
                deleteRecursively(source)
            }
            moved = true
        }
        return moved
    }

    fun restore(snapshotDir: File, rootfs: File) {
        for (relative in PRESERVED_PATHS) {
            val source = File(snapshotDir, relative)
            if (!source.exists()) continue
            val target = File(rootfs, relative)
            target.parentFile?.mkdirs()
            deleteRecursively(target)
            if (!source.renameTo(target)) {
                source.copyRecursively(target, overwrite = true)
                deleteRecursively(source)
            }
        }
    }

    fun clear(snapshotDir: File) {
        deleteRecursively(snapshotDir)
    }

    private fun deleteRecursively(file: File) {
        if (!file.exists()) return
        file.walkBottomUp().forEach { runCatching { it.delete() } }
    }
}
