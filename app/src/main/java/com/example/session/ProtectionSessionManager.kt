package com.example.session

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.example.model.ProtectionSessionRecord
import com.example.permission.PermissionSnapshot
import com.example.permission.PermissionState
import com.example.permission.SmartPermissionManager
import com.example.security.OxamSecureStore
import com.example.service.OxamShieldRepository
import com.example.service.ProtectionForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Single source of truth for Oxam's protection session lifecycle.
 *
 * Uses monotonic [SystemClock.elapsedRealtime] for tamper-resistant in-boot timing,
 * paired with encrypted wall-clock and boot-count anchors in [OxamSecureStore] for
 * process-death and reboot recovery.
 */
object ProtectionSessionManager {

    private val _session = MutableStateFlow(ProtectionSessionSnapshot())
    val session: StateFlow<ProtectionSessionSnapshot> = _session.asStateFlow()

    @Synchronized
    fun startSession(
        context: Context,
        targetDurationSeconds: Int = 0,
        requireUsageAccess: Boolean = false,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallClockMs: Long = System.currentTimeMillis(),
        permissionOverride: PermissionSnapshot? = null
    ): ProtectionSessionSnapshot {
        val current = _session.value
        // Prevent duplicate sessions / multiple timer instances
        if (current.state == ProtectionSessionState.ACTIVE || current.state == ProtectionSessionState.PREPARING) {
            return computeLiveSnapshot(current, nowElapsedMs, nowWallClockMs)
        }

        val ctx = context.applicationContext ?: context
        val perms = permissionOverride ?: SmartPermissionManager.inspect(ctx)

        // 1. Validate mandatory permissions
        if (!perms.accessibilityGranted) {
            val failure = when {
                perms.isAdvancedProtectionEnabled || perms.devicePolicyBlocksAccessibility ->
                    FailureReason.ADVANCED_PROTECTION_BLOCKED
                perms.accessibilityState == PermissionState.RESTRICTED || perms.restrictedSettingsSuspected ->
                    FailureReason.ACCESSIBILITY_RESTRICTED
                else -> FailureReason.ACCESSIBILITY_DISABLED
            }
            val failed = ProtectionSessionSnapshot(
                sessionId = "",
                state = ProtectionSessionState.IDLE,
                accumulatedActiveSeconds = current.accumulatedActiveSeconds,
                elapsedProtectionSeconds = current.accumulatedActiveSeconds,
                degradedReason = perms.diagnostic(com.example.permission.PermissionId.ACCESSIBILITY_SERVICE)?.failureReason
                    ?: failure.defaultExplanation,
                failureReason = failure,
                lastUpdatedWallClockMs = nowWallClockMs
            )
            _session.value = failed
            return failed
        }

        if (requireUsageAccess && !perms.usageAccessGranted) {
            val failed = ProtectionSessionSnapshot(
                sessionId = "",
                state = ProtectionSessionState.IDLE,
                accumulatedActiveSeconds = current.accumulatedActiveSeconds,
                elapsedProtectionSeconds = current.accumulatedActiveSeconds,
                degradedReason = "Usage Access permission is required before starting a session.",
                failureReason = FailureReason.USAGE_ACCESS_REVOKED,
                lastUpdatedWallClockMs = nowWallClockMs
            )
            _session.value = failed
            return failed
        }

        // 2. Validate protection service readiness (NEVER falsely report ACTIVE if disconnected)
        val serviceReady = perms.accessibilityHealth.serviceOperational ||
            OxamShieldRepository.telemetry.value.isServiceOperational
        val nextState = if (serviceReady) {
            ProtectionSessionState.ACTIVE
        } else {
            ProtectionSessionState.PREPARING
        }

        val sessionId = current.sessionId.ifBlank { UUID.randomUUID().toString() }
        val baseAccumulated = if (current.state == ProtectionSessionState.COMPLETED ||
            current.state == ProtectionSessionState.CANCELLED
        ) {
            0
        } else {
            current.accumulatedActiveSeconds.coerceAtLeast(0)
        }

        val safeTarget = targetDurationSeconds.coerceAtLeast(0)
        val targetEndElapsed = if (safeTarget > 0) nowElapsedMs + safeTarget * 1000L else 0L
        val targetEndWall = if (safeTarget > 0) nowWallClockMs + safeTarget * 1000L else 0L

        val created = ProtectionSessionSnapshot(
            sessionId = sessionId,
            state = nextState,
            startedAtWallClockMs = nowWallClockMs,
            startedAtElapsedRealtimeMs = nowElapsedMs,
            targetDurationSeconds = safeTarget,
            targetEndWallClockMs = targetEndWall,
            targetEndElapsedRealtimeMs = targetEndElapsed,
            accumulatedActiveSeconds = baseAccumulated,
            elapsedProtectionSeconds = baseAccumulated,
            remainingTargetSeconds = safeTarget,
            bootCountAnchor = readBootCount(ctx),
            degradedReason = if (nextState == ProtectionSessionState.PREPARING) {
                "Waiting for Android Accessibility Service to bind..."
            } else null,
            failureReason = null,
            recoveryAttempts = 0,
            lastUpdatedWallClockMs = nowWallClockMs
        )

        _session.value = created
        OxamSecureStore.saveSessionSnapshot(ctx, created)
        ProtectionForegroundService.startOrUpdate(ctx, created)
        return created
    }

    @Synchronized
    fun onAccessibilityServiceConnected(
        context: Context,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallClockMs: Long = System.currentTimeMillis()
    ): ProtectionSessionSnapshot {
        val current = _session.value
        if (current.state == ProtectionSessionState.PREPARING ||
            current.state == ProtectionSessionState.DEGRADED ||
            current.state == ProtectionSessionState.RECOVERING
        ) {
            val promoted = current.copy(
                state = ProtectionSessionState.ACTIVE,
                startedAtElapsedRealtimeMs = nowElapsedMs,
                startedAtWallClockMs = nowWallClockMs,
                degradedReason = null,
                failureReason = null,
                recoveryAttempts = 0,
                bootCountAnchor = readBootCount(context),
                lastUpdatedWallClockMs = nowWallClockMs
            )
            _session.value = promoted
            OxamSecureStore.saveSessionSnapshot(context, promoted)
            ProtectionForegroundService.startOrUpdate(context, promoted)
            return promoted
        }
        return current
    }

    @Synchronized
    fun markDegraded(
        context: Context,
        reason: FailureReason,
        detail: String = reason.defaultExplanation,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallClockMs: Long = System.currentTimeMillis()
    ): ProtectionSessionSnapshot {
        val current = computeLiveSnapshot(_session.value, nowElapsedMs, nowWallClockMs)
        if (!current.isLiveSession) return current

        val degraded = current.copy(
            state = ProtectionSessionState.DEGRADED,
            accumulatedActiveSeconds = current.elapsedProtectionSeconds,
            startedAtElapsedRealtimeMs = nowElapsedMs,
            degradedReason = detail,
            failureReason = reason,
            lastUpdatedWallClockMs = nowWallClockMs
        )
        _session.value = degraded
        OxamSecureStore.saveSessionSnapshot(context, degraded)
        ProtectionForegroundService.startOrUpdate(context, degraded)
        return degraded
    }

    @Synchronized
    fun markRecovering(
        context: Context,
        attempt: Int,
        detail: String,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallClockMs: Long = System.currentTimeMillis()
    ): ProtectionSessionSnapshot {
        val current = computeLiveSnapshot(_session.value, nowElapsedMs, nowWallClockMs)
        if (!current.isLiveSession) return current

        val recovering = current.copy(
            state = ProtectionSessionState.RECOVERING,
            recoveryAttempts = attempt,
            degradedReason = detail,
            lastUpdatedWallClockMs = nowWallClockMs
        )
        _session.value = recovering
        OxamSecureStore.saveSessionSnapshot(context, recovering)
        ProtectionForegroundService.startOrUpdate(context, recovering)
        return recovering
    }

    @Synchronized
    fun tick(
        context: Context,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallClockMs: Long = System.currentTimeMillis()
    ): ProtectionSessionSnapshot {
        val current = _session.value
        val updated = computeLiveSnapshot(current, nowElapsedMs, nowWallClockMs)
        if (updated != current) {
            _session.value = updated
            if (updated.state == ProtectionSessionState.COMPLETED) {
                OxamSecureStore.saveSessionSnapshot(context, updated)
                recordHistory(context, updated, nowWallClockMs)
                ProtectionForegroundService.stop(context)
            }
        }
        return updated
    }

    @Synchronized
    fun cancelSession(
        context: Context,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallClockMs: Long = System.currentTimeMillis()
    ): ProtectionSessionSnapshot {
        val ctx = context.applicationContext ?: context
        val current = computeLiveSnapshot(_session.value, nowElapsedMs, nowWallClockMs)
        val cancelled = current.copy(
            state = ProtectionSessionState.CANCELLED,
            accumulatedActiveSeconds = current.elapsedProtectionSeconds,
            elapsedProtectionSeconds = current.elapsedProtectionSeconds,
            startedAtElapsedRealtimeMs = 0L,
            targetEndElapsedRealtimeMs = 0L,
            remainingTargetSeconds = 0,
            degradedReason = null,
            failureReason = null,
            lastUpdatedWallClockMs = nowWallClockMs
        )
        _session.value = cancelled
        OxamSecureStore.saveSessionSnapshot(ctx, cancelled)
        if (current.isLiveSession) {
            recordHistory(ctx, cancelled, nowWallClockMs)
        }
        ProtectionForegroundService.stop(ctx)
        return cancelled
    }

    @Synchronized
    fun resetToIdle(context: Context): ProtectionSessionSnapshot {
        val ctx = context.applicationContext ?: context
        val idle = ProtectionSessionSnapshot(state = ProtectionSessionState.IDLE)
        _session.value = idle
        OxamSecureStore.saveSessionSnapshot(ctx, idle)
        ProtectionForegroundService.stop(ctx)
        return idle
    }

    /**
     * Reconciles persisted session state after app process death or device reboot.
     */
    @Synchronized
    fun reconcileFromStore(
        context: Context,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallClockMs: Long = System.currentTimeMillis(),
        isPostReboot: Boolean = false,
        permissionOverride: PermissionSnapshot? = null
    ): ProtectionSessionSnapshot {
        val ctx = context.applicationContext ?: context
        val persisted = OxamSecureStore.readSessionSnapshot(ctx) ?: return _session.value
        if (!persisted.isLiveSession) {
            _session.value = persisted
            return persisted
        }

        val currentBoot = readBootCount(ctx)
        val rebootDetected = isPostReboot ||
            (persisted.bootCountAnchor >= 0 && currentBoot > persisted.bootCountAnchor) ||
            (persisted.startedAtElapsedRealtimeMs > 0L && nowElapsedMs < persisted.startedAtElapsedRealtimeMs)

        val deltaSeconds = if (rebootDetected) {
            if (persisted.state == ProtectionSessionState.ACTIVE && persisted.lastUpdatedWallClockMs > 0L) {
                ((nowWallClockMs - persisted.lastUpdatedWallClockMs) / 1000L).toInt().coerceAtLeast(0)
            } else {
                0
            }
        } else {
            if (persisted.state == ProtectionSessionState.ACTIVE && persisted.startedAtElapsedRealtimeMs > 0L) {
                ((nowElapsedMs - persisted.startedAtElapsedRealtimeMs) / 1000L).toInt().coerceAtLeast(0)
            } else {
                0
            }
        }

        val newAccumulated = (persisted.accumulatedActiveSeconds + deltaSeconds).coerceAtLeast(0)

        // Check if timed session already completed across process death or reboot
        if (persisted.targetDurationSeconds > 0 && persisted.targetEndWallClockMs > 0L &&
            nowWallClockMs >= persisted.targetEndWallClockMs
        ) {
            val completed = persisted.copy(
                state = ProtectionSessionState.COMPLETED,
                accumulatedActiveSeconds = newAccumulated,
                elapsedProtectionSeconds = newAccumulated,
                remainingTargetSeconds = 0,
                bootCountAnchor = currentBoot,
                degradedReason = null,
                failureReason = null,
                lastUpdatedWallClockMs = nowWallClockMs
            )
            _session.value = completed
            OxamSecureStore.saveSessionSnapshot(ctx, completed)
            recordHistory(ctx, completed, nowWallClockMs)
            ProtectionForegroundService.stop(ctx)
            return completed
        }

        val remainingSecs = if (persisted.targetDurationSeconds > 0 && persisted.targetEndWallClockMs > 0L) {
            ((persisted.targetEndWallClockMs - nowWallClockMs) / 1000L).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val perms = permissionOverride ?: SmartPermissionManager.inspect(ctx)
        val serviceReady = perms.accessibilityHealth.serviceOperational ||
            OxamShieldRepository.telemetry.value.isServiceOperational

        val restoredState: ProtectionSessionState
        val failureReason: FailureReason?
        val degradedReason: String?

        when {
            !perms.accessibilityGranted -> {
                restoredState = ProtectionSessionState.DEGRADED
                failureReason = if (perms.restrictedSettingsSuspected) {
                    FailureReason.ACCESSIBILITY_RESTRICTED
                } else {
                    FailureReason.ACCESSIBILITY_DISABLED
                }
                degradedReason = failureReason.defaultExplanation
            }
            !serviceReady -> {
                restoredState = if (rebootDetected) ProtectionSessionState.PREPARING else ProtectionSessionState.DEGRADED
                failureReason = if (rebootDetected) FailureReason.DEVICE_REBOOTED else FailureReason.ACCESSIBILITY_DISCONNECTED
                degradedReason = if (rebootDetected) {
                    "Device rebooted — awaiting Accessibility Service bind."
                } else {
                    "Protection service disconnected during background execution."
                }
            }
            else -> {
                restoredState = ProtectionSessionState.ACTIVE
                failureReason = null
                degradedReason = null
            }
        }

        val newTargetEndElapsed = if (remainingSecs > 0) nowElapsedMs + remainingSecs * 1000L else 0L
        val reconciled = persisted.copy(
            state = restoredState,
            startedAtElapsedRealtimeMs = nowElapsedMs,
            startedAtWallClockMs = nowWallClockMs,
            targetEndElapsedRealtimeMs = newTargetEndElapsed,
            accumulatedActiveSeconds = newAccumulated,
            elapsedProtectionSeconds = newAccumulated,
            remainingTargetSeconds = remainingSecs,
            bootCountAnchor = currentBoot,
            failureReason = failureReason,
            degradedReason = degradedReason,
            lastUpdatedWallClockMs = nowWallClockMs
        )

        _session.value = reconciled
        OxamSecureStore.saveSessionSnapshot(ctx, reconciled)
        if (reconciled.isLiveSession) {
            ProtectionForegroundService.startOrUpdate(ctx, reconciled)
        }
        return reconciled
    }

    internal fun computeLiveSnapshot(
        snapshot: ProtectionSessionSnapshot,
        nowElapsedMs: Long,
        nowWallClockMs: Long
    ): ProtectionSessionSnapshot {
        if (snapshot.state != ProtectionSessionState.ACTIVE) {
            val remaining = if (snapshot.targetDurationSeconds > 0 && snapshot.targetEndElapsedRealtimeMs > 0L) {
                ((snapshot.targetEndElapsedRealtimeMs - nowElapsedMs) / 1000L).toInt().coerceAtLeast(0)
            } else {
                snapshot.remainingTargetSeconds
            }
            return snapshot.copy(
                elapsedProtectionSeconds = snapshot.accumulatedActiveSeconds,
                remainingTargetSeconds = remaining
            )
        }

        val segmentSecs = if (snapshot.startedAtElapsedRealtimeMs > 0L && nowElapsedMs >= snapshot.startedAtElapsedRealtimeMs) {
            ((nowElapsedMs - snapshot.startedAtElapsedRealtimeMs) / 1000L).toInt().coerceAtLeast(0)
        } else {
            0
        }
        val totalElapsed = snapshot.accumulatedActiveSeconds + segmentSecs

        if (snapshot.targetDurationSeconds > 0 && snapshot.targetEndElapsedRealtimeMs > 0L) {
            val remaining = ((snapshot.targetEndElapsedRealtimeMs - nowElapsedMs) / 1000L).toInt()
            if (remaining <= 0) {
                return snapshot.copy(
                    state = ProtectionSessionState.COMPLETED,
                    accumulatedActiveSeconds = totalElapsed,
                    elapsedProtectionSeconds = totalElapsed,
                    remainingTargetSeconds = 0,
                    lastUpdatedWallClockMs = nowWallClockMs
                )
            }
            return snapshot.copy(
                elapsedProtectionSeconds = totalElapsed,
                remainingTargetSeconds = remaining
            )
        }

        return snapshot.copy(elapsedProtectionSeconds = totalElapsed)
    }

    fun readBootCount(context: Context): Int {
        return runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        }.getOrDefault(0)
    }

    private fun recordHistory(
        context: Context,
        snapshot: ProtectionSessionSnapshot,
        endWallClockMs: Long
    ) {
        if (snapshot.sessionId.isBlank()) return
        val startMs = if (snapshot.startedAtWallClockMs > 0L) {
            snapshot.startedAtWallClockMs
        } else {
            endWallClockMs - (snapshot.elapsedProtectionSeconds.coerceAtLeast(0) * 1000L)
        }
        val packages = OxamShieldRepository.config.value.blockedPackages.toList()
        OxamSecureStore.appendSessionRecord(
            context = context,
            record = ProtectionSessionRecord(
                sessionId = snapshot.sessionId,
                startTimeMillis = startMs,
                endTimeMillis = endWallClockMs,
                targetDurationSeconds = snapshot.targetDurationSeconds,
                actualDurationSeconds = snapshot.elapsedProtectionSeconds,
                selectedPackages = packages,
                sessionStatus = snapshot.state
            )
        )
    }

    @Synchronized
    fun resetForTesting() {
        _session.value = ProtectionSessionSnapshot()
    }
}
