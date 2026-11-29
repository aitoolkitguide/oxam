package com.example.session

import android.content.Context
import android.os.SystemClock
import com.example.model.AppProtectionStatus
import com.example.model.ProtectedApp
import com.example.model.ProtectionSessionRecord
import com.example.permission.PermissionId
import com.example.permission.PermissionStatus
import com.example.permission.SmartPermissionManager
import com.example.security.OxamSecureStore
import com.example.service.OxamNotificationHelper
import com.example.service.OxamPermissionChecker
import com.example.service.OxamShieldRepository
import com.example.service.ProtectionForegroundService
import kotlin.math.abs

object ProtectionSessionManager {

    private const val PERIODIC_PERSIST_INTERVAL_MS = 15_000L

    fun computeRemainingSeconds(
        session: ProtectionSession,
        nowMillis: Long = System.currentTimeMillis(),
        elapsedRealtimeMillis: Long = SystemClock.elapsedRealtime()
    ): Long {
        if (!session.isActiveOrOngoing) return 0L
        val targetEnd = session.targetEndTime ?: return 0L
        val startWall = session.startTime
        val startElapsed = session.startElapsedRealtimeMillis

        val remainingMillis = if (
            startWall != null &&
            startElapsed != null &&
            !session.startedBeforeReboot &&
            elapsedRealtimeMillis >= startElapsed
        ) {
            val totalSessionMillis = (targetEnd - startWall).coerceAtLeast(0L)
            val elapsedSinceStart = elapsedRealtimeMillis - startElapsed
            (totalSessionMillis - elapsedSinceStart).coerceAtLeast(0L)
        } else {
            (targetEnd - nowMillis).coerceAtLeast(0L)
        }
        return remainingMillis / 1000L
    }

    fun activateSession(
        context: Context,
        store: OxamSecureStore,
        durationMinutes: Int,
        apps: List<ProtectedApp>,
        strictModeEnabled: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        elapsedRealtimeMillis: Long = SystemClock.elapsedRealtime()
    ): ActivationResult {
        val current = store.readProtectionSession()
        if (current.isActiveOrOngoing) {
            return ActivationResult.Failed(
                reason = "A protection session is already active.",
                remediation = "Finish or stop the current session before starting a new one."
            )
        }

        if (durationMinutes < 1 || durationMinutes > 24 * 60) {
            return ActivationResult.Failed(
                reason = "Invalid session duration ($durationMinutes min).",
                remediation = "Select a preset or enter a duration between 1 minute and 24 hours."
            )
        }

        val selectedApps = apps.filter { it.selectedStatus && it.isInstalledOnDevice }
        if (selectedApps.isEmpty()) {
            return ActivationResult.Failed(
                reason = "No installed applications selected to protect.",
                remediation = "Open My Apps and select at least one installed application.",
                requiresAppSelection = true
            )
        }

        val permissionSnapshot = SmartPermissionManager.inspect(context, store)
        val accDiag = permissionSnapshot.diagnostics.find { it.id == PermissionId.ACCESSIBILITY }
        if (accDiag == null || accDiag.status != PermissionStatus.GRANTED) {
            val restricted = accDiag?.status == PermissionStatus.RESTRICTED || permissionSnapshot.restrictedSettingsLikely
            return ActivationResult.Failed(
                reason = accDiag?.failureReason ?: "Accessibility Service is required to enforce app blocking.",
                remediation = accDiag?.remediationHint ?: "Enable Oxam in Android Accessibility Settings.",
                requiresAccessibility = true,
                requiresRestrictedSettings = restricted
            )
        }

        val selectedPackages = selectedApps.map { it.packageName }.toSet()
        OxamShieldRepository.synchronizeAppsAndSession(
            apps = apps,
            sessionStatus = SessionLifecycleState.PREPARING,
            strictModeEnabled = strictModeEnabled,
            targetEndTimeMillis = null
        )

        val (operational, failureMsg) = OxamShieldRepository.verifyOperational(context, selectedPackages)
        if (!operational) {
            OxamShieldRepository.synchronizeAppsAndSession(
                apps = apps,
                sessionStatus = SessionLifecycleState.IDLE,
                strictModeEnabled = false,
                targetEndTimeMillis = null
            )
            return ActivationResult.Failed(
                reason = failureMsg ?: "Native protection engine is not responding.",
                remediation = "Verify Oxam Accessibility Service is turned ON and active in Settings.",
                requiresAccessibility = true
            )
        }

        val targetEndMillis = nowMillis + durationMinutes * 60_000L
        val session = ProtectionSession(
            sessionId = "oxam_${nowMillis}",
            startTime = nowMillis,
            targetEndTime = targetEndMillis,
            actualEndTime = null,
            durationMinutes = durationMinutes,
            selectedPackages = selectedPackages,
            sessionStatus = SessionLifecycleState.ACTIVE,
            strictModeEnabled = strictModeEnabled,
            startElapsedRealtimeMillis = elapsedRealtimeMillis,
            cooldownUntilMillis = null,
            lastReconciledAtMillis = nowMillis,
            startedBeforeReboot = false,
            failureReason = null
        )

        OxamShieldRepository.synchronizeAppsAndSession(
            apps = apps,
            sessionStatus = SessionLifecycleState.ACTIVE,
            strictModeEnabled = strictModeEnabled,
            targetEndTimeMillis = targetEndMillis
        )
        store.saveProtectionSession(session)

        val updatedApps = apps.map { app ->
            if (app.selectedStatus && app.isInstalledOnDevice) {
                app.copy(protectionStatus = AppProtectionStatus.ACTIVE_PROTECTED)
            } else {
                app.copy(protectionStatus = if (!app.isInstalledOnDevice) AppProtectionStatus.UNAVAILABLE else AppProtectionStatus.PAUSED)
            }
        }
        store.saveProtectedApps(updatedApps)
        ProtectionForegroundService.startOrUpdate(context, session)

        return ActivationResult.Activated(session)
    }

    fun reconcileFromStore(
        context: Context,
        store: OxamSecureStore,
        nowMillis: Long = System.currentTimeMillis(),
        elapsedRealtimeMillis: Long = SystemClock.elapsedRealtime(),
        isPostReboot: Boolean = false,
        syncForegroundService: Boolean = false
    ): ProtectionSession {
        val current = store.readProtectionSession()
        val apps = store.readProtectedApps()

        if (!current.isActiveOrOngoing) {
            return current.copy(lastReconciledAtMillis = nowMillis)
        }

        val effectiveSession = if (isPostReboot && !current.startedBeforeReboot) {
            current.copy(startedBeforeReboot = true)
        } else {
            current
        }

        val remainingSeconds = computeRemainingSeconds(effectiveSession, nowMillis, elapsedRealtimeMillis)
        if (remainingSeconds <= 0L) {
            return finalizeSession(
                context = context,
                store = store,
                current = effectiveSession,
                apps = apps,
                finalStatus = SessionLifecycleState.COMPLETED,
                nowMillis = effectiveSession.targetEndTime ?: nowMillis
            )
        }

        val accEnabled = OxamPermissionChecker.isAccessibilityEnabled(context)
        val serviceConnected = OxamShieldRepository.telemetry.value.isServiceConnected

        val nextStatus: SessionLifecycleState
        val failureReason: String?

        when {
            effectiveSession.cooldownUntilMillis != null && nowMillis < effectiveSession.cooldownUntilMillis -> {
                nextStatus = SessionLifecycleState.RECOVERING
                failureReason = null
            }
            !accEnabled -> {
                nextStatus = SessionLifecycleState.DEGRADED
                failureReason = "Accessibility permission was disabled during this session."
                OxamShieldRepository.markServiceDisconnected(failureReason)
            }
            !serviceConnected && !isPostReboot -> {
                nextStatus = SessionLifecycleState.DEGRADED
                failureReason = "Accessibility service disconnected. Re-enable Oxam in Accessibility Settings."
                OxamShieldRepository.markServiceDegraded(failureReason)
            }
            else -> {
                nextStatus = SessionLifecycleState.ACTIVE
                failureReason = null
            }
        }

        val statusChanged = nextStatus != current.sessionStatus ||
            failureReason != current.failureReason ||
            effectiveSession.startedBeforeReboot != current.startedBeforeReboot
        val shouldPersistPeriodic = statusChanged ||
            isPostReboot ||
            abs(nowMillis - current.lastReconciledAtMillis) >= PERIODIC_PERSIST_INTERVAL_MS

        val updated = effectiveSession.copy(
            sessionStatus = nextStatus,
            lastReconciledAtMillis = if (shouldPersistPeriodic) nowMillis else current.lastReconciledAtMillis,
            failureReason = failureReason
        )

        if (shouldPersistPeriodic) {
            store.saveProtectionSession(updated)
        }

        if (isPostReboot) {
            store.markBootRestored(nowMillis)
            OxamShieldRepository.setLastBootRestored(nowMillis)
        }

        val repoConfig = OxamShieldRepository.config.value
        if (statusChanged || isPostReboot || repoConfig.sessionStatus != nextStatus) {
            OxamShieldRepository.synchronizeAppsAndSession(
                apps = apps,
                sessionStatus = nextStatus,
                strictModeEnabled = updated.strictModeEnabled,
                targetEndTimeMillis = updated.targetEndTime
            )
        }

        val updatedApps = apps.map { app ->
            when {
                !app.isInstalledOnDevice -> app.copy(protectionStatus = AppProtectionStatus.UNAVAILABLE)
                !app.selectedStatus -> app.copy(protectionStatus = AppProtectionStatus.PAUSED)
                nextStatus == SessionLifecycleState.DEGRADED -> app.copy(protectionStatus = AppProtectionStatus.DEGRADED)
                nextStatus == SessionLifecycleState.ACTIVE || nextStatus == SessionLifecycleState.RECOVERING ->
                    app.copy(protectionStatus = AppProtectionStatus.ACTIVE_PROTECTED)
                else -> app.copy(protectionStatus = AppProtectionStatus.PAUSED)
            }
        }
        if (updatedApps != apps) {
            store.saveProtectedApps(updatedApps)
        }

        if (nextStatus == SessionLifecycleState.DEGRADED &&
            current.sessionStatus != SessionLifecycleState.DEGRADED &&
            store.readSnapshot().statusNotificationsEnabled
        ) {
            OxamNotificationHelper.postSessionStatusNotification(
                context = context,
                notificationId = 2050,
                title = "Oxam Protection Degraded",
                body = failureReason ?: "Tap to restore Accessibility permission."
            )
        }

        if (syncForegroundService || statusChanged) {
            val fgsStarted = ProtectionForegroundService.startOrUpdate(context, updated)
            if (!fgsStarted && isPostReboot && store.readSnapshot().statusNotificationsEnabled) {
                OxamNotificationHelper.postSessionStatusNotification(
                    context = context,
                    notificationId = 2052,
                    title = "Oxam Session Resumed",
                    body = "Tap to open Oxam and keep your active protection timer visible."
                )
            }
        }
        return updated
    }

    fun cancelSession(
        context: Context,
        store: OxamSecureStore,
        nowMillis: Long = System.currentTimeMillis()
    ): ProtectionSession {
        val current = store.readProtectionSession()
        val apps = store.readProtectedApps()
        if (!current.isActiveOrOngoing) {
            return current
        }
        return finalizeSession(
            context = context,
            store = store,
            current = current,
            apps = apps,
            finalStatus = SessionLifecycleState.CANCELLED,
            nowMillis = nowMillis
        )
    }

    private fun finalizeSession(
        context: Context,
        store: OxamSecureStore,
        current: ProtectionSession,
        apps: List<ProtectedApp>,
        finalStatus: SessionLifecycleState,
        nowMillis: Long
    ): ProtectionSession {
        val start = current.startTime ?: nowMillis
        val targetEnd = current.targetEndTime ?: nowMillis
        val blockedCount = OxamShieldRepository.telemetry.value.totalBlockedAttempts

        val record = ProtectionSessionRecord(
            sessionId = current.sessionId.ifBlank { "oxam_$nowMillis" },
            startTime = start,
            targetEndTime = targetEnd,
            actualEndTime = nowMillis,
            durationMinutes = current.durationMinutes,
            selectedPackagesCount = current.selectedPackages.size,
            sessionStatus = finalStatus,
            wasStrictMode = current.strictModeEnabled,
            blockedAttemptsDuringSession = blockedCount
        )
        store.appendSessionRecord(record)

        val completedState = current.copy(
            actualEndTime = nowMillis,
            sessionStatus = finalStatus,
            cooldownUntilMillis = null,
            lastReconciledAtMillis = nowMillis,
            failureReason = null
        )
        store.saveProtectionSession(completedState)

        val resetApps = apps.map { app ->
            app.copy(
                protectionStatus = if (app.isInstalledOnDevice) AppProtectionStatus.PAUSED else AppProtectionStatus.UNAVAILABLE
            )
        }
        store.saveProtectedApps(resetApps)

        OxamShieldRepository.synchronizeAppsAndSession(
            apps = resetApps,
            sessionStatus = finalStatus,
            strictModeEnabled = false,
            targetEndTimeMillis = null
        )
        ProtectionForegroundService.stop(context)

        val prefs = store.readSnapshot()
        if (finalStatus == SessionLifecycleState.COMPLETED && prefs.sessionNotificationsEnabled) {
            OxamNotificationHelper.postSessionStatusNotification(
                context = context,
                notificationId = 2051,
                title = "Focus Session Completed",
                body = "Your ${current.durationMinutes}-minute Oxam protection session is complete."
            )
        }
        return completedState
    }
}
