// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import java.io.File

object BootstrapMarker {
    const val REVISION = "codex-0.180.0-debian-trixie-tools-3"

    fun isReady(marker: File, rootfs: File): Boolean {
        if (!marker.isFile) return false
        val content = runCatching { marker.readText().trim() }.getOrNull() ?: return false
        if (content != REVISION) return false
        val shell = File(rootfs, "bin/sh")
        val codex = File(rootfs, ProotCommand.CODEX_BIN.removePrefix("/"))
        return shell.exists() && codex.exists()
    }
}
