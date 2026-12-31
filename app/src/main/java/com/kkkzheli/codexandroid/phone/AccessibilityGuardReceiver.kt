// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kkkzheli.codexandroid.logs.AppLog

/**
 * Receives boot / package-replaced / guard-wake broadcasts and restores the accessibility
 * service + foreground guard when the user opted into automatic recovery.
 */
class AccessibilityGuardReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        if (!AccessibilityKeeper.isGuardEnabled(app)) return
        val action = intent?.action ?: "intent"
        val restored = AccessibilityKeeper.ensureEnabled(app)
        AppLog.log("INFO", "accessibility", "Guard receiver $action: restored=$restored")
        AccessibilityGuardService.start(app)
    }
}
