// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.kkkzheli.codexandroid.MainActivity
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.logs.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Low-priority foreground guard for the kzlphoneuse accessibility service. When the one-time
 * WRITE_SECURE_SETTINGS grant is present it re-adds Codex to the system's enabled accessibility
 * list within a few seconds of an OEM "clean background" / force-stop stripping it.
 */
class AccessibilityGuardService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watchJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        watchJob?.cancel()
        watchJob = scope.launch {
            while (isActive) {
                if (!AccessibilityKeeper.isGuardEnabled(applicationContext)) {
                    stopSelf()
                    break
                }
                if (!AccessibilityStatus.isEnabled(applicationContext)) {
                    AccessibilityKeeper.ensureEnabled(applicationContext)
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AccessibilityKeeper.setGuardEnabled(applicationContext, false)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Swiping Codex from recents can kill the process; wake ourselves shortly after to
        // restore the accessibility entry and bring the guard back.
        if (AccessibilityKeeper.isGuardEnabled(applicationContext)) {
            scheduleWake(applicationContext, WAKE_DELAY_MS)
        }
    }

    override fun onDestroy() {
        watchJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL_ID, "Codex 无障碍守护", NotificationManager.IMPORTANCE_LOW).apply {
            description = "保持 kzlphoneuse 无障碍服务在清理后台后自动恢复"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val launch = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_codex_monochrome)
            .setContentTitle(L10n.t("Codex 无障碍守护中", "Codex 無障礙守護中", "Codex accessibility guard active"))
            .setContentText(
                L10n.t(
                    "清理后台后自动恢复无障碍权限（kzlphoneuse）",
                    "清理後台後自動恢復無障礙權限（kzlphoneuse）",
                    "Restores accessibility after background cleanup (kzlphoneuse)",
                ),
            )
            .setContentIntent(launch)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "accessibility_guard"
        const val NOTIFICATION_ID = 4202
        const val ACTION_STOP = "com.kkkzheli.codexandroid.action.ACCESSIBILITY_GUARD_STOP"
        const val ACTION_GUARD_WAKE = "com.kkkzheli.codexandroid.action.ACCESSIBILITY_GUARD_WAKE"
        const val POLL_INTERVAL_MS = 3_000L
        const val WAKE_DELAY_MS = 3_000L

        fun start(context: Context) {
            val app = context.applicationContext
            if (!AccessibilityKeeper.isGuardEnabled(app)) return
            runCatching {
                val intent = Intent(app, AccessibilityGuardService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.startForegroundService(intent)
                } else {
                    app.startService(intent)
                }
            }.onFailure { error ->
                AppLog.log("WARN", "accessibility", "Guard service start failed: ${error.message ?: error}")
            }
        }

        fun scheduleWake(context: Context, delayMs: Long) {
            runCatching {
                val app = context.applicationContext
                val alarm = app.getSystemService(AlarmManager::class.java) ?: return@runCatching
                val pending = PendingIntent.getBroadcast(
                    app,
                    0,
                    Intent(app, AccessibilityGuardReceiver::class.java).setAction(ACTION_GUARD_WAKE),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                alarm.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + delayMs,
                    pending,
                )
            }.onFailure { error ->
                AppLog.log("WARN", "accessibility", "Guard wake scheduling failed: ${error.message ?: error}")
            }
        }
    }
}
