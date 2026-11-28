package com.example.permission

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.security.advancedprotection.AdvancedProtectionManager
import android.text.TextUtils
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.example.security.OxamSecureStore
import com.example.service.OxamAccessibilityService
import com.example.service.OxamDevicePolicyHelper
import com.example.service.OxamShieldRepository

/**
 * Centralized, version-aware (Android 9 / API 28 through Android 17 / API 37) Permission Manager.
 *
 * Distinguishes NOT_REQUESTED, REQUESTED, DENIED, RESTRICTED, GRANTED, UNSUPPORTED, and ERROR
 * states, detects sideloading / Android 13+ Restricted Settings / Android 16+ Advanced Protection
 * Mode / enterprise policy blocks, and produces actionable OEM-aware recovery paths.
 */
object SmartPermissionManager {

    private val STORE_INSTALLERS = setOf(
        "com.android.vending", // Google Play Store
        "com.sec.android.app.samsungapps", // Galaxy Store
        "com.amazon.venezia",
        "org.fdroid.fdroid",
        "org.fdroid.basic"
    )

    private val SYSTEM_OR_ADB_INSTALLERS = setOf(
        "com.android.shell",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller"
    )

    data class EnvironmentOverrides(
        val apiLevel: Int = Build.VERSION.SDK_INT,
        val manufacturer: String = Build.MANUFACTURER.orEmpty(),
        val brand: String = Build.BRAND.orEmpty(),
        val installOrigin: InstallOrigin? = null,
        val advancedProtectionEnabled: Boolean? = null
    )

    fun inspect(
        context: Context,
        overrides: EnvironmentOverrides = EnvironmentOverrides()
    ): PermissionSnapshot {
        val apiLevel = overrides.apiLevel
        val oemFamily = OemCompatibilityManager.detectOemFamily(overrides.manufacturer, overrides.brand)
        val installOrigin = overrides.installOrigin ?: detectInstallOrigin(context, apiLevel)
        val isSideloaded = installOrigin == InstallOrigin.SIDELOADED_OR_UNKNOWN ||
            installOrigin == InstallOrigin.SYSTEM_OR_ADB
        val oemGuidance = OemCompatibilityManager.getGuidance(
            oemFamily = oemFamily,
            apiLevel = apiLevel,
            isSideloaded = isSideloaded
        )
        val aapmEnabled = overrides.advancedProtectionEnabled ?: isAdvancedProtectionEnabled(context, apiLevel)
        val bgRestricted = isBackgroundRestricted(context)
        val policyBlocksA11y = doesDevicePolicyBlockAccessibility(context)

        val telemetry = OxamShieldRepository.telemetry.value
        val a11yEnabledInSettings = isAccessibilityServiceEnabled(context)
        val a11yRequestedBefore = OxamSecureStore.wasPermissionRequested(context, PermissionId.ACCESSIBILITY_SERVICE.name)
        val usageRequestedBefore = OxamSecureStore.wasPermissionRequested(context, PermissionId.USAGE_ACCESS.name)
        val notifRequestedBefore = OxamSecureStore.wasPermissionRequested(context, PermissionId.POST_NOTIFICATIONS.name)
        val batteryRequestedBefore = OxamSecureStore.wasPermissionRequested(context, PermissionId.BATTERY_OPTIMIZATION.name)

        val a11yHealth = AccessibilityHealthState(
            permissionEnabledInSettings = a11yEnabledInSettings,
            serviceBoundAndConnected = telemetry.isServiceConnected,
            serviceOperational = a11yEnabledInSettings && telemetry.isServiceOperational,
            disconnectedUnexpectedly = telemetry.disconnectedUnexpectedly,
            lastDisconnectReason = telemetry.lastDisconnectReason,
            unexpectedDisconnectCount = telemetry.unexpectedDisconnectCount
        )

        val a11yDiagnostic = buildAccessibilityDiagnostic(
            apiLevel = apiLevel,
            enabledInSettings = a11yEnabledInSettings,
            requestedBefore = a11yRequestedBefore,
            installOrigin = installOrigin,
            aapmEnabled = aapmEnabled,
            policyBlocksA11y = policyBlocksA11y,
            oemFamily = oemFamily,
            health = a11yHealth
        )

        val usageGranted = isUsageAccessGranted(context, apiLevel)
        val usageDiagnostic = PermissionDiagnostic(
            id = PermissionId.USAGE_ACCESS,
            title = "Usage Access",
            isRequired = true,
            state = when {
                usageGranted -> PermissionState.GRANTED
                usageRequestedBefore -> PermissionState.DENIED
                else -> PermissionState.NOT_REQUESTED
            },
            supportedApiRange = 28..37,
            settingsActionDescription = if (apiLevel >= Build.VERSION_CODES.Q) {
                "Settings → Apps → Special app access → Usage access → Oxam"
            } else {
                "Settings → Security & privacy → Usage access → Oxam"
            },
            verificationMethod = if (apiLevel >= Build.VERSION_CODES.Q) {
                "AppOpsManager.unsafeCheckOpNoThrow(OPSTR_GET_USAGE_STATS) + UsageStatsManager"
            } else {
                "AppOpsManager.checkOpNoThrow(OPSTR_GET_USAGE_STATS) + UsageStatsManager"
            },
            failureReason = if (!usageGranted && usageRequestedBefore) {
                "Usage Access is still disabled for Oxam."
            } else null,
            recoverySteps = if (!usageGranted) {
                listOf(
                    "Tap Grant Access to open Usage Access settings.",
                    "Locate Oxam in the list and switch 'Permit usage access' ON.",
                    "Return to Oxam so status re-verifies automatically."
                )
            } else emptyList()
        )

        val overlayDeclared = isManifestPermissionDeclared(context, Manifest.permission.SYSTEM_ALERT_WINDOW)
        val overlayGranted = if (overlayDeclared) Settings.canDrawOverlays(context) else false
        val overlayDiagnostic = if (!overlayDeclared) {
            PermissionDiagnostic(
                id = PermissionId.DISPLAY_OVER_OTHER_APPS,
                title = "Display Over Other Apps",
                isRequired = false,
                state = PermissionState.UNSUPPORTED,
                supportedApiRange = 28..37,
                settingsActionDescription = "Not requested (uses Accessibility global actions & Activities)",
                verificationMethod = "Manifest inspection (least-privilege minimized)",
                failureReason = null,
                recoverySteps = emptyList()
            )
        } else {
            PermissionDiagnostic(
                id = PermissionId.DISPLAY_OVER_OTHER_APPS,
                title = "Display Over Other Apps",
                isRequired = false,
                state = if (overlayGranted) PermissionState.GRANTED else PermissionState.NOT_REQUESTED,
                supportedApiRange = 28..37,
                settingsActionDescription = "Settings → Apps → Special app access → Display over other apps",
                verificationMethod = "Settings.canDrawOverlays(context)",
                failureReason = null,
                recoverySteps = emptyList()
            )
        }

        val fgsDeclared = isManifestPermissionDeclared(context, Manifest.permission.FOREGROUND_SERVICE)
        val fgsSpecialDeclared = apiLevel < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            isManifestPermissionDeclared(context, "android.permission.FOREGROUND_SERVICE_SPECIAL_USE")
        val fgsState = when {
            !fgsDeclared || !fgsSpecialDeclared -> PermissionState.ERROR
            bgRestricted -> PermissionState.RESTRICTED
            else -> PermissionState.GRANTED
        }
        val fgsDiagnostic = PermissionDiagnostic(
            id = PermissionId.FOREGROUND_SERVICE,
            title = "Foreground Protection Service",
            isRequired = true,
            state = fgsState,
            supportedApiRange = 28..37,
            settingsActionDescription = "Manifest foregroundServiceType=specialUse",
            verificationMethod = "Manifest check + ActivityManager.isBackgroundRestricted()",
            failureReason = when (fgsState) {
                PermissionState.RESTRICTED -> "System background battery restriction is active; Android may block or kill Oxam's foreground timer service."
                PermissionState.ERROR -> "Foreground service permission missing in manifest."
                else -> null
            },
            recoverySteps = if (fgsState == PermissionState.RESTRICTED) {
                oemGuidance.manualSteps
            } else emptyList()
        )

        val notifGranted = hasNotificationPermission(context, apiLevel)
        val notifState = when {
            apiLevel < Build.VERSION_CODES.TIRAMISU -> PermissionState.GRANTED
            notifGranted -> PermissionState.GRANTED
            notifRequestedBefore -> PermissionState.DENIED
            else -> PermissionState.NOT_REQUESTED
        }
        val notifDiagnostic = PermissionDiagnostic(
            id = PermissionId.POST_NOTIFICATIONS,
            title = "Session Notifications",
            isRequired = false,
            state = notifState,
            supportedApiRange = 33..37,
            settingsActionDescription = "App notification settings",
            verificationMethod = if (apiLevel >= Build.VERSION_CODES.TIRAMISU) {
                "ContextCompat.checkSelfPermission(POST_NOTIFICATIONS)"
            } else {
                "Implicitly granted below Android 13 (API 33)"
            },
            failureReason = if (!notifGranted) {
                "Notifications are disabled on Android 13+; session status and recovery alerts won't appear in the status bar."
            } else null,
            recoverySteps = if (!notifGranted) {
                listOf("Open Oxam App Info → Notifications → Allow notifications.")
            } else emptyList()
        )

        val batteryIgnored = isBatteryOptimizationIgnored(context)
        val batteryState = when {
            batteryIgnored && !bgRestricted -> PermissionState.GRANTED
            bgRestricted -> PermissionState.RESTRICTED
            batteryRequestedBefore -> PermissionState.DENIED
            else -> PermissionState.NOT_REQUESTED
        }
        val batteryDiagnostic = PermissionDiagnostic(
            id = PermissionId.BATTERY_OPTIMIZATION,
            title = "Battery Exclusion",
            isRequired = false,
            state = batteryState,
            supportedApiRange = 28..37,
            settingsActionDescription = "Battery optimization exemption / Unrestricted battery",
            verificationMethod = "PowerManager.isIgnoringBatteryOptimizations + ActivityManager.isBackgroundRestricted",
            failureReason = when (batteryState) {
                PermissionState.RESTRICTED -> "App is in Android 'Restricted' background battery mode; OS will terminate focus protection."
                PermissionState.DENIED -> "Battery optimization is still enabled; ${oemFamily.displayName} may pause Accessibility in the background."
                else -> null
            },
            recoverySteps = oemGuidance.manualSteps
        )

        val diagnostics = mapOf(
            PermissionId.ACCESSIBILITY_SERVICE to a11yDiagnostic,
            PermissionId.USAGE_ACCESS to usageDiagnostic,
            PermissionId.DISPLAY_OVER_OTHER_APPS to overlayDiagnostic,
            PermissionId.FOREGROUND_SERVICE to fgsDiagnostic,
            PermissionId.POST_NOTIFICATIONS to notifDiagnostic,
            PermissionId.BATTERY_OPTIMIZATION to batteryDiagnostic
        )

        return PermissionSnapshot(
            androidApiLevel = apiLevel,
            androidVersionLabel = formatAndroidVersionLabel(apiLevel),
            oemFamily = oemFamily,
            oemGuidance = oemGuidance,
            installOrigin = installOrigin,
            isAdvancedProtectionEnabled = aapmEnabled,
            isBackgroundRestricted = bgRestricted,
            devicePolicyBlocksAccessibility = policyBlocksA11y,
            accessibilityHealth = a11yHealth,
            deviceAdminActive = OxamDevicePolicyHelper.isDeviceAdminActive(context),
            isDeviceOwner = OxamDevicePolicyHelper.isDeviceOwner(context),
            isProfileOwner = OxamDevicePolicyHelper.isProfileOwner(context),
            diagnostics = diagnostics
        )
    }

    private fun buildAccessibilityDiagnostic(
        apiLevel: Int,
        enabledInSettings: Boolean,
        requestedBefore: Boolean,
        installOrigin: InstallOrigin,
        aapmEnabled: Boolean,
        policyBlocksA11y: Boolean,
        oemFamily: OemFamily,
        health: AccessibilityHealthState
    ): PermissionDiagnostic {
        val isSideloaded = installOrigin == InstallOrigin.SIDELOADED_OR_UNKNOWN ||
            installOrigin == InstallOrigin.SYSTEM_OR_ADB
        val restrictedByAndroid13Plus = !enabledInSettings &&
            apiLevel >= Build.VERSION_CODES.TIRAMISU &&
            isSideloaded

        val state = when {
            enabledInSettings && health.disconnectedUnexpectedly -> PermissionState.ERROR
            enabledInSettings -> PermissionState.GRANTED
            policyBlocksA11y || aapmEnabled -> PermissionState.RESTRICTED
            restrictedByAndroid13Plus && requestedBefore -> PermissionState.RESTRICTED
            requestedBefore -> PermissionState.DENIED
            else -> PermissionState.NOT_REQUESTED
        }

        val restrictedLikely = !enabledInSettings && (restrictedByAndroid13Plus || aapmEnabled || policyBlocksA11y)

        val failureReason = when {
            enabledInSettings && health.disconnectedUnexpectedly ->
                "Accessibility permission is ON, but the service disconnected unexpectedly (${health.lastDisconnectReason ?: "terminated by OS"})."
            enabledInSettings && !health.serviceBoundAndConnected ->
                "Accessibility permission is ON, waiting for Android to bind OxamAccessibilityService."
            policyBlocksA11y ->
                "Your device administrator/work policy restricts which Accessibility Services can be enabled."
            aapmEnabled ->
                "Android Advanced Protection Mode is enabled. Sideloaded or non-accessibility-tool services are blocked by system policy."
            restrictedByAndroid13Plus && requestedBefore ->
                "Android Restricted Settings likely blocked Accessibility ('App was denied access') because Oxam was not installed from Google Play."
            restrictedByAndroid13Plus ->
                "Because Oxam was installed outside Google Play on Android ${formatAndroidVersionLabel(apiLevel)}, Android may show 'Restricted setting / App was denied access' until authorized in App Info."
            requestedBefore && !enabledInSettings ->
                "Accessibility Service is still turned off in Settings."
            else -> null
        }

        val recoverySteps = buildList {
            if (!enabledInSettings) {
                if (policyBlocksA11y) {
                    add("Contact your device administrator to allowlist package com.aistudio.oxam.f7k2qx for Accessibility.")
                } else if (aapmEnabled) {
                    add("Android Advanced Protection Mode blocks sideloaded Accessibility permissions. Install Oxam from a trusted store or review Settings → Security & privacy → Advanced Protection.")
                } else if (restrictedByAndroid13Plus) {
                    add("Step 1: Tap 'Open Accessibility Settings' and try toggling Oxam ON once (if Android hasn't shown the block yet, the menu option remains hidden).")
                    add("Step 2: Tap 'Open App Info' below (Settings → Apps → Oxam).")
                    add("Step 3: Tap the three-dot menu (⋮) in the top-right corner and select 'Allow restricted settings'.")
                    add("Step 4: Confirm with your device PIN, pattern, password, or biometric.")
                    add("Step 5: Return to Accessibility Settings, enable Oxam, then come back to Oxam to verify.")
                    if (oemFamily == OemFamily.SAMSUNG && apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        add("Samsung One UI note: If the ⋮ menu does not show 'Allow restricted settings', check Settings → Security and privacy → Auto Blocker.")
                    } else if (apiLevel >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                        add("Android 15+ note: Some non-session APK installers cannot unlock Restricted Settings via App Info. Installing via Google Play or a session-based installer resolves this.")
                    }
                } else {
                    add("Open Settings → Accessibility → Oxam and turn Use Oxam ON.")
                }
            } else if (health.disconnectedUnexpectedly) {
                add("Toggle Oxam OFF then ON in Accessibility Settings, and disable battery optimization so the OS does not kill the service.")
            }
        }

        return PermissionDiagnostic(
            id = PermissionId.ACCESSIBILITY_SERVICE,
            title = "Accessibility Service",
            isRequired = true,
            state = state,
            supportedApiRange = 28..37,
            settingsActionDescription = "Settings → Accessibility → Oxam",
            verificationMethod = "AccessibilityManager.getEnabledAccessibilityServiceList + Settings.Secure + onServiceConnected heartbeat",
            failureReason = failureReason,
            recoverySteps = recoverySteps,
            restrictedSettingsLikely = restrictedLikely,
            advancedProtectionBlocked = aapmEnabled || policyBlocksA11y
        )
    }

    fun detectInstallOrigin(
        context: Context,
        apiLevel: Int = Build.VERSION.SDK_INT
    ): InstallOrigin {
        return runCatching {
            val pm = context.packageManager
            if (apiLevel >= Build.VERSION_CODES.R) {
                val info = pm.getInstallSourceInfo(context.packageName)
                val installer = info.installingPackageName ?: info.initiatingPackageName
                if (apiLevel >= Build.VERSION_CODES.TIRAMISU) {
                    when (info.packageSource) {
                        PackageInstaller.PACKAGE_SOURCE_STORE -> {
                            return if (installer == "com.android.vending") {
                                InstallOrigin.PLAY_STORE
                            } else {
                                InstallOrigin.SESSION_INSTALLER
                            }
                        }
                        PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE,
                        PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE,
                        PackageInstaller.PACKAGE_SOURCE_OTHER -> return InstallOrigin.SIDELOADED_OR_UNKNOWN
                    }
                }
                classifyInstallerPackage(installer)
            } else {
                @Suppress("DEPRECATION")
                val installer = pm.getInstallerPackageName(context.packageName)
                classifyInstallerPackage(installer)
            }
        }.getOrDefault(InstallOrigin.SIDELOADED_OR_UNKNOWN)
    }

    private fun classifyInstallerPackage(installer: String?): InstallOrigin {
        return when {
            installer == null -> InstallOrigin.SIDELOADED_OR_UNKNOWN
            installer == "com.android.vending" -> InstallOrigin.PLAY_STORE
            installer in STORE_INSTALLERS -> InstallOrigin.SESSION_INSTALLER
            installer in SYSTEM_OR_ADB_INSTALLERS -> InstallOrigin.SYSTEM_OR_ADB
            else -> InstallOrigin.SIDELOADED_OR_UNKNOWN
        }
    }

    fun isAdvancedProtectionEnabled(
        context: Context,
        apiLevel: Int = Build.VERSION.SDK_INT
    ): Boolean {
        if (apiLevel < 36) return false
        return runCatching {
            val aapm = context.getSystemService(AdvancedProtectionManager::class.java)
            aapm?.isAdvancedProtectionEnabled == true
        }.getOrDefault(false)
    }

    fun isBackgroundRestricted(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return false
        return runCatching { am.isBackgroundRestricted }.getOrDefault(false)
    }

    fun doesDevicePolicyBlockAccessibility(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        if (!OxamDevicePolicyHelper.isDeviceOwner(context) && !OxamDevicePolicyHelper.isProfileOwner(context)) {
            return false
        }
        return runCatching {
            val admin = OxamDevicePolicyHelper.getAdminComponent(context)
            val permitted = dpm.getPermittedAccessibilityServices(admin)
            permitted != null && !permitted.contains(context.packageName)
        }.getOrDefault(false)
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, OxamAccessibilityService::class.java)

        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val enabledServices = runCatching {
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        }.getOrNull()
        if (enabledServices != null) {
            for (service in enabledServices) {
                val resolveInfo = service.resolveInfo?.serviceInfo ?: continue
                if (resolveInfo.packageName == expectedComponent.packageName &&
                    resolveInfo.name == expectedComponent.className
                ) {
                    return true
                }
            }
        }

        val accessibilityEnabled = runCatching {
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
                0
            )
        }.getOrDefault(0)
        if (accessibilityEnabled != 1) return false

        val enabledSetting = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull() ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledSetting)
        val flattened = expectedComponent.flattenToString()
        val shortFlattened = expectedComponent.flattenToShortString()
        while (splitter.hasNext()) {
            val componentStr = splitter.next()
            if (componentStr.equals(flattened, ignoreCase = true) ||
                componentStr.equals(shortFlattened, ignoreCase = true)
            ) {
                return true
            }
        }
        return false
    }

    fun isUsageAccessGranted(
        context: Context,
        apiLevel: Int = Build.VERSION.SDK_INT
    ): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (apiLevel >= Build.VERSION_CODES.Q) {
            runCatching {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }.getOrDefault(AppOpsManager.MODE_ERRORED)
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }.getOrDefault(AppOpsManager.MODE_ERRORED)
        }

        if (mode == AppOpsManager.MODE_ALLOWED) return true
        if (mode != AppOpsManager.MODE_DEFAULT) return false

        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return false
            val now = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60_000L, now)
            stats != null && stats.isNotEmpty()
        }.getOrDefault(false)
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        return runCatching {
            powerManager.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    fun hasNotificationPermission(
        context: Context,
        apiLevel: Int = Build.VERSION.SDK_INT
    ): Boolean {
        if (apiLevel < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isManifestPermissionDeclared(context: Context, permission: String): Boolean {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            }
            info.requestedPermissions?.any { it == permission } == true
        }.getOrDefault(false)
    }

    fun markRequested(context: Context, id: PermissionId) {
        OxamSecureStore.markPermissionRequested(context, id.name)
    }

    fun buildAccessibilitySettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildAppDetailsSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildUsageAccessSettingsIntent(
        context: Context,
        apiLevel: Int = Build.VERSION.SDK_INT
    ): Intent {
        if (apiLevel >= Build.VERSION_CODES.Q) {
            val pkgIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (OemCompatibilityManager.isResolvable(context, pkgIntent)) {
                return pkgIntent
            }
        }
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildBatteryOptimizationSettingsIntent(context: Context): Intent {
        val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (OemCompatibilityManager.isResolvable(context, batteryIntent)) {
            return batteryIntent
        }
        return OemCompatibilityManager.buildOemBackgroundSettingsIntent(context)
    }

    fun openAccessibilitySettings(context: Context): Boolean {
        markRequested(context, PermissionId.ACCESSIBILITY_SERVICE)
        return launchSafely(context, buildAccessibilitySettingsIntent(context))
    }

    fun openAppDetailsForRestrictedSettings(context: Context): Boolean {
        markRequested(context, PermissionId.ACCESSIBILITY_SERVICE)
        return launchSafely(context, buildAppDetailsSettingsIntent(context))
    }

    fun openUsageAccessSettings(context: Context): Boolean {
        markRequested(context, PermissionId.USAGE_ACCESS)
        return launchSafely(context, buildUsageAccessSettingsIntent(context))
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        markRequested(context, PermissionId.BATTERY_OPTIMIZATION)
        return launchSafely(context, buildBatteryOptimizationSettingsIntent(context))
    }

    fun openOemBackgroundSettings(context: Context): Boolean {
        markRequested(context, PermissionId.BATTERY_OPTIMIZATION)
        return launchSafely(context, OemCompatibilityManager.buildOemBackgroundSettingsIntent(context))
    }

    private fun launchSafely(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }

    fun formatAndroidVersionLabel(apiLevel: Int): String = when (apiLevel) {
        28 -> "Android 9 (API 28)"
        29 -> "Android 10 (API 29)"
        30 -> "Android 11 (API 30)"
        31 -> "Android 12 (API 31)"
        32 -> "Android 12L (API 32)"
        33 -> "Android 13 (API 33)"
        34 -> "Android 14 (API 34)"
        35 -> "Android 15 (API 35)"
        36 -> "Android 16 (API 36)"
        37 -> "Android 17 (API 37)"
        else -> "Android API $apiLevel"
    }
}
