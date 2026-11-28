package com.example.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.security.OxamSecureStore
import com.example.session.ProtectionSession
import com.example.session.ProtectionSessionManager
import com.example.session.SessionLifecycleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ProtectionForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            tickerJob?.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val store = OxamSecureStore(applicationContext)
        val initialSession = store.readProtectionSession()
        val notification = buildNotificationForSession(initialSession)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val reconciled = ProtectionSessionManager.reconcileFromStore(applicationContext, store)
                if (!reconciled.isActiveOrOngoing) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(NOTIFICATION_ID, buildNotificationForSession(reconciled))
                delay(5_000L)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotificationForSession(session: ProtectionSession) =
        OxamNotificationHelper.buildForegroundSessionNotification(
            context = this,
            title = when (session.sessionStatus) {
                SessionLifecycleState.DEGRADED -> "Oxam Protection Degraded"
                SessionLifecycleState.RECOVERING -> "Oxam Strict Recovery Cooldown"
                else -> if (session.strictModeEnabled) "Oxam Strict Mode Active" else "Oxam Protection Active"
            },
            subtitle = formatCountdownSubtitle(session)
        )

    private fun formatCountdownSubtitle(session: ProtectionSession): String {
        if (session.sessionStatus == SessionLifecycleState.DEGRADED) {
            return session.failureReason ?: "Accessibility disconnected — tap to restore"
        }
        val remainingSeconds = ProtectionSessionManager.computeRemainingSeconds(session)
        val mins = (remainingSeconds / 60L).coerceAtLeast(0L)
        val secs = remainingSeconds % 60L
        val timeText = String.format("%02d:%02d", mins, secs)
        return "$timeText left • ${session.selectedPackages.size} apps guarded"
    }

    companion object {
        private const val NOTIFICATION_ID = 7001
        private const val ACTION_START_OR_UPDATE = "com.example.action.START_OR_UPDATE_SHIELD"
        private const val ACTION_STOP = "com.example.action.STOP_SHIELD"

        fun startOrUpdate(context: Context, session: ProtectionSession) {
            val intent = Intent(context, ProtectionForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ProtectionForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }
        }
    }
}
