// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProotCommandTest {

    private val paths = ProotPaths(
        rootfs = File("/data/test/rootfs"),
        workspace = File("/data/test/rootfs/root/workspace"),
        nativeLibDir = File("/data/test/native"),
        tmpDir = File("/data/test/tmp"),
        libDir = File("/data/test/lib"),
    )

    private fun assertContainsInOrder(argv: List<String>, expected: List<String>) {
        var index = 0
        for (item in expected) {
            val found = argv.subList(index, argv.size).indexOf(item)
            assertTrue("missing or out of order: '$item' in $argv", found >= 0)
            index += found + 1
        }
    }

    @Test
    fun build_includes_rootfs_binds_and_env() {
        val spec = ProotCommand.build(paths, listOf("/bin/true"))

        assertEquals(File(paths.nativeLibDir, "libproot.so").absolutePath, spec.argv[0])
        assertContainsInOrder(
            spec.argv,
            listOf(
                "--link2symlink",
                "-0",
                "-r",
                paths.rootfs.absolutePath,
                "-b",
                "/dev",
                "-b",
                "/proc",
                "-b",
                "/sys",
                "-b",
                "${paths.workspace.absolutePath}:/root/workspace",
                "-w",
                "/root/workspace",
                "/usr/bin/env",
                "-i",
                "HOME=/root",
                "PATH=${ProotCommand.CODEX_DIR}/bin:${ProotCommand.CODEX_DIR}/codex-path:${ProotCommand.CODEX_DIR}/codex-resources:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                "SSL_CERT_FILE=/etc/ssl/certs/ca-certificates.crt",
                "CODEX_HOME=/root/.codex",
                "/bin/true",
            ),
        )
    }

    @Test
    fun app_server_runs_codex_over_stdio() {
        val spec = ProotCommand.appServer(paths)

        assertEquals(
            listOf(ProotCommand.CODEX_BIN, "app-server", "--listen", "stdio://"),
            spec.argv.takeLast(4),
        )
    }

    @Test
    fun app_server_extra_args_precede_subcommand() {
        val spec = ProotCommand.appServer(paths, extraArgs = listOf("-c", "features.apps=false"))

        assertEquals(
            listOf(ProotCommand.CODEX_BIN, "-c", "features.apps=false", "app-server", "--listen", "stdio://"),
            spec.argv.takeLast(6),
        )
    }

    @Test
    fun env_points_proot_at_loader_tmp_and_libs() {
        val spec = ProotCommand.build(paths, listOf("/bin/true"))

        assertEquals(File(paths.nativeLibDir, "libproot_loader.so").absolutePath, spec.env["PROOT_LOADER"])
        assertEquals(paths.tmpDir.absolutePath, spec.env["PROOT_TMP_DIR"])
        assertEquals(paths.libDir.absolutePath, spec.env["LD_LIBRARY_PATH"])
    }

    @Test
    fun shell_wraps_script_in_sh() {
        val spec = ProotCommand.shell(paths, "echo PROOT_OK")

        assertEquals(listOf("/bin/sh", "-c", "echo PROOT_OK"), spec.argv.takeLast(3))
    }

    @Test
    fun app_server_with_proxy_injects_proxy_env() {
        val spec = ProotCommand.appServer(paths, proxyUrl = "http://127.0.0.1:8080")

        assertTrue(spec.argv.contains("HTTPS_PROXY=http://127.0.0.1:8080"))
        assertTrue(spec.argv.contains("HTTP_PROXY=http://127.0.0.1:8080"))
        assertTrue(spec.argv.contains("ALL_PROXY=http://127.0.0.1:8080"))
        assertTrue(spec.argv.contains("NO_PROXY=localhost,127.0.0.1"))
    }

    @Test
    fun app_server_without_proxy_or_blank_proxy_has_no_proxy_env() {
        val noProxy = ProotCommand.appServer(paths)
        val blankProxy = ProotCommand.appServer(paths, proxyUrl = "   ")

        assertTrue(noProxy.argv.none { it.startsWith("HTTPS_PROXY=") || it.startsWith("ALL_PROXY=") })
        assertTrue(blankProxy.argv.none { it.startsWith("HTTPS_PROXY=") || it.startsWith("ALL_PROXY=") })
    }
}
