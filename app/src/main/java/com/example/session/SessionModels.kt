package com.example.session

import com.example.permission.PermissionId

enum class ProtectionSessionState {
    IDLE,
    PREPARING,
    ACTIVE,
    DEGRADED,
    RECOVERING,
    COMPLETED,
    CANCELLED
}

enum class FailureReason(val title: String, val defaultExplanation: String) {
    ACCESSIBILITY_DISABLED(
        title = "Accessibility Service Disabled",
        defaultExplanation = "Oxam's Accessibility Service was turned off in Android Settings."
    ),
    ACCESSIBILITY_RESTRICTED(
        title = "Blocked by Restricted Settings",
        defaultExplanation = "Android blocked Accessibility activation because this build was installed outside Google Play or Restricted Settings is not yet authorized."
    ),
    ACCESSIBILITY_DISCONNECTED(
        title = "Protection Service Disconnected",
        defaultExplanation = "Android disconnected Oxam's Accessibility Service while protection was active."
    ),
    USAGE_ACCESS_REVOKED(
        title = "Usage Access Revoked",
        defaultExplanation = "Usage Access permission was revoked in system settings."
    ),
    DISPLAY_OVER_OTHER_APPS_REVOKED(
        title = "Overlay Permission Unavailable",
        defaultExplanation = "Display Over Other Apps is not granted."
    ),
    FOREGROUND_SERVICE_STOPPED(
        title = "Foreground Service Stopped",
        defaultExplanation = "The persistent foreground protection monitor stopped or was denied background start."
    ),
    APP_PROCESS_KILLED(
        title = "App Process Restarted",
        defaultExplanation = "Oxam's process was terminated by the system and restored from encrypted session storage."
    ),
    DEVICE_REBOOTED(
        title = "Device Rebooted",
        defaultExplanation = "Your device restarted; Oxam reconciled active protection timers from boot anchors."
    ),
    BATTERY_RESTRICTED(
        title = "Background Battery Restricted",
        defaultExplanation = "Android placed Oxam into Restricted background battery mode, which can stop protection."
    ),
    OEM_BACKGROUND_RESTRICTION(
        title = "Manufacturer Background Limit",
        defaultExplanation = "Your device manufacturer's battery or autostart manager may freeze Oxam in the background."
    ),
    SETTINGS_UNAVAILABLE(
        title = "Settings Screen Unavailable",
        defaultExplanation = "This device does not expose the requested settings screen directly."
    ),
    ADVANCED_PROTECTION_BLOCKED(
        title = "Blocked by Android Security Policy",
        defaultExplanation = "Android Advanced Protection Mode or enterprise policy restricts sideloaded Accessibility Services."
    ),
    INVALID_OR_EXPIRED_SESSION(
        title = "Session Expired or Invalid",
        defaultExplanation = "The persisted focus session already reached its target end time or had invalid timestamps."
    )
}

enum class RecoveryOutcome {
    RECOVERED,
    ACTION_REQUIRED,
    EXHAUSTED,
    FAILED
}

data class RecoveryReport(
    val reason: FailureReason,
    val relatedPermission: PermissionId?,
    val outcome: RecoveryOutcome,
    val attemptNumber: Int,
    val maxAttempts: Int,
    val nextBackoffMillis: Long,
    val actionTaken: String,
    val userExplanation: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class ProtectionSessionSnapshot(
    val sessionId: String = "",
    val state: ProtectionSessionState = ProtectionSessionState.IDLE,
    val startedAtWallClockMs: Long = 0L,
    val startedAtElapsedRealtimeMs: Long = 0L,
    val targetDurationSeconds: Int = 0,
    val targetEndWallClockMs: Long = 0L,
    val targetEndElapsedRealtimeMs: Long = 0L,
    val accumulatedActiveSeconds: Int = 0,
    val elapsedProtectionSeconds: Int = 0,
    val remainingTargetSeconds: Int = 0,
    val bootCountAnchor: Int = -1,
    val degradedReason: String? = null,
    val failureReason: FailureReason? = null,
    val recoveryAttempts: Int = 0,
    val lastUpdatedWallClockMs: Long = 0L
) {
    val isLiveSession: Boolean
        get() = state == ProtectionSessionState.PREPARING ||
            state == ProtectionSessionState.ACTIVE ||
            state == ProtectionSessionState.DEGRADED ||
            state == ProtectionSessionState.RECOVERING
}
