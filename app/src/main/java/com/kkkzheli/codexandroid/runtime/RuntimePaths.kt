// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import android.content.Context
import java.io.File

data class RuntimePaths(
    val rootfs: File,
    val workspace: File,
    val runtimeDir: File,
    val nativeLibDir: File,
    val tmpDir: File,
    val libDir: File,
    val cacheDir: File,
    val marker: File,
) {
    fun toProotPaths(): ProotPaths = ProotPaths(
        rootfs = rootfs,
        workspace = workspace,
        nativeLibDir = nativeLibDir,
        tmpDir = tmpDir,
        libDir = libDir,
    )

    companion object {
        fun from(context: Context): RuntimePaths {
            val runtimeDir = File(context.filesDir, "runtime")
            val rootfs = File(runtimeDir, "rootfs")
            return RuntimePaths(
                rootfs = rootfs,
                workspace = File(rootfs, "root/workspace"),
                runtimeDir = runtimeDir,
                nativeLibDir = File(context.applicationInfo.nativeLibraryDir),
                tmpDir = File(runtimeDir, "tmp"),
                libDir = File(runtimeDir, "lib"),
                cacheDir = context.cacheDir,
                marker = File(runtimeDir, ".bootstrap"),
            )
        }
    }
}
