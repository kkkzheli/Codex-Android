// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import android.content.Context
import android.content.pm.PackageManager
import com.kkkzheli.codexandroid.BuildConfig
import java.security.MessageDigest

/**
 * kkkzheli tamper guard.
 * Release APKs are signed with the private kkkzheli release key; at startup the running app
 * re-hashes its own signing certificate and refuses to start if the APK was re-signed or patched.
 * Debug builds carry an empty fingerprint and skip the check.
 */
object KkkzheliIntegrity {
    const val WATERMARK = BuildConfig.APP_AUTHOR

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Suppress("DEPRECATION")
    fun actualCertSha256(context: Context): String? = runCatching {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        val signers = info.signingInfo?.apkContentsSigners
        signers?.firstOrNull()?.toByteArray()?.let { sha256Hex(it) }
    }.getOrNull()

    fun isIntact(context: Context): Boolean {
        val expected = BuildConfig.EXPECTED_CERT_SHA256
        if (expected.isBlank()) return true
        return actualCertSha256(context).equals(expected, ignoreCase = true)
    }
}
