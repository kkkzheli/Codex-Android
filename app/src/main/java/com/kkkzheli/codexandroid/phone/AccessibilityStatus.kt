// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Read-only helpers for checking whether the kzlphoneuse accessibility service is enabled. */
object AccessibilityStatus {
    fun serviceComponent(context: Context): ComponentName =
        ComponentName(context, CodexAccessibilityService::class.java)

    /**
     * Parses the colon-separated `enabled_accessibility_services` setting and reports whether
     * [component] is listed, matching either the flattened or short component form.
     */
    fun isServiceListed(enabledServices: String?, component: ComponentName): Boolean =
        isServiceListed(enabledServices, component.packageName, component.className)

    fun isServiceListed(enabledServices: String?, packageName: String, className: String): Boolean {
        if (enabledServices.isNullOrBlank()) return false
        return enabledServices.split(':').any { entry ->
            val slash = entry.trim().indexOf('/')
            if (slash <= 0) return@any false
            val pkg = entry.trim().substring(0, slash)
            var cls = entry.trim().substring(slash + 1)
            if (cls.startsWith(".")) cls = pkg + cls
            pkg == packageName && cls == className
        }
    }

    fun isEnabled(context: Context): Boolean {
        if (CodexAccessibilityService.instance != null) return true
        val resolver = context.contentResolver
        val enabled = runCatching {
            Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
        }.getOrDefault(0)
        if (enabled != 1) return false
        val services = runCatching {
            Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull()
        return isServiceListed(services, serviceComponent(context))
    }

    /**
     * Tries to open this service's dedicated accessibility details page first (Android 13+ and
     * some OEM builds), then falls back to the system accessibility service list.
     */
    fun openSettings(context: Context): Boolean {
        val component = serviceComponent(context)
        val detail = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra("android.provider.extra.ACCESSIBILITY_SERVICE_COMPONENT_NAME", component.flattenToString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(detail) }.isSuccess) return true
        val list = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(list) }.isSuccess
    }
}
