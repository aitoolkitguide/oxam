package com.example.session

import android.content.Context
import android.os.SystemClock
import com.example.permission.PermissionId
import com.example.permission.PermissionSnapshot
import com.example.permission.PermissionState
import com.example.permission.SmartPermissionManager
import com.example.service.OxamNotificationHelper
import com.example.service.OxamShieldRepository
import com.example.service.ProtectionForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Centralized Failure Recovery Engine with bounded retries and exponential backoff.
 * Never enters infinite retry loops or silently fakes permission recovery.
 */
object RecoveryManager {

    const val MAX_RETRY_ATTEMPTS = 3
    private val BACKOFF_SCHEDULE_MS = longArrayOf(2_000L, 5_000L, 10_000L)

    private val _lastReport = MutableStateFlow<RecoveryReport?>(null)
    val lastReport: StateFlow<RecoveryReport?> = _lastReport.asStateFlow()

    private val attemptCounters = mutableMapOf<FailureReason, Int>()
    private var lastAttemptElapsedMs: Long = 0L

    fun computeBackoffMs(attemptNumber: Int): Long {
        if (attemptNumber <= 0) return BACKOFF_SCHEDULE_MS.first()
        val index = (attemptNumber - 1).coerceIn(0, BACKOFF_SCHEDULE_MS.lastIndex)
        return BACKOFF_SCHEDULE_MS[index]
    }

    @Synchronized
    fun diagnoseAndRecover(
        context: Context,
        reason: FailureReason? = null,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallClockMs: Long = System.currentTimeMillis(),
        permissionOverride: PermissionSnapshot? = null
    ): RecoveryReport {
        val ctx = context.applicationContext ?: context
        val snapshot = permissionOverride ?: SmartPermissionManager.inspect(ctx)
        val detectedReason = reason ?: inferPrimaryFailure(snapshot, ProtectionSessionManager.session.value)

        if (detectedReason == null) {
            attemptCounters.clear()
            val cleanReport = RecoveryReport(
                reason = FailureReason.APP_PROCESS_KILLED,
                relatedPermission = null,
                outcome = RecoveryOutcome.RECOVERED,
                attemptNumber = 0,
                maxAttempts = MAX_RETRY_ATTEMPTS,
                nextBackoffMillis = 0L,
                actionTaken = "All protection permissions and services verified healthy.",
                userExplanation = "Oxam protection engine is operating normally."
            )
            _lastReport.value = cleanReport
            return cleanReport
        }

        val currentAttempts = (attemptCounters[detectedReason] ?: 0) + 1
        val nextBackoff = computeBackoffMs(currentAttempts)

        if (currentAttempts > MAX_RETRY_ATTEMPTS) {
            val exhausted = RecoveryReport(
                reason = detectedReason,
                relatedPermission = relatedPermissionFor(detectedReason),
                outcome = RecoveryOutcome.EXHAUSTED,
                attemptNumber = currentAttempts,
                maxAttempts = MAX_RETRY_ATTEMPTS,
                nextBackoffMillis = 0L,
                actionTaken = "Stopped automatic retries after $MAX_RETRY_ATTEMPTS attempts; awaiting user action.",
                userExplanation = "${detectedReason.defaultExplanation} Manual user verification is required to resume."
            )
            _lastReport.value = exhausted
            return exhausted
        }

        attemptCounters[detectedReason] = currentAttempts
        lastAttemptElapsedMs = nowElapsedMs

        val report = executeRecoveryAction(
            context = ctx,
            reason = detectedReason,
            snapshot = snapshot,
            attempt = currentAttempts,
            nextBackoffMs = nextBackoff,
            nowElapsedMs = nowElapsedMs,
            nowWallClockMs = nowWallClockMs
        )
        _lastReport.value = report
        return report
    }

    private fun executeRecoveryAction(
        context: Context,
        reason: FailureReason,
        snapshot: PermissionSnapshot,
        attempt: Int,
        nextBackoffMs: Long,
        nowElapsedMs: Long,
        nowWallClockMs: Long
    ): RecoveryReport {
        return when (reason) {
            FailureReason.ACCESSIBILITY_RESTRICTED -> {
                ProtectionSessionManager.markDegraded(
                    context = context,
                    reason = reason,
                    detail = reason.defaultExplanation,
                    nowElapsedMs = nowElapsedMs,
                    nowWallClockMs = nowWallClockMs
                )
                RecoveryReport(
                    reason = reason,
                    relatedPermission = PermissionId.ACCESSIBILITY_SERVICE,
                    outcome = RecoveryOutcome.ACTION_REQUIRED,
                    attemptNumber = attempt,
                    maxAttempts = MAX_RETRY_ATTEMPTS,
                    nextBackoffMillis = nextBackoffMs,
                    actionTaken = "Detected Android 13+ Restricted Settings / sideload block; prepared App Info recovery guide.",
                    userExplanation = "Open Settings → Apps → Oxam → ⋮ → Allow restricted settings, confirm PIN/biometric, then enable Accessibility."
                )
            }

            FailureReason.ADVANCED_PROTECTION_BLOCKED -> {
                ProtectionSessionManager.markDegraded(
                    context = context,
                    reason = reason,
                    detail = reason.defaultExplanation,
                    nowElapsedMs = nowElapsedMs,
                    nowWallClockMs = nowWallClockMs
                )
                RecoveryReport(
                    reason = reason,
                    relatedPermission = PermissionId.ACCESSIBILITY_SERVICE,
                    outcome = RecoveryOutcome.ACTION_REQUIRED,
                    attemptNumber = attempt,
                    maxAttempts = MAX_RETRY_ATTEMPTS,
                    nextBackoffMillis = nextBackoffMs,
                    actionTaken = "Detected Android Advanced Protection or Device Policy restriction.",
                    userExplanation = reason.defaultExplanation
                )
            }

            FailureReason.ACCESSIBILITY_DISABLED -> {
                ProtectionSessionManager.markDegraded(
                    context = context,
                    reason = reason,
                    detail = reason.defaultExplanation,
                    nowElapsedMs = nowElapsedMs,
                    nowWallClockMs = nowWallClockMs
                )
                OxamNotificationHelper.postRecoveryAlertNotification(
                    context = context,
                    title = "Oxam Protection Paused",
                    body = "Accessibility Service was turned off. Tap to re-enable protection."
                )
                RecoveryReport(
                    reason = reason,
                    relatedPermission = PermissionId.ACCESSIBILITY_SERVICE,
                    outcome = RecoveryOutcome.ACTION_REQUIRED,
                    attemptNumber = attempt,
                    maxAttempts = MAX_RETRY_ATTEMPTS,
                    nextBackoffMillis = nextBackoffMs,
                    actionTaken = "Marked active session DEGRADED and notified user to re-enable Accessibility.",
                    userExplanation = "Re-enable Oxam in Android Accessibility Settings to resume protection."
                )
            }

            FailureReason.ACCESSIBILITY_DISCONNECTED -> {
                ProtectionSessionManager.markRecovering(
                    context = context,
                    attempt = attempt,
                    detail = "Accessibility service disconnected; checking OS binding (attempt $attempt/$MAX_RETRY_ATTEMPTS).",
                    nowElapsedMs = nowElapsedMs,
                    nowWallClockMs = nowWallClockMs
                )
                val reconnected = OxamShieldRepository.telemetry.value.isServiceOperational
                if (reconnected) {
                    ProtectionSessionManager.onAccessibilityServiceConnected(context, nowElapsedMs, nowWallClockMs)
                    RecoveryReport(
                        reason = reason,
                        relatedPermission = PermissionId.ACCESSIBILITY_SERVICE,
                        outcome = RecoveryOutcome.RECOVERED,
                        attemptNumber = attempt,
                        maxAttempts = MAX_RETRY_ATTEMPTS,
                        nextBackoffMillis = 0L,
                        actionTaken = "Accessibility service rebound and verified operational.",
                        userExplanation = "Oxam protection resumed automatically."
                    )
                } else {
                    OxamNotificationHelper.postRecoveryAlertNotification(
                        context = context,
                        title = "Oxam Service Interrupted",
                        body = "Android stopped Oxam's protection service. Tap to inspect battery & accessibility status."
                    )
                    RecoveryReport(
                        reason = reason,
                        relatedPermission = PermissionId.ACCESSIBILITY_SERVICE,
                        outcome = RecoveryOutcome.ACTION_REQUIRED,
                        attemptNumber = attempt,
                        maxAttempts = MAX_RETRY_ATTEMPTS,
                        nextBackoffMillis = nextBackoffMs,
                        actionTaken = "Transitioned session to RECOVERING; awaiting OS rebind or user toggle.",
                        userExplanation = "Disable battery optimization for Oxam and toggle Accessibility OFF/ON if Android killed the service."
                    )
                }
            }

            FailureReason.USAGE_ACCESS_REVOKED -> RecoveryReport(
                reason = reason,
                relatedPermission = PermissionId.USAGE_ACCESS,
                outcome = RecoveryOutcome.ACTION_REQUIRED,
                attemptNumber = attempt,
                maxAttempts = MAX_RETRY_ATTEMPTS,
                nextBackoffMillis = nextBackoffMs,
                actionTaken = "Identified revoked Usage Access permission.",
                userExplanation = "Grant Usage Access for Oxam in Settings so foreground app verification remains reliable."
            )

            FailureReason.DISPLAY_OVER_OTHER_APPS_REVOKED -> RecoveryReport(
                reason = reason,
                relatedPermission = PermissionId.DISPLAY_OVER_OTHER_APPS,
                outcome = RecoveryOutcome.RECOVERED,
                attemptNumber = attempt,
                maxAttempts = MAX_RETRY_ATTEMPTS,
                nextBackoffMillis = 0L,
                actionTaken = "Confirmed Oxam operates without requiring overlay permission.",
                userExplanation = "Overlay permission is not required on this build."
            )

            FailureReason.FOREGROUND_SERVICE_STOPPED -> {
                val session = ProtectionSessionManager.session.value
                val started = if (session.isLiveSession) {
                    ProtectionForegroundService.startOrUpdate(context, session)
                } else false
                RecoveryReport(
                    reason = reason,
                    relatedPermission = PermissionId.FOREGROUND_SERVICE,
                    outcome = if (started) RecoveryOutcome.RECOVERED else RecoveryOutcome.ACTION_REQUIRED,
                    attemptNumber = attempt,
                    maxAttempts = MAX_RETRY_ATTEMPTS,
                    nextBackoffMillis = if (started) 0L else nextBackoffMs,
                    actionTaken = if (started) {
                        "Restarted ProtectionForegroundService."
                    } else {
                        "OS blocked background foreground-service launch; open Oxam app to resume."
                    },
                    userExplanation = if (started) {
                        "Foreground monitor restored."
                    } else {
                        "Open Oxam to restore background monitoring (Android restricted background FGS start)."
                    }
                )
            }

            FailureReason.APP_PROCESS_KILLED,
            FailureReason.DEVICE_REBOOTED -> {
                val reconciled = ProtectionSessionManager.reconcileFromStore(
                    context = context,
                    nowElapsedMs = nowElapsedMs,
                    nowWallClockMs = nowWallClockMs,
                    isPostReboot = reason == FailureReason.DEVICE_REBOOTED,
                    permissionOverride = snapshot
                )
                val recovered = reconciled.state == ProtectionSessionState.ACTIVE ||
                    reconciled.state == ProtectionSessionState.COMPLETED
                RecoveryReport(
                    reason = reason,
                    relatedPermission = PermissionId.ACCESSIBILITY_SERVICE,
                    outcome = if (recovered) RecoveryOutcome.RECOVERED else RecoveryOutcome.ACTION_REQUIRED,
                    attemptNumber = attempt,
                    maxAttempts = MAX_RETRY_ATTEMPTS,
                    nextBackoffMillis = if (recovered) 0L else nextBackoffMs,
                    actionTaken = "Reconciled encrypted session state (${reconciled.state.name}).",
                    userExplanation = reconciled.degradedReason ?: "Session state restored accurately."
                )
            }

            FailureReason.BATTERY_RESTRICTED,
            FailureReason.OEM_BACKGROUND_RESTRICTION -> RecoveryReport(
                reason = reason,
                relatedPermission = PermissionId.BATTERY_OPTIMIZATION,
                outcome = RecoveryOutcome.ACTION_REQUIRED,
                attemptNumber = attempt,
                maxAttempts = MAX_RETRY_ATTEMPTS,
                nextBackoffMillis = nextBackoffMs,
                actionTaken = "Prepared ${snapshot.oemFamily.displayName} battery/autostart exemption steps.",
                userExplanation = snapshot.oemGuidance.manualSteps.firstOrNull() ?: reason.defaultExplanation
            )

            FailureReason.SETTINGS_UNAVAILABLE -> RecoveryReport(
                reason = reason,
                relatedPermission = null,
                outcome = RecoveryOutcome.ACTION_REQUIRED,
                attemptNumber = attempt,
                maxAttempts = MAX_RETRY_ATTEMPTS,
                nextBackoffMillis = nextBackoffMs,
                actionTaken = "Resolved fallback App Info / System Settings intent.",
                userExplanation = "Use the manual steps shown on screen inside Android System Settings."
            )

            FailureReason.INVALID_OR_EXPIRED_SESSION -> {
                val reset = ProtectionSessionManager.resetToIdle(context)
                RecoveryReport(
                    reason = reason,
                    relatedPermission = null,
                    outcome = if (reset.state == ProtectionSessionState.IDLE) RecoveryOutcome.RECOVERED else RecoveryOutcome.FAILED,
                    attemptNumber = attempt,
                    maxAttempts = MAX_RETRY_ATTEMPTS,
                    nextBackoffMillis = 0L,
                    actionTaken = "Cleared expired or invalid session state safely to IDLE.",
                    userExplanation = "Previous session expired; ready to start a fresh protection session."
                )
            }
        }
    }

    fun inferPrimaryFailure(
        snapshot: PermissionSnapshot,
        session: ProtectionSessionSnapshot
    ): FailureReason? {
        return when {
            snapshot.isAdvancedProtectionEnabled || snapshot.devicePolicyBlocksAccessibility ->
                FailureReason.ADVANCED_PROTECTION_BLOCKED
            !snapshot.accessibilityGranted && snapshot.accessibilityState == PermissionState.RESTRICTED ->
                FailureReason.ACCESSIBILITY_RESTRICTED
            !snapshot.accessibilityGranted ->
                FailureReason.ACCESSIBILITY_DISABLED
            session.isLiveSession && snapshot.accessibilityHealth.disconnectedUnexpectedly ->
                FailureReason.ACCESSIBILITY_DISCONNECTED
            !snapshot.usageAccessGranted ->
                FailureReason.USAGE_ACCESS_REVOKED
            snapshot.isBackgroundRestricted ->
                FailureReason.BATTERY_RESTRICTED
            else -> null
        }
    }

    private fun relatedPermissionFor(reason: FailureReason): PermissionId? = when (reason) {
        FailureReason.ACCESSIBILITY_DISABLED,
        FailureReason.ACCESSIBILITY_RESTRICTED,
        FailureReason.ACCESSIBILITY_DISCONNECTED,
        FailureReason.ADVANCED_PROTECTION_BLOCKED -> PermissionId.ACCESSIBILITY_SERVICE
        FailureReason.USAGE_ACCESS_REVOKED -> PermissionId.USAGE_ACCESS
        FailureReason.DISPLAY_OVER_OTHER_APPS_REVOKED -> PermissionId.DISPLAY_OVER_OTHER_APPS
        FailureReason.FOREGROUND_SERVICE_STOPPED -> PermissionId.FOREGROUND_SERVICE
        FailureReason.BATTERY_RESTRICTED,
        FailureReason.OEM_BACKGROUND_RESTRICTION -> PermissionId.BATTERY_OPTIMIZATION
        FailureReason.APP_PROCESS_KILLED,
        FailureReason.DEVICE_REBOOTED,
        FailureReason.SETTINGS_UNAVAILABLE,
        FailureReason.INVALID_OR_EXPIRED_SESSION -> null
    }

    @Synchronized
    fun resetForTesting() {
        attemptCounters.clear()
        lastAttemptElapsedMs = 0L
        _lastReport.value = null
    }
}
