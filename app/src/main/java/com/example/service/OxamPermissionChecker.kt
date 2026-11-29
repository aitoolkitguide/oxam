package com.example.service

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.example.diagnostics.CrashDiagnosticsManager
import com.example.diagnostics.DiagnosticCategory
import com.example.diagnostics.DiagnosticSeverity
import com.example.permission.IntentAvailabilityStatus
import java.util.Calendar

data class SettingsLaunchResult(
    val launched: Boolean,
    val usedFallback: Boolean = false,
    val resolvedDescription: String? = null,
    val errorReason: String? = null
)

object OxamPermissionChecker {

    fun isAccessibilityEnabled(context: Context): Boolean {
        return runCatching {
            val expectedComponent = ComponentName(context, OxamAccessibilityService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val componentString = splitter.next()
                val enabledComponent = ComponentName.unflattenFromString(componentString)
                if (enabledComponent == expectedComponent) {
                    return true
                }
            }
            false
        }.getOrDefault(false)
    }

    fun isUsageAccessGranted(context: Context): Boolean {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
            pm.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    fun isNotificationPermissionGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isOverlayPermissionGranted(context: Context): Boolean {
        return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    }

    fun checkIntentAvailability(context: Context, candidates: List<Intent>): IntentAvailabilityStatus {
        val pm = context.packageManager ?: return IntentAvailabilityStatus.UNAVAILABLE
        candidates.forEachIndexed { index, intent ->
            val resolved = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                }
            }.getOrNull()
            if (resolved != null) {
                return if (index == 0) IntentAvailabilityStatus.AVAILABLE else IntentAvailabilityStatus.FALLBACK_AVAILABLE
            }
        }
        return IntentAvailabilityStatus.UNAVAILABLE
    }

    fun accessibilityIntentAvailability(context: Context): IntentAvailabilityStatus {
        return checkIntentAvailability(
            context,
            listOf(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
                appDetailsIntent(context)
            )
        )
    }

    fun usageAccessIntentAvailability(context: Context): IntentAvailabilityStatus {
        return checkIntentAvailability(
            context,
            buildUsageAccessCandidateIntents(context) + listOf(
                Intent(Settings.ACTION_SECURITY_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
        )
    }

    fun queryTodayTargetUsageMinutes(
        context: Context,
        targetPackages: Set<String>
    ): Map<String, Int> {
        if (!isUsageAccessGranted(context) || targetPackages.isEmpty()) {
            return emptyMap()
        }
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyMap()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        val end = System.currentTimeMillis()
        val stats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
        }.getOrNull().orEmpty()

        val result = mutableMapOf<String, Int>()
        stats.forEach { entry ->
            if (entry.packageName in targetPackages) {
                val mins = (entry.totalTimeInForeground / 60_000L).toInt()
                val prev = result[entry.packageName] ?: 0
                result[entry.packageName] = maxOf(prev, mins)
            }
        }
        return result
    }

    fun openAccessibilitySettings(context: Context): Boolean {
        return openAccessibilitySettingsWithResult(context).launched
    }

    fun openAccessibilitySettingsWithResult(context: Context): SettingsLaunchResult {
        return launchFirstResolvable(
            context = context,
            source = "AccessibilitySettings",
            intents = listOf(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS) to "Android Accessibility Settings",
                Intent(Settings.ACTION_SETTINGS) to "Device Settings (open Accessibility -> Oxam)",
                appDetailsIntent(context) to "Oxam App Info"
            )
        )
    }

    fun openAppDetailsForRestrictedSettings(context: Context): Boolean {
        return openAppDetailsForRestrictedSettingsWithResult(context).launched
    }

    fun openAppDetailsForRestrictedSettingsWithResult(context: Context): SettingsLaunchResult {
        return launchFirstResolvable(
            context = context,
            source = "RestrictedSettingsAppInfo",
            intents = listOf(
                appDetailsIntent(context) to "Oxam App Info",
                Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS) to "Installed Applications Settings",
                Intent(Settings.ACTION_SETTINGS) to "Device Settings"
            )
        )
    }

    fun openUsageAccessSettings(context: Context): Boolean {
        return openUsageAccessSettingsWithResult(context).launched
    }

    fun openUsageAccessSettingsWithResult(context: Context): SettingsLaunchResult {
        val candidates = buildUsageAccessCandidateIntents(context)
            .map { it to "Usage Access Settings" } + listOf(
            Intent(Settings.ACTION_SECURITY_SETTINGS) to "Security & Privacy Settings",
            appDetailsIntent(context) to "Oxam App Info",
            Intent(Settings.ACTION_SETTINGS) to "Device Settings"
        )
        return launchFirstResolvable(
            context = context,
            source = "UsageAccessSettings",
            intents = candidates
        )
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        return openBatteryOptimizationSettingsWithResult(context).launched
    }

    fun openBatteryOptimizationSettingsWithResult(context: Context): SettingsLaunchResult {
        val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return launchFirstResolvable(
            context = context,
            source = "BatteryOptimizationSettings",
            intents = listOf(
                directIntent to "Direct Battery Exemption Prompt",
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) to "Battery Optimization List",
                appDetailsIntent(context) to "Oxam App Info -> Battery",
                Intent(Settings.ACTION_SETTINGS) to "Device Settings"
            )
        )
    }

    fun openNotificationSettings(context: Context): Boolean {
        return openNotificationSettingsWithResult(context).launched
    }

    fun openNotificationSettingsWithResult(context: Context): SettingsLaunchResult {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        return launchFirstResolvable(
            context = context,
            source = "NotificationSettings",
            intents = listOf(
                intent to "Oxam Notification Settings",
                appDetailsIntent(context) to "Oxam App Info -> Notifications"
            )
        )
    }

    fun openOemBackgroundSettings(context: Context): Boolean {
        return openOemBackgroundSettingsWithResult(context).launched
    }

    fun openOemBackgroundSettingsWithResult(context: Context): SettingsLaunchResult {
        val manufacturer = (Build.MANUFACTURER ?: "").lowercase()
        val oemIntents = mutableListOf<Pair<Intent, String>>()

        when {
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") -> {
                oemIntents.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity"
                        )
                    ) to "Xiaomi Autostart Manager"
                )
            }
            manufacturer.contains("oppo") || manufacturer.contains("realme") -> {
                oemIntents.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.coloros.safecenter",
                            "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                        )
                    ) to "ColorOS Startup Manager"
                )
                oemIntents.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.oplus.safecenter",
                            "com.oplus.safecenter.permission.startup.StartupAppListActivity"
                        )
                    ) to "Oplus Startup Manager"
                )
            }
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> {
                oemIntents.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.iqoo.secure",
                            "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
                        )
                    ) to "vivo Background Whitelist"
                )
            }
            manufacturer.contains("oneplus") -> {
                oemIntents.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.oneplus.security",
                            "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"
                        )
                    ) to "OnePlus Auto-launch Manager"
                )
            }
            manufacturer.contains("samsung") -> {
                oemIntents.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.samsung.android.lool",
                            "com.samsung.android.sm.ui.battery.BatteryActivity"
                        )
                    ) to "Samsung Device Care Battery"
                )
            }
        }

        oemIntents.add(appDetailsIntent(context) to "Oxam App Info")
        oemIntents.add(Intent(Settings.ACTION_SETTINGS) to "Device Settings")

        return launchFirstResolvable(
            context = context,
            source = "OemBackgroundSettings",
            intents = oemIntents
        )
    }

    fun openOverlaySettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        return launchFirstResolvable(
            context = context,
            source = "OverlaySettings",
            intents = listOf(
                intent to "Overlay Permission Settings",
                appDetailsIntent(context) to "Oxam App Info"
            )
        ).launched
    }

    private fun buildUsageAccessCandidateIntents(context: Context): List<Intent> {
        val list = mutableListOf<Intent>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            list.add(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            )
        }
        list.add(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        return list
    }

    private fun appDetailsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    }

    private fun launchFirstResolvable(
        context: Context,
        source: String,
        intents: List<Pair<Intent, String>>
    ): SettingsLaunchResult {
        val pm = context.packageManager
        var lastError: String? = null

        intents.forEachIndexed { index, (rawIntent, label) ->
            val intent = Intent(rawIntent).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val canResolve = if (pm != null) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    }
                }.getOrNull() != null
            } else {
                true
            }

            if (canResolve) {
                val attempt = runCatching { context.startActivity(intent) }
                if (attempt.isSuccess) {
                    val usedFallback = index > 0
                    if (usedFallback) {
                        CrashDiagnosticsManager.recordEvent(
                            context = context,
                            category = DiagnosticCategory.PERMISSION_FAILURE,
                            severity = DiagnosticSeverity.INFO,
                            source = source,
                            message = "Primary Settings screen unavailable; opened fallback: $label"
                        )
                    }
                    return SettingsLaunchResult(
                        launched = true,
                        usedFallback = usedFallback,
                        resolvedDescription = label
                    )
                } else {
                    lastError = attempt.exceptionOrNull()?.message ?: "Unable to open $label"
                }
            }
        }

        // Last-resort direct start attempt on the primary intent (in case custom ROM package visibility hides resolveActivity)
        intents.firstOrNull()?.let { (rawIntent, label) ->
            val fallbackAttempt = runCatching {
                context.startActivity(Intent(rawIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            if (fallbackAttempt.isSuccess) {
                return SettingsLaunchResult(launched = true, usedFallback = true, resolvedDescription = label)
            }
            lastError = fallbackAttempt.exceptionOrNull()?.message ?: lastError
        }

        val finalReason = lastError ?: "No compatible Android Settings screen found on this device."
        CrashDiagnosticsManager.recordEvent(
            context = context,
            category = DiagnosticCategory.PERMISSION_FAILURE,
            severity = DiagnosticSeverity.HIGH,
            source = source,
            message = "Settings navigation failed: $finalReason"
        )
        return SettingsLaunchResult(
            launched = false,
            usedFallback = false,
            errorReason = finalReason
        )
    }
}
