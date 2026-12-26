// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import java.io.File

object CaCertificates {
    // Codex's TLS stack reads this path via SSL_CERT_FILE (set in ProotCommand).
    const val GUEST_PATH = "etc/ssl/certs/ca-certificates.crt"
    const val ASSET_PATH = "runtime/cacert.pem"

    private const val PEM_MARKER = "-----BEGIN CERTIFICATE-----"

    fun isInstalled(rootfs: File): Boolean {
        val bundle = File(rootfs, GUEST_PATH)
        if (!bundle.isFile || bundle.length() == 0L) return false
        return runCatching { bundle.readText().contains(PEM_MARKER) }.getOrDefault(false)
    }
}
