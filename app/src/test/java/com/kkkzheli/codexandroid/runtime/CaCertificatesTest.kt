// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaCertificatesTest {

    @Test
    fun installed_only_when_bundle_contains_certificate_block() {
        val rootfs = Files.createTempDirectory("codex-ca-test").toFile()
        val bundle = File(rootfs, CaCertificates.GUEST_PATH)

        assertFalse(CaCertificates.isInstalled(rootfs))

        bundle.parentFile?.mkdirs()
        bundle.writeText("")
        assertFalse(CaCertificates.isInstalled(rootfs))

        bundle.writeText("not a certificate\n")
        assertFalse(CaCertificates.isInstalled(rootfs))

        bundle.writeText("-----BEGIN CERTIFICATE-----\nMIIB\n-----END CERTIFICATE-----\n")
        assertTrue(CaCertificates.isInstalled(rootfs))
    }

    @Test
    fun guest_path_is_the_one_codex_reads_from_ssl_cert_file() {
        assertEquals("etc/ssl/certs/ca-certificates.crt", CaCertificates.GUEST_PATH)
    }
}
