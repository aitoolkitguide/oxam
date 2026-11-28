package com.example.permission

import android.content.Context
import android.os.Build
import com.example.security.OxamSecureStore
import com.example.service.OxamDevicePolicyHelper
import com.example.service.OxamPermissionChecker
import com.example.service.OxamShieldRepository

object SmartPermissionManager {

    fun inspect(
        context: Context,
        store: OxamSecureStore = OxamSecureStore(context)
    ): PermissionSnapshot {
        val now = System.currentTimeMillis()
        val previousRecords = store.readPermissionRecords()

        val accessibilityEnabled = OxamPermissionChecker.isAccessibilityEnabled(context)
        val serviceConnected = OxamShieldRepository.telemetry.value.isServiceConnected
        val usageGranted = OxamPermissionChecker.isUsageAccessGranted(context)
        val batteryIgnored = OxamPermissionChecker.isBatteryOptimizationIgnored(context)
        val notificationsGranted = OxamPermissionChecker.isNotificationPermissionGranted(context)
        val deviceAdminActive = OxamDevicePolicyHelper.isDeviceAdminActive(context)

        val installOrigin = resolveInstallOrigin(context)
        val restrictedLikely = !accessibilityEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            installOrigin != InstallOrigin.PLAY_STORE

        val accessibilityHealth = when {
            !accessibilityEnabled -> AccessibilityHealthState.NOT_ENABLED
            serviceConnected -> AccessibilityHealthState.ACTIVE_HEALTHY
            else -> AccessibilityHealthState.ENABLED_STOPPED
        }

        val accStatus = resolveNonGrantedOrGranted(
            id = PermissionId.ACCESSIBILITY,
            isGranted = accessibilityEnabled,
            isRestricted = restrictedLikely,
            previousRecords = previousRecords
        )
        val usageStatus = resolveNonGrantedOrGranted(
            id = PermissionId.USAGE_ACCESS,
            isGranted = usageGranted,
            isRestricted = false,
            previousRecords = previousRecords
        )
        val notifStatus = resolveNonGrantedOrGranted(
            id = PermissionId.NOTIFICATIONS,
            isGranted = notificationsGranted,
            isRestricted = false,
            previousRecords = previousRecords
        )
        val batteryStatus = resolveNonGrantedOrGranted(
            id = PermissionId.BATTERY_OPTIMIZATION,
            isGranted = batteryIgnored,
            isRestricted = false,
            previousRecords = previousRecords
        )
        val adminStatus = resolveNonGrantedOrGranted(
            id = PermissionId.DEVICE_ADMIN,
            isGranted = deviceAdminActive,
            isRestricted = false,
            previousRecords = previousRecords
        )

        val diagnostics = listOf(
            PermissionDiagnostic(
                id = PermissionId.ACCESSIBILITY,
                status = accStatus,
                isRequired = true,
                lastVerifiedAt = now,
                detail = when (accessibilityHealth) {
                    AccessibilityHealthState.ACTIVE_HEALTHY -> "Connected and monitoring foreground app switches."
                    AccessibilityHealthState.ENABLED_STOPPED -> "Enabled in Settings; waiting for Android Accessibility binding."
                    AccessibilityHealthState.NOT_ENABLED -> "Required so Oxam can enforce your blocked-apps list during sessions."
                },
                remediationHint = if (restrictedLikely) {
                    "On Android 13+, sideloaded apps require opening App Info -> 3-dot menu -> Allow restricted settings before toggling Accessibility."
                } else {
                    "Open Accessibility Settings and enable Oxam."
                },
                failureReason = when {
                    restrictedLikely -> "Restricted Settings likely active for non-Play installation."
                    !accessibilityEnabled -> "Accessibility Service disabled."
                    !serviceConnected -> "Service enabled but currently unbound by Android."
                    else -> null
                }
            ),
            PermissionDiagnostic(
                id = PermissionId.USAGE_ACCESS,
                status = usageStatus,
                isRequired = true,
                lastVerifiedAt = now,
                detail = if (usageGranted) {
                    "Verified usage statistics access for active diagnostics."
                } else {
                    "Required for accurate app usage visibility and session verification."
                },
                remediationHint = "Open Usage Access settings and allow Oxam.",
                failureReason = if (!usageGranted) "Usage Access permission not granted." else null
            ),
            PermissionDiagnostic(
                id = PermissionId.NOTIFICATIONS,
                status = notifStatus,
                isRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                lastVerifiedAt = now,
                detail = if (notificationsGranted) {
                    "Session countdown and status alerts can be displayed."
                } else {
                    "Required on Android 13+ to show your ongoing protection timer notification."
                },
                remediationHint = "Allow Notifications for Oxam.",
                failureReason = if (!notificationsGranted) "POST_NOTIFICATIONS denied." else null
            ),
            PermissionDiagnostic(
                id = PermissionId.BATTERY_OPTIMIZATION,
                status = batteryStatus,
                isRequired = false,
                lastVerifiedAt = now,
                detail = if (batteryIgnored) {
                    "Excluded from aggressive battery throttling."
                } else {
                    "Recommended so the OS does not suspend your active timer service."
                },
                remediationHint = "Set Oxam battery usage to Unrestricted.",
                failureReason = if (!batteryIgnored) "Battery optimization active." else null
            ),
            PermissionDiagnostic(
                id = PermissionId.DEVICE_ADMIN,
                status = adminStatus,
                isRequired = false,
                lastVerifiedAt = now,
                detail = if (deviceAdminActive) {
                    "Optional Strict Mode tamper warning is armed."
                } else {
                    "Optional: warns before deactivating admin during Strict Mode."
                },
                remediationHint = "Enable optionally if using Strict Mode.",
                failureReason = null
            )
        )

        val newRecords = diagnostics.associate { diag ->
            diag.id to PermissionStateRecord(
                permissionId = diag.id,
                permissionStatus = diag.status,
                lastVerifiedAt = now,
                failureReason = diag.failureReason
            )
        }
        store.savePermissionRecords(newRecords)

        return PermissionSnapshot(
            diagnostics = diagnostics,
            records = newRecords,
            installOrigin = installOrigin,
            oemGuidance = OemCompatibilityManager.detectOemGuidance(),
            accessibilityHealth = accessibilityHealth,
            restrictedSettingsLikely = restrictedLikely,
            lastVerifiedAt = now
        )
    }

    private fun resolveNonGrantedOrGranted(
        id: PermissionId,
        isGranted: Boolean,
        isRestricted: Boolean,
        previousRecords: Map<PermissionId, PermissionStateRecord>
    ): PermissionStatus {
        if (isGranted) return PermissionStatus.GRANTED
        if (isRestricted) return PermissionStatus.RESTRICTED
        val prev = previousRecords[id]?.permissionStatus
        return when (prev) {
            PermissionStatus.REQUESTED, PermissionStatus.DENIED, PermissionStatus.GRANTED -> PermissionStatus.DENIED
            PermissionStatus.UNSUPPORTED, PermissionStatus.ERROR -> prev
            else -> PermissionStatus.NOT_REQUESTED
        }
    }

    private fun resolveInstallOrigin(context: Context): InstallOrigin {
        val installerPackage = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()

        return when (installerPackage) {
            "com.android.vending" -> InstallOrigin.PLAY_STORE
            null -> InstallOrigin.SIDELOAD_OR_ADB
            else -> InstallOrigin.UNKNOWN
        }
    }
}
