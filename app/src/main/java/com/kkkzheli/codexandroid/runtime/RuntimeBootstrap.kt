// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import com.kkkzheli.codexandroid.app.L10n
import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RuntimeBootstrap(
    private val context: Context,
    private val paths: RuntimePaths,
) {
    private val runner = ProcessRunner()

    suspend fun prepare(onStep: (String) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            onStep(L10n.t("检查运行环境", "檢查執行環境", "Checking runtime"))
            if (BootstrapMarker.isReady(paths.marker, paths.rootfs)) {
                // The active network may have changed since first launch; refresh DNS.
                writeResolvConf()
                ensureCaCertificates(onStep)
                onStep(L10n.t("运行环境已就绪", "執行環境已就緒", "Runtime ready"))
                return@withContext Result.success(Unit)
            }

            val preserveDir = File(paths.runtimeDir, "rootfs-preserve")
            if (!RootfsPreserve.hasSnapshot(preserveDir)) {
                RootfsPreserve.snapshot(paths.rootfs, preserveDir)
            }
            prepareDirectories()
            copyProotLibraries()
            extractRootfs(onStep)
            extractCodex(onStep)
            prepareRuntimeConfig(onStep)
            ensureCaCertificates(onStep)
            RootfsPreserve.restore(preserveDir, paths.rootfs)
            RootfsPreserve.clear(preserveDir)
            writeMarker()
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun prepareDirectories() {
        paths.runtimeDir.mkdirs()
        paths.tmpDir.mkdirs()
        paths.libDir.mkdirs()
        // Not ready means a first run or an interrupted extraction. Extract into a clean
        // rootfs: re-extracting over an existing Debian tree makes toybox tar fail on hardlinks.
        if (paths.rootfs.exists()) {
            deleteRecursively(paths.rootfs)
        }
        paths.rootfs.mkdirs()
    }

    private fun copyProotLibraries() {
        val required = listOf("libproot.so", "libproot_loader.so", "libtalloc_impl.so", "libandroid_shmem.so")
        val missing = required.filter { !File(paths.nativeLibDir, it).isFile }
        if (missing.isNotEmpty()) {
            throw IOException("Native runtime libraries missing from APK: $missing")
        }
        File(paths.nativeLibDir, "libtalloc_impl.so")
            .copyTo(File(paths.libDir, "libtalloc.so.2"), overwrite = true)
        File(paths.nativeLibDir, "libandroid_shmem.so")
            .copyTo(File(paths.libDir, "libandroid-shmem.so"), overwrite = true)
    }

    private suspend fun extractRootfs(onStep: (String) -> Unit) {
        onStep(L10n.t("解压 Debian 根文件系统", "解壓縮 Debian 根檔案系統", "Extracting Debian root filesystem"))
        val archive = File(paths.cacheDir, "bootstrap-rootfs.tgz")
        try {
            copyAsset("runtime/debian-rootfs.tgz", archive)
            extractArchive(archive, paths.rootfs)
            if (!File(paths.rootfs, "bin/sh").exists()) {
                throw IOException("Debian rootfs extraction produced no /bin/sh")
            }
        } finally {
            archive.delete()
        }
    }

    private suspend fun extractCodex(onStep: (String) -> Unit) {
        onStep(L10n.t("解压 Codex 0.180.0", "解壓縮 Codex 0.180.0", "Extracting Codex 0.180.0"))
        val archive = File(paths.cacheDir, "bootstrap-codex.tgz")
        val extractDir = File(paths.rootfs, "usr/local/lib/codex-extract")
        try {
            copyAsset("runtime/codex-0.180.0-linux-arm64.tgz", archive)
            deleteRecursively(extractDir)
            extractArchive(archive, extractDir)

            val packageDir = File(extractDir, "package")
            if (!packageDir.isDirectory) {
                throw IOException("Codex archive did not contain package/")
            }
            val targetDir = File(paths.rootfs, "usr/local/lib/codex")
            deleteRecursively(targetDir)
            targetDir.parentFile?.mkdirs()
            if (!packageDir.renameTo(targetDir)) {
                throw IOException("Could not move Codex runtime into ${targetDir.absolutePath}")
            }
        } finally {
            archive.delete()
            deleteRecursively(extractDir)
        }

        val codexRoot = File(paths.rootfs, "usr/local/lib/codex")
        val executables = listOf(
            "bin/codex",
            "bin/codex-code-mode-host",
            "codex-path/rg",
            "codex-resources/bwrap",
            "codex-resources/voice/bin/codex-voice-host",
        )
        for (relative in executables) {
            val file = File(codexRoot, "vendor/aarch64-unknown-linux-musl/$relative")
            if (file.isFile) file.setExecutable(true, false)
        }
        val codexBin = File(paths.rootfs, ProotCommand.CODEX_BIN.removePrefix("/"))
        if (!codexBin.isFile) {
            throw IOException("Codex binary missing at ${ProotCommand.CODEX_BIN}")
        }
        codexBin.setExecutable(true, false)
    }

    private suspend fun prepareRuntimeConfig(onStep: (String) -> Unit) {
        onStep(L10n.t("准备运行配置", "準備執行設定", "Preparing runtime config"))
        File(paths.rootfs, "root/.codex").mkdirs()
        paths.workspace.mkdirs()
        for (directory in listOf("dev", "proc", "sys", "tmp", "etc")) {
            File(paths.rootfs, directory).mkdirs()
        }
        writeResolvConf()
    }

    private fun ensureCaCertificates(onStep: (String) -> Unit) {
        if (CaCertificates.isInstalled(paths.rootfs)) return
        onStep(L10n.t("安装 CA 证书", "安裝 CA 憑證", "Installing CA certificates"))
        val bundle = File(paths.rootfs, CaCertificates.GUEST_PATH)
        bundle.parentFile?.mkdirs()
        copyAsset(CaCertificates.ASSET_PATH, bundle)
        if (!CaCertificates.isInstalled(paths.rootfs)) {
            throw IOException("CA bundle missing from APK: ${CaCertificates.ASSET_PATH}")
        }
    }

    private suspend fun writeResolvConf() {
        val raw = mutableListOf<String>()
        for (property in listOf("net.dns1", "net.dns2", "net.dns3")) {
            raw += runner.run(listOf("/system/bin/getprop", property), timeoutMs = 5_000).stdout
        }
        File(paths.rootfs, "etc/resolv.conf").writeText(ResolvConf.render(ResolvConf.servers(raw)))
    }

    private fun writeMarker() {
        val temporary = File(paths.marker.parentFile, ".bootstrap.tmp")
        temporary.writeText(BootstrapMarker.REVISION + "\n")
        if (paths.marker.exists()) paths.marker.delete()
        if (!temporary.renameTo(paths.marker)) {
            temporary.copyTo(paths.marker, overwrite = true)
            temporary.delete()
        }
    }

    private suspend fun extractArchive(archive: File, targetDir: File) {
        targetDir.mkdirs()
        val result = runner.run(
            argv = listOf(
                "/system/bin/tar",
                "-xzf",
                archive.absolutePath,
                "-C",
                targetDir.absolutePath,
            ),
            timeoutMs = 240_000,
        )
        if (result.exitCode != 0) {
            // Toybox tar has no --no-same-owner and exits 1 when it cannot chown files
            // extracted as an unprivileged Android app. Only those warnings are benign;
            // a real failure (truncated archive, I/O error) still has other stderr lines.
            val fatalLines = result.stderr
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .filterNot { CHOWN_WARNING.matches(it) }
                .toList()
            if (fatalLines.isNotEmpty()) {
                throw IOException(
                    "tar failed with exit ${result.exitCode}: ${fatalLines.joinToString("\n").takeLast(2048)}",
                )
            }
        }
    }

    private fun copyAsset(assetPath: String, destination: File) {
        destination.parentFile?.mkdirs()
        context.assets.open(assetPath).use { input ->
            FileOutputStream(destination).use { output ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
            }
        }
    }

    private fun deleteRecursively(file: File) {
        if (!file.exists()) return
        file.walkBottomUp().forEach { entry ->
            runCatching { entry.delete() }
        }
    }

    companion object {
        private val CHOWN_WARNING = Regex("^tar: chown .*: (Operation not permitted|Permission denied)$")
    }
}
