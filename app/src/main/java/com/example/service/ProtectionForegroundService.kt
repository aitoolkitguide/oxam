package com.example.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.session.ProtectionSessionManager
import com.example.session.ProtectionSessionSnapshot
import com.example.session.ProtectionSessionState

/**
 * Persistent Foreground Service (`specialUse`) backing active Oxam protection sessions.
 *
 * Truthfully reflects whether the protection engine is ACTIVE, PREPARING, or DEGRADED,
 * handles Android 12+ [ForegroundServiceStartNotAllowedException] safely, and handles
 * Android 15+ [onTimeout] cleanly.
 */
class ProtectionForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val session = ProtectionSessionManager.reconcileFromStore(applicationContext)
        if (!session.isLiveSession) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildSessionNotification(applicationContext, session)
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)

        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForegroundCompat()
        stopSelf()
    }

    private fun stopForegroundCompat() {
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    companion object {
        const val CHANNEL_ID = "oxam_protection_session"
        const val NOTIFICATION_ID = 4101
        private const val ACTION_SYNC = "com.example.action.SYNC_PROTECTION_FGS"
        private const val ACTION_STOP = "com.example.action.STOP_PROTECTION_FGS"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Active Focus Protection",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Persistent status indicator while an Oxam focus protection session is running."
                        setShowBadge(false)
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }

        fun buildSessionNotification(
            context: Context,
            session: ProtectionSessionSnapshot
        ): Notification {
            ensureChannel(context)
            val title = when (session.state) {
                ProtectionSessionState.ACTIVE -> "Oxam Protection Active"
                ProtectionSessionState.PREPARING -> "Oxam Protection Starting..."
                ProtectionSessionState.DEGRADED -> "Oxam Protection Paused (Action Needed)"
                ProtectionSessionState.RECOVERING -> "Oxam Recovering Service..."
                else -> "Oxam Focus Guard"
            }
            val body = when (session.state) {
                ProtectionSessionState.ACTIVE -> "Blocking distracting short-form feeds locally."
                ProtectionSessionState.PREPARING -> "Waiting for Accessibility Service to bind."
                ProtectionSessionState.DEGRADED,
                ProtectionSessionState.RECOVERING -> session.degradedReason
                    ?: "Protection service interrupted — tap to restore."
                else -> "Focus guard standby."
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_oxam)
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(session.isLiveSession)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(pendingIntent)
                .build()
        }

        fun startOrUpdate(
            context: Context,
            @Suppress("UNUSED_PARAMETER") session: ProtectionSessionSnapshot
        ): Boolean {
            val appCtx = context.applicationContext ?: context
            ensureChannel(appCtx)
            val intent = Intent(appCtx, ProtectionForegroundService::class.java).apply {
                action = ACTION_SYNC
            }
            return try {
                ContextCompat.startForegroundService(appCtx, intent)
                true
            } catch (e: Exception) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    e is ForegroundServiceStartNotAllowedException
                ) {
                    false
                } else {
                    false
                }
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext ?: context
            runCatching {
                appCtx.stopService(Intent(appCtx, ProtectionForegroundService::class.java))
            }
        }
    }
}
