package com.example.model

import com.example.permission.PermissionSnapshot
import com.example.service.DeviceManagementMode
import com.example.service.ShieldEngineConfig
import com.example.session.ProtectionSessionSnapshot
import com.example.session.ProtectionSessionState
import com.example.session.RecoveryReport

enum class OxamMainTab(val route: String, val label: String) {
    HOME("tab_home", "Home"),
    MY_APPS("tab_my_apps", "My Apps"),
    ACTIVITY("tab_activity", "Activity"),
    SETTINGS("tab_settings", "Settings")
}

enum class AppKind {
    INSTAGRAM,
    YOUTUBE,
    SNAPCHAT,
    TIKTOK,
    CUSTOM
}

enum class AppProtectionStatus(val label: String) {
    STANDBY("Standby"),
    PREPARING("Preparing"),
    PROTECTED("Protected"),
    DEGRADED("Paused (Degraded)"),
    UNAVAILABLE("Not Installed")
}

data class BlockedApp(
    val id: String,
    val name: String,
    val packageNames: Set<String>,
    val blockedTargetLabel: String,
    val blockedCountToday: Int,
    val minutesSavedToday: Int,
    val liveUsageMinutes: Int = 0,
    val isBlocked: Boolean,
    val kind: AppKind,
    val category: String = "Social",
    val addedAtMillis: Long = 0L,
    val isInstalledOnDevice: Boolean = true
) {
    val primaryPackageName: String
        get() = packageNames.firstOrNull().orEmpty()

    fun resolveProtectionStatus(
        isSessionActive: Boolean,
        sessionState: ProtectionSessionState,
        isServiceOperational: Boolean
    ): AppProtectionStatus {
        if (!isInstalledOnDevice) return AppProtectionStatus.UNAVAILABLE
        if (!isBlocked) return AppProtectionStatus.STANDBY
        return when {
            isSessionActive && isServiceOperational -> AppProtectionStatus.PROTECTED
            sessionState == ProtectionSessionState.PREPARING -> AppProtectionStatus.PREPARING
            sessionState == ProtectionSessionState.DEGRADED ||
                sessionState == ProtectionSessionState.RECOVERING -> AppProtectionStatus.DEGRADED
            else -> AppProtectionStatus.STANDBY
        }
    }
}

data class InstalledAppCandidate(
    val packageName: String,
    val appName: String,
    val category: String = "App",
    val isSystemApp: Boolean = false,
    val isSupported: Boolean = true,
    val unsupportedReason: String? = null,
    val alreadyAdded: Boolean = false
)

data class AppDiscoveryState(
    val isLoading: Boolean = false,
    val candidates: List<InstalledAppCandidate> = emptyList(),
    val errorMessage: String? = null,
    val limitedVisibilityNotice: String? = null
)

data class ProtectionSessionRecord(
    val sessionId: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val targetDurationSeconds: Int,
    val actualDurationSeconds: Int,
    val selectedPackages: List<String>,
    val sessionStatus: ProtectionSessionState
)

object ProtectionDurationConfig {
    val PRESET_MINUTES = listOf(15, 30, 60, 120, 240)
    const val MIN_CUSTOM_MINUTES = 1
    const val MAX_CUSTOM_MINUTES = 12 * 60 // 720 minutes (12 hours)

    fun formatDurationLabel(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> if (hours == 1) "1 hr" else "$hours hrs"
            else -> "${mins}m"
        }
    }
}

enum class SubscriptionPlan(
    val title: String,
    val priceDisplay: String,
    val cadenceLabel: String,
    val subLabel: String,
    val isBestValue: Boolean
) {
    MONTHLY(
        title = "Monthly Pass",
        priceDisplay = "₹199",
        cadenceLabel = "/ Month",
        subLabel = "Flexible billing • Cancel anytime",
        isBestValue = false
    ),
    YEARLY(
        title = "Annual Pass",
        priceDisplay = "₹699",
        cadenceLabel = "/ Year",
        subLabel = "₹58/mo • Save 71% vs monthly",
        isBestValue = true
    )
}

enum class AnalyticsRange(val label: String) {
    WEEK_7D("7D"),
    FORTNIGHT_14D("14D"),
    MONTH_30D("30D")
}

data class DailyAnalyticsPoint(
    val dayLabel: String,
    val screenTimeMinutes: Int,
    val savedMinutes: Int,
    val reelsBlocked: Int,
    val effectivenessPercent: Int
)

data class DailySummaryReport(
    val totalMinutesSaved: Int,
    val formattedHoursSaved: String,
    val totalReelsBlocked: Int,
    val totalUsageMinutes: Int,
    val dailyLimitMinutes: Int,
    val topProtectedAppName: String,
    val topProtectedAppMinutesSaved: Int,
    val usageDataSourceLabel: String,
    val plainTextReport: String
)

fun isEveningSummaryWindow(hourOfDay: Int): Boolean = hourOfDay in 18..23

data class OxamUiState(
    val isAuthChecking: Boolean = false,
    val isAuthLoading: Boolean = false,
    val authNoticeMessage: String? = null,
    val isAuthenticated: Boolean = false,
    val accessibilityGranted: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val deviceAdminActive: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val notificationPermissionGranted: Boolean = false,
    val isServiceConnected: Boolean = false,
    val isServiceOperational: Boolean = false,
    val permissionSnapshot: PermissionSnapshot? = null,
    val sessionSnapshot: ProtectionSessionSnapshot = ProtectionSessionSnapshot(),
    val recoveryReport: RecoveryReport? = null,
    val showRestrictedSettingsGuide: Boolean = false,
    val deviceManagementMode: DeviceManagementMode = DeviceManagementMode.CONSUMER_PROTECTION,
    val uninstallLimitationNotice: String = "",
    val antiBypassInterceptCount: Int = 0,
    val lastBootRestoredAtMillis: Long = 0L,
    val lastBlockedBanner: String? = null,
    val isProtectionActive: Boolean = false,
    val selectedDurationMinutes: Int = 30,
    val elapsedProtectionSeconds: Int = 0,
    val protectionFeedbackMessage: String? = null,
    val myAppsFeedbackMessage: String? = null,
    val appDiscoveryState: AppDiscoveryState = AppDiscoveryState(),
    val sessionHistory: List<ProtectionSessionRecord> = emptyList(),
    val isStrictLockActive: Boolean = false,
    val focusPresetMinutes: Int = 45,
    val remainingFocusSeconds: Int = 45 * 60,
    val apps: List<BlockedApp> = defaultBlockedApps(),
    val isProActive: Boolean = false,
    val selectedPlan: SubscriptionPlan = SubscriptionPlan.YEARLY,
    val emergencyUnlocksUsedToday: Int = 1,
    val dailyUnlockQuota: Int = 3,
    val showEmergencySheet: Boolean = false,
    val emergencyCooldownSeconds: Int = 0,
    val temporaryUnlockActive: Boolean = false,
    val temporaryUnlockSecondsLeft: Int = 0,
    val dailyLimitMinutes: Int = 60,
    val limitAlertsEnabled: Boolean = true,
    val baselineTodayUsageMinutes: Int = 49,
    val lastAlertFeedback: String? = null,
    val analyticsRange: AnalyticsRange = AnalyticsRange.WEEK_7D,
    val accessibilityTooltipStep: Int = 0,
    val accessibilityTooltipDismissed: Boolean = false,
    val showDailySummaryModal: Boolean = false,
    val dailySummaryAlreadyShownToday: Boolean = false,
    val isFocusModeActive: Boolean = false,
    val focusModeDurationMinutes: Int = 30,
    val focusModeSecondsRemaining: Int = 0
) {
    val sessionState: ProtectionSessionState
        get() = sessionSnapshot.state

    val displayCountdownSeconds: Int
        get() = when {
            sessionSnapshot.isLiveSession && sessionSnapshot.targetDurationSeconds > 0 ->
                sessionSnapshot.remainingTargetSeconds
            sessionSnapshot.state == ProtectionSessionState.COMPLETED -> 0
            else -> (selectedDurationMinutes.coerceAtLeast(1) * 60)
        }

    val isSessionDegradedOrRecovering: Boolean
        get() = sessionSnapshot.state == ProtectionSessionState.DEGRADED ||
            sessionSnapshot.state == ProtectionSessionState.RECOVERING

    val requiredPermissionsGranted: Boolean
        get() = accessibilityGranted && usageAccessGranted

    val unlocksRemaining: Int
        get() = (dailyUnlockQuota - emergencyUnlocksUsedToday).coerceAtLeast(0)

    val totalReelsBlockedToday: Int
        get() = apps.sumOf { it.blockedCountToday }

    val totalMinutesSavedToday: Int
        get() = apps.sumOf { it.minutesSavedToday }

    val activeShieldCount: Int
        get() = apps.count { it.isBlocked }

    val realLiveUsageMinutes: Int
        get() = apps.sumOf { it.liveUsageMinutes }

    val effectiveTodayUsageMinutes: Int
        get() = if (usageAccessGranted && realLiveUsageMinutes > 0) {
            realLiveUsageMinutes
        } else {
            baselineTodayUsageMinutes
        }

    val isApproachingDailyLimit: Boolean
        get() = effectiveTodayUsageMinutes >= (dailyLimitMinutes * 0.8f).toInt()

    val remainingDailyGoalMinutes: Int
        get() = (dailyLimitMinutes - effectiveTodayUsageMinutes).coerceAtLeast(0)

    val dailyGoalRemainingFraction: Float
        get() = if (dailyLimitMinutes <= 0) {
            0f
        } else {
            (remainingDailyGoalMinutes.toFloat() / dailyLimitMinutes.toFloat()).coerceIn(0f, 1f)
        }

    val analyticsPoints: List<DailyAnalyticsPoint>
        get() = buildAnalyticsSeries(
            range = analyticsRange,
            todayUsage = effectiveTodayUsageMinutes,
            todaySaved = totalMinutesSavedToday,
            todayBlocked = totalReelsBlockedToday,
            unlocksUsedToday = emergencyUnlocksUsedToday
        )

    val shouldShowAccessibilityTooltip: Boolean
        get() = !accessibilityGranted && !accessibilityTooltipDismissed

    val dailySummaryReport: DailySummaryReport
        get() = buildDailySummaryReport(this)

    val isOverrideLocked: Boolean
        get() = isFocusModeActive && focusModeSecondsRemaining > 0

    val focusModeProgressFraction: Float
        get() {
            val totalSeconds = (focusModeDurationMinutes * 60).coerceAtLeast(1)
            return if (!isOverrideLocked) {
                0f
            } else {
                ((totalSeconds - focusModeSecondsRemaining).toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
            }
        }
}

fun buildDailySummaryReport(state: OxamUiState): DailySummaryReport {
    val totalSaved = state.totalMinutesSavedToday
    val hours = totalSaved / 60
    val mins = totalSaved % 60
    val formattedHours = if (hours > 0) {
        "${hours}h %02dm".format(mins)
    } else {
        "${mins}m"
    }
    val topApp = state.apps.maxByOrNull { it.minutesSavedToday }
    val topAppName = topApp?.name ?: "Instagram"
    val topAppSaved = topApp?.minutesSavedToday ?: 0
    val usesRealUsage = state.usageAccessGranted && state.realLiveUsageMinutes > 0
    val sourceLabel = if (usesRealUsage) {
        "Verified via Android UsageStats"
    } else {
        "Usage Baseline + Live Shield Blocks"
    }
    val remainingBudget = state.remainingDailyGoalMinutes
    val appLines = state.apps.joinToString("\n") { app ->
        val usageText = if (usesRealUsage && app.liveUsageMinutes > 0) {
            "${app.liveUsageMinutes}m used"
        } else {
            "${app.blockedCountToday} reels blocked"
        }
        "• ${app.name}: +${app.minutesSavedToday}m saved ($usageText)"
    }

    val reportText = buildString {
        appendLine("OXAM EVENING FOCUS REPORT")
        appendLine("────────────────────────────")
        appendLine("Total Time Reclaimed : $formattedHours ($totalSaved mins)")
        appendLine("Short Videos Blocked : ${state.totalReelsBlockedToday} feeds interrupted")
        appendLine("Screen Time vs Limit : ${state.effectiveTodayUsageMinutes}m / ${state.dailyLimitMinutes}m (${remainingBudget}m left)")
        appendLine("Top Protected App    : $topAppName (+${topAppSaved}m saved)")
        appendLine("Telemetry Source     : $sourceLabel")
        appendLine()
        appendLine("App Breakdown:")
        append(appLines)
    }

    return DailySummaryReport(
        totalMinutesSaved = totalSaved,
        formattedHoursSaved = formattedHours,
        totalReelsBlocked = state.totalReelsBlockedToday,
        totalUsageMinutes = state.effectiveTodayUsageMinutes,
        dailyLimitMinutes = state.dailyLimitMinutes,
        topProtectedAppName = topAppName,
        topProtectedAppMinutesSaved = topAppSaved,
        usageDataSourceLabel = sourceLabel,
        plainTextReport = reportText
    )
}

fun buildAnalyticsSeries(
    range: AnalyticsRange,
    todayUsage: Int,
    todaySaved: Int,
    todayBlocked: Int,
    unlocksUsedToday: Int
): List<DailyAnalyticsPoint> {
    val todayEff = if (todayBlocked + unlocksUsedToday > 0) {
        ((todayBlocked * 100f) / (todayBlocked + unlocksUsedToday)).toInt().coerceIn(60, 99)
    } else {
        94
    }

    val sevenDayBase = listOf(
        DailyAnalyticsPoint("Mon", 74, 48, 12, 78),
        DailyAnalyticsPoint("Tue", 66, 62, 15, 83),
        DailyAnalyticsPoint("Wed", 58, 84, 18, 86),
        DailyAnalyticsPoint("Thu", 54, 92, 19, 89),
        DailyAnalyticsPoint("Fri", 51, 108, 21, 91),
        DailyAnalyticsPoint("Sat", 46, 118, 22, 93),
        DailyAnalyticsPoint("Today", todayUsage, todaySaved, todayBlocked, todayEff)
    )

    return when (range) {
        AnalyticsRange.WEEK_7D -> sevenDayBase
        AnalyticsRange.FORTNIGHT_14D -> listOf(
            DailyAnalyticsPoint("W1M", 92, 30, 8, 68),
            DailyAnalyticsPoint("W1W", 84, 42, 10, 72),
            DailyAnalyticsPoint("W1F", 79, 50, 11, 75),
            DailyAnalyticsPoint("W1S", 76, 54, 12, 77),
            DailyAnalyticsPoint("Mon", 74, 48, 12, 78),
            DailyAnalyticsPoint("Wed", 58, 84, 18, 86),
            DailyAnalyticsPoint("Fri", 51, 108, 21, 91),
            DailyAnalyticsPoint("Today", todayUsage, todaySaved, todayBlocked, todayEff)
        )
        AnalyticsRange.MONTH_30D -> listOf(
            DailyAnalyticsPoint("Wk 1", 104, 34, 9, 64),
            DailyAnalyticsPoint("Wk 2", 86, 58, 14, 74),
            DailyAnalyticsPoint("Wk 3", 68, 84, 18, 84),
            DailyAnalyticsPoint("Wk 4", 54, 106, 21, 90),
            DailyAnalyticsPoint("Now", todayUsage, todaySaved, todayBlocked, todayEff)
        )
    }
}

fun defaultBlockedApps(): List<BlockedApp> = listOf(
    BlockedApp(
        id = "instagram",
        name = "Instagram",
        packageNames = setOf(ShieldEngineConfig.PACKAGE_INSTAGRAM),
        blockedTargetLabel = "Reels & Explore Video",
        blockedCountToday = 0,
        minutesSavedToday = 0,
        isBlocked = true,
        kind = AppKind.INSTAGRAM
    ),
    BlockedApp(
        id = "youtube",
        name = "YouTube",
        packageNames = setOf(ShieldEngineConfig.PACKAGE_YOUTUBE),
        blockedTargetLabel = "Shorts Tab & Player",
        blockedCountToday = 0,
        minutesSavedToday = 0,
        isBlocked = true,
        kind = AppKind.YOUTUBE
    ),
    BlockedApp(
        id = "tiktok",
        name = "TikTok",
        packageNames = setOf(
            ShieldEngineConfig.PACKAGE_TIKTOK,
            ShieldEngineConfig.PACKAGE_TIKTOK_ALT
        ),
        blockedTargetLabel = "For You & Short Feed",
        blockedCountToday = 0,
        minutesSavedToday = 0,
        isBlocked = true,
        kind = AppKind.TIKTOK
    ),
    BlockedApp(
        id = "snapchat",
        name = "Snapchat",
        packageNames = setOf(ShieldEngineConfig.PACKAGE_SNAPCHAT),
        blockedTargetLabel = "Spotlight Feed",
        blockedCountToday = 0,
        minutesSavedToday = 0,
        isBlocked = true,
        kind = AppKind.SNAPCHAT
    )
)
