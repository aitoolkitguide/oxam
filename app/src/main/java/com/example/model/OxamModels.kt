package com.example.model

import com.example.service.ShieldEngineConfig

enum class AppKind {
    INSTAGRAM,
    YOUTUBE,
    SNAPCHAT,
    TIKTOK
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
    val kind: AppKind
)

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

data class OxamUiState(
    val accessibilityGranted: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val deviceAdminActive: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val notificationPermissionGranted: Boolean = false,
    val isServiceConnected: Boolean = false,
    val antiBypassInterceptCount: Int = 0,
    val lastBootRestoredAtMillis: Long = 0L,
    val lastBlockedBanner: String? = null,
    val isAuthenticated: Boolean = false,
    val userName: String = "Alex Rivera",
    val userEmail: String = "alex.rivera@gmail.com",
    val authProvider: String = "Google",
    val isStrictLockActive: Boolean = true,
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
    val analyticsRange: AnalyticsRange = AnalyticsRange.WEEK_7D
) {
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
        blockedTargetLabel = "Blocks Reels & Explore Video",
        blockedCountToday = 11,
        minutesSavedToday = 54,
        isBlocked = true,
        kind = AppKind.INSTAGRAM
    ),
    BlockedApp(
        id = "youtube",
        name = "YouTube",
        packageNames = setOf(ShieldEngineConfig.PACKAGE_YOUTUBE),
        blockedTargetLabel = "Blocks Shorts Tab & Shelf",
        blockedCountToday = 6,
        minutesSavedToday = 34,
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
        blockedTargetLabel = "Blocks For You & Short Feed",
        blockedCountToday = 4,
        minutesSavedToday = 26,
        isBlocked = true,
        kind = AppKind.TIKTOK
    ),
    BlockedApp(
        id = "snapchat",
        name = "Snapchat",
        packageNames = setOf(ShieldEngineConfig.PACKAGE_SNAPCHAT),
        blockedTargetLabel = "Blocks Spotlight Feed",
        blockedCountToday = 2,
        minutesSavedToday = 14,
        isBlocked = true,
        kind = AppKind.SNAPCHAT
    )
)
