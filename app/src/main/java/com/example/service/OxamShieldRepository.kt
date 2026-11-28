package com.example.service

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ShieldEngineConfig(
    val isStrictLockActive: Boolean = true,
    val temporaryUnlockActive: Boolean = false,
    val remainingFocusSeconds: Int = 45 * 60,
    val isFocusModeActive: Boolean = false,
    val focusModeSecondsRemaining: Int = 0,
    val blockedPackages: Set<String> = setOf(
        PACKAGE_INSTAGRAM,
        PACKAGE_YOUTUBE,
        PACKAGE_SNAPCHAT,
        PACKAGE_TIKTOK,
        PACKAGE_TIKTOK_ALT
    )
) {
    companion object {
        const val PACKAGE_INSTAGRAM = "com.instagram.android"
        const val PACKAGE_YOUTUBE = "com.google.android.youtube"
        const val PACKAGE_SNAPCHAT = "com.snapchat.android"
        const val PACKAGE_TIKTOK = "com.zhiliaoapp.musically"
        const val PACKAGE_TIKTOK_ALT = "com.ss.android.ugc.trill"
    }
}

data class BlockedAttemptRecord(
    val packageName: String,
    val reason: String,
    val timestampMillis: Long
)

data class ShieldTelemetryState(
    val isServiceConnected: Boolean = false,
    val isServiceOperational: Boolean = false,
    val serviceConnectedAtElapsedMs: Long = 0L,
    val lastHeartbeatElapsedMs: Long = 0L,
    val disconnectedUnexpectedly: Boolean = false,
    val lastDisconnectReason: String? = null,
    val unexpectedDisconnectCount: Int = 0,
    val isDeviceAdminActive: Boolean = false,
    val lastBlockedAttempt: BlockedAttemptRecord? = null,
    val sessionBlocksByPackage: Map<String, Int> = emptyMap(),
    val antiBypassTriggersCount: Int = 0,
    val lastBootRestoredAtMillis: Long = 0L
)

/**
 * Shared in-process bridge synchronizing the OS-bound [OxamAccessibilityService],
 * [ProtectionForegroundService], [OxamDeviceAdminReceiver], [OxamBootReceiver],
 * and [com.example.viewmodel.OxamViewModel].
 */
object OxamShieldRepository {

    private val _config = MutableStateFlow(ShieldEngineConfig())
    val config: StateFlow<ShieldEngineConfig> = _config.asStateFlow()

    private val _telemetry = MutableStateFlow(ShieldTelemetryState())
    val telemetry: StateFlow<ShieldTelemetryState> = _telemetry.asStateFlow()

    fun updateConfig(
        isStrictLockActive: Boolean,
        temporaryUnlockActive: Boolean,
        remainingFocusSeconds: Int,
        blockedPackages: Set<String>,
        isFocusModeActive: Boolean = false,
        focusModeSecondsRemaining: Int = 0
    ) {
        _config.value = ShieldEngineConfig(
            isStrictLockActive = isStrictLockActive,
            temporaryUnlockActive = temporaryUnlockActive,
            remainingFocusSeconds = remainingFocusSeconds,
            isFocusModeActive = isFocusModeActive,
            focusModeSecondsRemaining = focusModeSecondsRemaining,
            blockedPackages = blockedPackages
        )
    }

    fun setServiceConnected(
        connected: Boolean,
        operational: Boolean = connected,
        disconnectReason: String? = null,
        unexpected: Boolean = false
    ) {
        val nowElapsed = SystemClock.elapsedRealtime()
        _telemetry.update { current ->
            if (connected) {
                current.copy(
                    isServiceConnected = true,
                    isServiceOperational = operational,
                    serviceConnectedAtElapsedMs = nowElapsed,
                    lastHeartbeatElapsedMs = nowElapsed,
                    disconnectedUnexpectedly = false,
                    lastDisconnectReason = null
                )
            } else {
                current.copy(
                    isServiceConnected = false,
                    isServiceOperational = false,
                    disconnectedUnexpectedly = unexpected,
                    lastDisconnectReason = disconnectReason ?: current.lastDisconnectReason,
                    unexpectedDisconnectCount = if (unexpected) {
                        current.unexpectedDisconnectCount + 1
                    } else {
                        current.unexpectedDisconnectCount
                    }
                )
            }
        }
    }

    fun recordServiceHeartbeat(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
        _telemetry.update { current ->
            if (!current.isServiceConnected) current
            else current.copy(
                isServiceOperational = true,
                lastHeartbeatElapsedMs = nowElapsedMs
            )
        }
    }

    fun setDeviceAdminActive(active: Boolean) {
        _telemetry.update { it.copy(isDeviceAdminActive = active) }
    }

    fun setLastBootRestored(timestampMillis: Long) {
        _telemetry.update { it.copy(lastBootRestoredAtMillis = timestampMillis) }
    }

    fun syncRestoredSecurityMetrics(
        antiBypassCount: Int,
        lastBootRestoredAtMillis: Long
    ) {
        _telemetry.update {
            it.copy(
                antiBypassTriggersCount = maxOf(it.antiBypassTriggersCount, antiBypassCount),
                lastBootRestoredAtMillis = maxOf(it.lastBootRestoredAtMillis, lastBootRestoredAtMillis)
            )
        }
    }

    fun recordReelBlocked(packageName: String, reason: String) {
        val now = System.currentTimeMillis()
        _telemetry.update { current ->
            val updatedCounts = current.sessionBlocksByPackage.toMutableMap()
            updatedCounts[packageName] = (updatedCounts[packageName] ?: 0) + 1
            current.copy(
                lastBlockedAttempt = BlockedAttemptRecord(
                    packageName = packageName,
                    reason = reason,
                    timestampMillis = now
                ),
                sessionBlocksByPackage = updatedCounts
            )
        }
    }

    fun recordAntiBypassIntercept(reason: String, packageName: String = "com.android.settings") {
        val now = System.currentTimeMillis()
        _telemetry.update { current ->
            current.copy(
                antiBypassTriggersCount = current.antiBypassTriggersCount + 1,
                lastBlockedAttempt = BlockedAttemptRecord(
                    packageName = packageName,
                    reason = reason,
                    timestampMillis = now
                )
            )
        }
    }

    fun resetTelemetryForTesting() {
        _telemetry.value = ShieldTelemetryState()
    }
}
