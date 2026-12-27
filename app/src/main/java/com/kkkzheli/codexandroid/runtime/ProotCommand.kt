// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import java.io.File

data class ProotPaths(
    val rootfs: File,
    val workspace: File,
    val nativeLibDir: File,
    val tmpDir: File,
    val libDir: File,
)

data class ProcessSpec(
    val argv: List<String>,
    val env: Map<String, String>,
)

object ProotCommand {
    const val CODEX_DIR = "/usr/local/lib/codex/vendor/aarch64-unknown-linux-musl"
    const val CODEX_BIN = "$CODEX_DIR/bin/codex"

    private const val GUEST_PATH =
        "$CODEX_DIR/bin:$CODEX_DIR/codex-path:$CODEX_DIR/codex-resources:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

    fun build(
        paths: ProotPaths,
        guestCommand: List<String>,
        guestEnv: Map<String, String> = emptyMap(),
    ): ProcessSpec {
        val env = linkedMapOf(
            "HOME" to "/root",
            "USER" to "root",
            "TERM" to "xterm-256color",
            "LANG" to "C.UTF-8",
            "LC_ALL" to "C.UTF-8",
            "PATH" to GUEST_PATH,
            "SSL_CERT_FILE" to "/etc/ssl/certs/ca-certificates.crt",
            "CODEX_HOME" to "/root/.codex",
        )
        env.putAll(guestEnv)

        val prootBinary = File(paths.nativeLibDir, "libproot.so").absolutePath
        val argv = buildList {
            add(prootBinary)
            add("--link2symlink")
            add("-0")
            add("-r")
            add(paths.rootfs.absolutePath)
            add("-b")
            add("/dev")
            add("-b")
            add("/proc")
            add("-b")
            add("/sys")
            add("-b")
            add("${paths.workspace.absolutePath}:/root/workspace")
            add("-w")
            add("/root/workspace")
            add("/usr/bin/env")
            add("-i")
            env.forEach { (key, value) -> add("$key=$value") }
            addAll(guestCommand)
        }

        val processEnv = linkedMapOf(
            "PROOT_LOADER" to File(paths.nativeLibDir, "libproot_loader.so").absolutePath,
            "PROOT_TMP_DIR" to paths.tmpDir.absolutePath,
            "LD_LIBRARY_PATH" to paths.libDir.absolutePath,
            "HOME" to paths.tmpDir.absolutePath,
        )

        return ProcessSpec(argv = argv, env = processEnv)
    }

    fun appServer(
        paths: ProotPaths,
        proxyUrl: String? = null,
        guestEnv: Map<String, String> = emptyMap(),
        extraArgs: List<String> = emptyList(),
    ): ProcessSpec = build(
        paths,
        listOf(CODEX_BIN) + extraArgs + listOf("app-server", "--listen", "stdio://"),
        proxyEnv(proxyUrl) + guestEnv,
    )

    fun shell(paths: ProotPaths, script: String): ProcessSpec =
        build(paths, listOf("/bin/sh", "-c", script))

    fun proxyEnv(proxyUrl: String?): Map<String, String> {
        val url = proxyUrl?.trim().orEmpty()
        if (url.isEmpty()) return emptyMap()
        return linkedMapOf(
            "HTTPS_PROXY" to url,
            "HTTP_PROXY" to url,
            "ALL_PROXY" to url,
            "NO_PROXY" to "localhost,127.0.0.1",
        )
    }
}
