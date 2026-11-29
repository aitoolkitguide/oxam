package com.example.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.diagnostics.CrashDiagnosticsManager
import com.example.diagnostics.DiagnosticCategory
import com.example.diagnostics.DiagnosticSeverity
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
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class ProtectionForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            tickerJob?.cancel()
            isRunning.set(false)
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        val store = OxamSecureStore(applicationContext)
        val initialSession = store.readProtectionSession()
        val notification = buildNotificationForSession(initialSession)

        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }

        if (startedForeground.isFailure) {
            val err = startedForeground.exceptionOrNull()
            isRunning.set(false)
            val reason = "Foreground timer notification could not start: ${err?.message ?: "OS restriction"}."
            CrashDiagnosticsManager.recordEvent(
                context = applicationContext,
                category = DiagnosticCategory.SERVICE_FAILURE,
                severity = DiagnosticSeverity.HIGH,
                source = "ProtectionForegroundService.onStartCommand",
                message = reason,
                throwable = err
            )
            OxamShieldRepository.markServiceDegraded(reason)
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning.set(true)

        if (!initialSession.isActiveOrOngoing) {
            isRunning.set(false)
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(5_000L)
                val reconciled = ProtectionSessionManager.reconcileFromStore(
                    context = applicationContext,
                    store = store,
                    syncForegroundService = false
                )
                if (!reconciled.isActiveOrOngoing) {
                    isRunning.set(false)
                    runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                    stopSelf()
                    break
                }
                runCatching {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    nm?.notify(NOTIFICATION_ID, buildNotificationForSession(reconciled))
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning.set(false)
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
        val timeText = String.format(Locale.US, "%02d:%02d", mins, secs)
        return "$timeText left • ${session.selectedPackages.size} apps guarded"
    }

    companion object {
        private const val NOTIFICATION_ID = 7001
        private const val ACTION_START_OR_UPDATE = "com.example.action.START_OR_UPDATE_SHIELD"
        private const val ACTION_STOP = "com.example.action.STOP_SHIELD"

        val isRunning = AtomicBoolean(false)

        fun startOrUpdate(context: Context, session: ProtectionSession): Boolean {
            if (!session.isActiveOrOngoing) return false
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, ProtectionForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
            }
            val result = runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }
            if (result.isFailure) {
                val err = result.exceptionOrNull()
                CrashDiagnosticsManager.recordEvent(
                    context = appCtx,
                    category = DiagnosticCategory.SERVICE_FAILURE,
                    severity = DiagnosticSeverity.HIGH,
                    source = "ProtectionForegroundService.startOrUpdate",
                    message = "Unable to start foreground protection service: ${err?.message ?: "Background launch restricted"}",
                    throwable = err
                )
                return false
            }
            return true
        }

        fun stop(context: Context) {
            isRunning.set(false)
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, ProtectionForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                appCtx.startService(intent)
            }
        }
    }
}
