// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.kkkzheli.codexandroid.logs.AppLog

/**
 * Keeps the kzlphoneuse accessibility service alive across OEM "clean background" kills.
 *
 * Android / HyperOS strips an app's accessibility service when the package is force-stopped or
 * cleared from recents. The system accepts the service back as soon as the app can write
 * [Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES]; that needs the one-time ADB grant
 * `WRITE_SECURE_SETTINGS` (shown in the accessibility guide). With it, [ensureEnabled] restores
 * the service automatically from a foreground guard service, alarms and boot broadcasts.
 */
object AccessibilityKeeper {
    const val PREFS_NAME = "codex_settings"
    const val KEY_GUARD_ENABLED = "accessibility_guard_enabled"

    /**
     * Returns [existing] with our service component appended when missing. Handles both the full
     * `pkg/full.class` and the short `pkg/.short.Class` forms without duplicating entries.
     */
    fun withServiceEnabled(existing: String?, packageName: String, className: String): String {
        val target = componentId(packageName, className)
        val entries = existing.orEmpty()
            .split(':')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        fun isOurs(entry: String): Boolean {
            if (entry == target) return true
            val slash = entry.indexOf('/')
            if (slash <= 0) return false
            val pkg = entry.substring(0, slash)
            var cls = entry.substring(slash + 1)
            if (cls.startsWith(".")) cls = pkg + cls
            return pkg == packageName && cls == className
        }
        // Keep the first entry for our service (either form) and drop duplicate spellings.
        var seenOurs = false
        val deduped = entries.filter { entry ->
            if (!isOurs(entry)) return@filter true
            if (seenOurs) return@filter false
            seenOurs = true
            true
        }
        return if (seenOurs) deduped.joinToString(":") else (entries + target).joinToString(":")
    }

    fun componentId(packageName: String, className: String): String = "$packageName/$className"

    fun adbGrantCommand(packageName: String): String =
        "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"

    fun isGuardEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_GUARD_ENABLED, false)

    fun setGuardEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GUARD_ENABLED, enabled)
            .apply()
    }

    fun canWriteSecureSettings(context: Context): Boolean = runCatching {
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /**
     * Re-adds the Codex accessibility service to the system's enabled list when it was stripped.
     * Returns true when the service is already enabled or the write succeeded.
     */
    fun ensureEnabled(context: Context): Boolean {
        if (AccessibilityStatus.isEnabled(context)) return true
        if (!canWriteSecureSettings(context)) return false
        return runCatching {
            val app = context.applicationContext
            val component = AccessibilityStatus.serviceComponent(app)
            val resolver = app.contentResolver
            val existing = runCatching {
                Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            }.getOrNull()
            val updated = withServiceEnabled(existing, component.packageName, component.className)
            val okList = Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
            val okEnabled = Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            AppLog.log("INFO", "accessibility", "Auto-restored accessibility service (list=$okList enabled=$okEnabled)")
            okList || okEnabled
        }.onFailure { error ->
            AppLog.log("WARN", "accessibility", "Failed to restore accessibility service: ${error.message ?: error}")
        }.getOrDefault(false)
    }

    /** On foreground: re-enable the service when the guard is on and make sure the guard runs. */
    fun onForeground(context: Context) {
        val app = context.applicationContext
        if (!isGuardEnabled(app)) return
        ensureEnabled(app)
        AccessibilityGuardService.start(app)
    }
}
