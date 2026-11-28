package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R

/**
 * Local notification engine for mindful screen-time limit reminders.
 * Encourages intentional pauses when users approach or reach their daily short-form video budget.
 */
object OxamNotificationHelper {

    const val CHANNEL_ID = "oxam_mindful_alerts"
    const val NOTIFICATION_ID_LIMIT_ALERT = 4001
    const val NOTIFICATION_ID_RECOVERY_ALERT = 4002

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Mindful Screen-Time Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts you when approaching your daily social & reel screen-time limit or protection status changes."
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    /**
     * Dispatches a recovery/protection status notification when protection stops unexpectedly
     * or required permissions are revoked. Returns true if posted, false if permission is missing.
     */
    fun postRecoveryAlertNotification(
        context: Context,
        title: String,
        body: String
    ): Boolean {
        if (!OxamPermissionChecker.hasNotificationPermission(context)) {
            return false
        }
        ensureChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_RECOVERY_ALERT,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_oxam)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_RECOVERY_ALERT, notification)
            true
        }.getOrDefault(false)
    }

    /**
     * Dispatches a mindful local notification when [OxamPermissionChecker.hasNotificationPermission] is granted.
     * Returns true if posted to the system tray, false if notification permission is missing or blocked.
     */
    fun postLimitApproachingNotification(
        context: Context,
        usedMinutes: Int,
        dailyLimitMinutes: Int,
        blockedReelsToday: Int
    ): Boolean {
        if (!OxamPermissionChecker.hasNotificationPermission(context)) {
            return false
        }
        ensureChannel(context)

        val safeLimit = dailyLimitMinutes.coerceAtLeast(1)
        val percentage = ((usedMinutes * 100) / safeLimit).coerceIn(1, 100)
        val remaining = (safeLimit - usedMinutes).coerceAtLeast(0)

        val title = if (usedMinutes >= safeLimit) {
            "Daily Limit Reached (${usedMinutes}m / ${safeLimit}m)"
        } else {
            "Mindful Check-In • ${percentage}% of Daily Limit"
        }

        val body = if (usedMinutes >= safeLimit) {
            "You've reached your ${safeLimit}m budget. Oxam blocked $blockedReelsToday reels today — tap to lock in."
        } else {
            "Only ${remaining}m left in today's ${safeLimit}m budget. Stay intentional — $blockedReelsToday reels blocked so far."
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_LIMIT_ALERT,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_oxam)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_LIMIT_ALERT, notification)
            true
        }.getOrDefault(false)
    }
}
