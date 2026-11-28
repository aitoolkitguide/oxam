package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

object OxamNotificationHelper {

    const val CHANNEL_SHIELD_TIMER = "oxam_shield_timer"
    const val CHANNEL_STATUS_ALERTS = "oxam_status_alerts"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val timerChannel = NotificationChannel(
            CHANNEL_SHIELD_TIMER,
            "Active Protection Session",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Displays live protection countdown while an Oxam focus session is active."
            setShowBadge(false)
        }
        val alertsChannel = NotificationChannel(
            CHANNEL_STATUS_ALERTS,
            "Protection Status Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Session completion, degraded protection, and recovery notifications."
        }
        manager.createNotificationChannel(timerChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    fun buildForegroundSessionNotification(
        context: Context,
        title: String,
        subtitle: String
    ): Notification {
        ensureChannels(context)
        val pendingIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_SHIELD_TIMER)
            .setSmallIcon(R.drawable.ic_stat_oxam)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    fun postSessionStatusNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (!OxamPermissionChecker.isNotificationPermissionGranted(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_STATUS_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_oxam)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(notificationId, notification)
    }
}
