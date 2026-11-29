package com.example.model

import com.example.clock.ClockStyleId
import com.example.diagnostics.DeviceCompatibilitySummary
import com.example.diagnostics.DiagnosticEvent
import com.example.permission.OnboardingStep
import com.example.permission.PermissionId
import com.example.permission.PermissionSnapshot
import com.example.permission.PermissionStatus
import com.example.session.ProtectionReadinessReport
import com.example.session.ProtectionSession
import com.example.session.RecoveryOption
import com.example.session.RecoveryResult
import com.example.session.SessionLifecycleState

enum class OxamMainTab(val label: String) {
    HOME("Home"),
    MY_APPS("My Apps"),
    ACTIVITY("Activity"),
    SETTINGS("Settings")
}

enum class AppProtectionStatus(val badgeText: String) {
    ACTIVE_PROTECTED("Protected"),
    PENDING_SYNC("Pending Sync"),
    DEGRADED("Degraded"),
    PAUSED("Paused"),
    UNAVAILABLE("Unavailable")
}

enum class ServiceStatus(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTED("Operational"),
    DEGRADED("Degraded"),
    UNAVAILABLE("Unavailable")
}

data class ProtectionServiceState(
    val serviceStatus: ServiceStatus = ServiceStatus.DISCONNECTED,
    val lastConnectedAt: Long = 0L,
    val lastVerifiedAt: Long = 0L,
    val lastFailureReason: String? = null,
    val synchronizedPackages: Set<String> = emptySet(),
    val syncVersion: Long = 0L
)

data class ProtectedApp(
    val packageName: String,
    val appName: String,
    val category: String = "App",
    val addedAt: Long = System.currentTimeMillis(),
    val selectedStatus: Boolean = true,
    val protectionStatus: AppProtectionStatus = AppProtectionStatus.PAUSED,
    val isFullAppBlocked: Boolean = true,
    val isShortFormBlockingEnabled: Boolean = true,
    val isInstalledOnDevice: Boolean = true,
    val todayUsageMinutes: Int = 0,
    val blockedAttemptsCount: Int = 0
)

data class InstalledAppCandidate(
    val packageName: String,
    val appName: String,
    val categoryLabel: String,
    val isSystemApp: Boolean = false,
    val alreadyAdded: Boolean = false,
    val isSelectable: Boolean = true,
    val unavailableReason: String? = null
)

enum class AppDiscoveryState {
    IDLE,
    LOADING,
    READY,
    EMPTY,
    ERROR
}

data class ProtectionSessionRecord(
    val sessionId: String,
    val startTime: Long,
    val targetEndTime: Long,
    val actualEndTime: Long,
    val durationMinutes: Int,
    val selectedPackagesCount: Int,
    val sessionStatus: SessionLifecycleState,
    val wasStrictMode: Boolean,
    val blockedAttemptsDuringSession: Int
)

data class ActivityMetrics(
    val totalProtectionMinutes: Int = 0,
    val completedSessions: Int = 0,
    val interruptedSessions: Int = 0,
    val totalSessions: Int = 0,
    val appsProtectedCount: Int = 0,
    val averageSessionMinutes: Int? = null
)

enum class ActivityLoadState {
    LOADING,
    READY,
    ERROR
}

data class ProtectionDurationConfig(
    val selectedMinutes: Int = 30,
    val presets: List<Int> = listOf(15, 30, 60, 120, 240),
    val isCustomDuration: Boolean = false,
    val customHours: Int = 0,
    val customMinutes: Int = 45,
    val customValidationError: String? = null
)

data class CustomDurationValidation(
    val isValid: Boolean,
    val totalMinutes: Int = 0,
    val errorMessage: String? = null
)

fun validateCustomDuration(hoursRaw: String, minutesRaw: String): CustomDurationValidation {
    val hoursTrimmed = hoursRaw.trim()
    val minutesTrimmed = minutesRaw.trim()
    val hours = if (hoursTrimmed.isEmpty()) 0 else hoursTrimmed.toIntOrNull()
    val minutes = if (minutesTrimmed.isEmpty()) 0 else minutesTrimmed.toIntOrNull()

    if (hours == null || minutes == null) {
        return CustomDurationValidation(false, errorMessage = "Enter whole numbers for hours and minutes.")
    }
    if (hours < 0 || minutes < 0) {
        return CustomDurationValidation(false, errorMessage = "Duration cannot contain negative values.")
    }
    if (minutes >= 60) {
        return CustomDurationValidation(false, errorMessage = "Minutes must be between 0 and 59.")
    }
    val total = hours * 60 + minutes
    if (total < 1) {
        return CustomDurationValidation(false, errorMessage = "Minimum protection duration is 1 minute.")
    }
    if (total > 24 * 60) {
        return CustomDurationValidation(false, errorMessage = "Maximum protection duration is 24 hours.")
    }
    return CustomDurationValidation(isValid = true, totalMinutes = total)
}

fun formatDurationLabel(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> if (h == 1) "1 hour" else "$h hours"
        else -> "$m min"
    }
}

fun computeActivityMetrics(
    history: List<ProtectionSessionRecord>,
    currentSelectedAppsCount: Int
): ActivityMetrics {
    if (history.isEmpty()) {
        return ActivityMetrics(appsProtectedCount = currentSelectedAppsCount)
    }
    val completed = history.count { it.sessionStatus == SessionLifecycleState.COMPLETED }
    val interrupted = history.count {
        it.sessionStatus == SessionLifecycleState.CANCELLED || it.sessionStatus == SessionLifecycleState.DEGRADED
    }
    val totalMinutes = history.sumOf { record ->
        val actualElapsedMins = ((record.actualEndTime - record.startTime) / 60_000L).toInt().coerceAtLeast(0)
        if (record.sessionStatus == SessionLifecycleState.COMPLETED) {
            record.durationMinutes
        } else {
            actualElapsedMins
        }
    }
    val avg = if (history.isNotEmpty()) totalMinutes / history.size else null
    val maxAppsSeen = maxOf(currentSelectedAppsCount, history.maxOfOrNull { it.selectedPackagesCount } ?: 0)
    return ActivityMetrics(
        totalProtectionMinutes = totalMinutes,
        completedSessions = completed,
        interruptedSessions = interrupted,
        totalSessions = history.size,
        appsProtectedCount = maxAppsSeen,
        averageSessionMinutes = avg
    )
}

data class OxamUiState(
    val accountLabel: String = "Local Device Profile",
    val isSignedIn: Boolean = false,
    val isGuestMode: Boolean = false,
    val authNotice: String? = null,
    val permissionSnapshot: PermissionSnapshot = PermissionSnapshot(),
    val serviceState: ProtectionServiceState = ProtectionServiceState(),
    val activeSession: ProtectionSession = ProtectionSession(),
    val protectionRemainingSeconds: Long = 0L,
    val protectionTotalSeconds: Long = 1800L,
    val durationConfig: ProtectionDurationConfig = ProtectionDurationConfig(),
    val strictModePreferred: Boolean = false,
    val defaultFullBlockPreferred: Boolean = true,
    val sessionNotificationsEnabled: Boolean = true,
    val statusNotificationsEnabled: Boolean = true,
    val protectedApps: List<ProtectedApp> = emptyList(),
    val myAppsSearchQuery: String = "",
    val installedApps: List<InstalledAppCandidate> = emptyList(),
    val selectedDiscoveryPackages: Set<String> = emptySet(),
    val appDiscoveryState: AppDiscoveryState = AppDiscoveryState.IDLE,
    val appDiscoveryError: String? = null,
    val sessionHistory: List<ProtectionSessionRecord> = emptyList(),
    val activityMetrics: ActivityMetrics = ActivityMetrics(),
    val activityLoadState: ActivityLoadState = ActivityLoadState.READY,
    val activityError: String? = null,
    val activationFailureMessage: String? = null,
    val activationRemediation: String? = null,
    val activationNeedsAccessibility: Boolean = false,
    val activationNeedsRestrictedSettings: Boolean = false,
    val completedSessionBanner: ProtectionSessionRecord? = null,
    val statusMessage: String? = null,
    val recoveryCooldownRemainingSeconds: Long = 0L,
    val selectedRecoveryOption: RecoveryOption? = null,
    val recoveryChallengePrompt: String = "",
    val lastRecoveryResult: RecoveryResult? = null,
    val selectedClockStyle: ClockStyleId = ClockStyleId.DEFAULT,
    val isPermissionOnboardingCompleted: Boolean = false,
    val onboardingStep: OnboardingStep = OnboardingStep.WELCOME,
    val hapticsEnabled: Boolean = true,
    val hasRevokedPermissions: Boolean = false,
    val revokedPermissionTitles: List<String> = emptyList(),
    val readinessReport: ProtectionReadinessReport = ProtectionReadinessReport(),
    val settingsNavigationNotice: String? = null,
    val diagnosticEvents: List<DiagnosticEvent> = emptyList(),
    val compatibilitySummary: DeviceCompatibilitySummary? = null,
    val isVerifyingPermissions: Boolean = false
) {
    val selectedAppsCount: Int
        get() = protectedApps.count { it.selectedStatus }

    val activelyProtectedCount: Int
        get() = if (activeSession.sessionStatus == SessionLifecycleState.ACTIVE) {
            protectedApps.count { it.selectedStatus && it.packageName in serviceState.synchronizedPackages }
        } else {
            0
        }

    val isAccessibilityGranted: Boolean
        get() = permissionSnapshot.statusOf(PermissionId.ACCESSIBILITY) == PermissionStatus.GRANTED

    val isUsageAccessGranted: Boolean
        get() = permissionSnapshot.statusOf(PermissionId.USAGE_ACCESS) == PermissionStatus.GRANTED

    val isNotificationGranted: Boolean
        get() = permissionSnapshot.statusOf(PermissionId.NOTIFICATIONS) == PermissionStatus.GRANTED

    val isBatteryUnrestricted: Boolean
        get() = permissionSnapshot.statusOf(PermissionId.BATTERY_OPTIMIZATION) == PermissionStatus.GRANTED

    val isOverlayGranted: Boolean
        get() = permissionSnapshot.statusOf(PermissionId.OVERLAY) == PermissionStatus.GRANTED

    val isDeviceAdminGranted: Boolean
        get() = permissionSnapshot.statusOf(PermissionId.DEVICE_ADMIN) == PermissionStatus.GRANTED
}
