package com.example.service

import android.app.usage.UsageStatsManager
import android.content.Context
import com.example.permission.PermissionSnapshot
import com.example.permission.SmartPermissionManager
import java.util.Calendar

data class SystemPermissionsStatus(
    val accessibilityEnabled: Boolean,
    val usageAccessGranted: Boolean,
    val deviceAdminActive: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val notificationPermissionGranted: Boolean,
    val snapshot: PermissionSnapshot? = null
)

/**
 * Facade over [SmartPermissionManager] preserving concise status queries and
 * UsageStats aggregation for existing callers.
 */
object OxamPermissionChecker {

    fun checkPermissions(context: Context): SystemPermissionsStatus {
        val snapshot = SmartPermissionManager.inspect(context)
        return SystemPermissionsStatus(
            accessibilityEnabled = snapshot.accessibilityGranted,
            usageAccessGranted = snapshot.usageAccessGranted,
            deviceAdminActive = snapshot.deviceAdminActive,
            batteryOptimizationIgnored = snapshot.batteryOptimizationIgnored,
            notificationPermissionGranted = snapshot.notificationPermissionGranted,
            snapshot = snapshot
        )
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean =
        SmartPermissionManager.isBatteryOptimizationIgnored(context)

    fun hasNotificationPermission(context: Context): Boolean =
        SmartPermissionManager.hasNotificationPermission(context)

    fun isAccessibilityServiceEnabled(context: Context): Boolean =
        SmartPermissionManager.isAccessibilityServiceEnabled(context)

    fun isUsageAccessGranted(context: Context): Boolean =
        SmartPermissionManager.isUsageAccessGranted(context)

    fun queryTodayTargetUsageMinutes(context: Context): Map<String, Int> {
        if (!isUsageAccessGranted(context)) return emptyMap()
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return emptyMap()
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val now = System.currentTimeMillis()
            val aggregated = usm.queryAndAggregateUsageStats(cal.timeInMillis, now)
            val result = mutableMapOf<String, Int>()
            aggregated.forEach { (pkg, usageStats) ->
                val minutes = (usageStats.totalTimeInForeground / 60_000L).toInt()
                if (minutes > 0) {
                    result[pkg] = minutes
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun openAccessibilitySettings(context: Context): Boolean =
        SmartPermissionManager.openAccessibilitySettings(context)

    fun openAppDetailsForRestrictedSettings(context: Context): Boolean =
        SmartPermissionManager.openAppDetailsForRestrictedSettings(context)

    fun openUsageAccessSettings(context: Context): Boolean =
        SmartPermissionManager.openUsageAccessSettings(context)

    fun openBatteryOptimizationSettings(context: Context): Boolean =
        SmartPermissionManager.openBatteryOptimizationSettings(context)

    fun openOemBackgroundSettings(context: Context): Boolean =
        SmartPermissionManager.openOemBackgroundSettings(context)
}
