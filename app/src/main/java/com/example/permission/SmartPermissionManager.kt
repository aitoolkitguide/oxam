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
        val overlayGranted = OxamPermissionChecker.isOverlayPermissionGranted(context)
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

        val accStatus = resolvePermissionStatus(
            id = PermissionId.ACCESSIBILITY,
            isGranted = accessibilityEnabled,
            isRestricted = restrictedLikely,
            previous = previousRecords[PermissionId.ACCESSIBILITY]
        )
        val usageStatus = resolvePermissionStatus(
            id = PermissionId.USAGE_ACCESS,
            isGranted = usageGranted,
            isRestricted = false,
            previous = previousRecords[PermissionId.USAGE_ACCESS]
        )
        val notifStatus = resolvePermissionStatus(
            id = PermissionId.NOTIFICATIONS,
            isGranted = notificationsGranted,
            isRestricted = false,
            previous = previousRecords[PermissionId.NOTIFICATIONS]
        )
        val batteryStatus = resolvePermissionStatus(
            id = PermissionId.BATTERY_OPTIMIZATION,
            isGranted = batteryIgnored,
            isRestricted = false,
            previous = previousRecords[PermissionId.BATTERY_OPTIMIZATION]
        )
        val overlayStatus = resolvePermissionStatus(
            id = PermissionId.OVERLAY,
            isGranted = overlayGranted,
            isRestricted = false,
            previous = previousRecords[PermissionId.OVERLAY]
        )
        val adminStatus = resolvePermissionStatus(
            id = PermissionId.DEVICE_ADMIN,
            isGranted = deviceAdminActive,
            isRestricted = false,
            previous = previousRecords[PermissionId.DEVICE_ADMIN]
        )

        val diagnostics = listOf(
            PermissionDiagnostic(
                id = PermissionId.ACCESSIBILITY,
                status = accStatus,
                isRequired = true,
                firstGrantedAt = resolveFirstGranted(accStatus, previousRecords[PermissionId.ACCESSIBILITY], now),
                lastVerifiedAt = now,
                detail = when (accessibilityHealth) {
                    AccessibilityHealthState.ACTIVE_HEALTHY -> "Connected and monitoring foreground app switches."
                    AccessibilityHealthState.ENABLED_STOPPED -> "Enabled in Android Settings; waiting for system service binding."
                    AccessibilityHealthState.NOT_ENABLED -> "Required so Oxam can actively block distraction apps during focus sessions."
                },
                remediationHint = if (restrictedLikely) {
                    "On Android 13+, sideloaded apps require opening App Info -> 3-dot menu -> Allow restricted settings before toggling Accessibility."
                } else if (accStatus == PermissionStatus.REVOKED) {
                    "Accessibility was revoked. Re-enable Oxam in Android Accessibility Settings to resume app protection."
                } else {
                    "Open Accessibility Settings and enable Oxam."
                },
                failureReason = when {
                    accStatus == PermissionStatus.REVOKED -> "Accessibility Service was manually revoked in Settings."
                    restrictedLikely -> "Restricted Settings active for non-Play installation."
                    !accessibilityEnabled -> "Accessibility Service disabled."
                    !serviceConnected -> "Service enabled but currently unbound by Android."
                    else -> null
                }
            ),
            PermissionDiagnostic(
                id = PermissionId.USAGE_ACCESS,
                status = usageStatus,
                isRequired = true,
                firstGrantedAt = resolveFirstGranted(usageStatus, previousRecords[PermissionId.USAGE_ACCESS], now),
                lastVerifiedAt = now,
                detail = if (usageGranted) {
                    "Verified usage statistics access for active telemetry and app blocking."
                } else {
                    "Required for accurate app usage visibility and session enforcement."
                },
                remediationHint = if (usageStatus == PermissionStatus.REVOKED) {
                    "Usage Access was revoked. Open Usage Access settings and re-authorize Oxam."
                } else {
                    "Open Usage Access settings and allow Oxam."
                },
                failureReason = if (!usageGranted) {
                    if (usageStatus == PermissionStatus.REVOKED) "Usage Access was manually revoked in Settings." else "Usage Access permission not granted."
                } else null
            ),
            PermissionDiagnostic(
                id = PermissionId.NOTIFICATIONS,
                status = notifStatus,
                isRequired = false,
                firstGrantedAt = resolveFirstGranted(notifStatus, previousRecords[PermissionId.NOTIFICATIONS], now),
                lastVerifiedAt = now,
                detail = if (notificationsGranted) {
                    "Session countdown and status alerts are authorized."
                } else {
                    "Recommended so Oxam can show your ongoing protection timer notification."
                },
                remediationHint = "Allow Notifications for Oxam in Android Settings.",
                failureReason = if (!notificationsGranted) "Notifications disabled." else null
            ),
            PermissionDiagnostic(
                id = PermissionId.BATTERY_OPTIMIZATION,
                status = batteryStatus,
                isRequired = false,
                firstGrantedAt = resolveFirstGranted(batteryStatus, previousRecords[PermissionId.BATTERY_OPTIMIZATION], now),
                lastVerifiedAt = now,
                detail = if (batteryIgnored) {
                    "Excluded from background battery throttling."
                } else {
                    "Recommended so the OS does not suspend your active timer service."
                },
                remediationHint = "Set Oxam battery usage to Unrestricted in Android Settings.",
                failureReason = if (!batteryIgnored) "Battery optimization active." else null
            ),
            PermissionDiagnostic(
                id = PermissionId.OVERLAY,
                status = overlayStatus,
                isRequired = false,
                firstGrantedAt = resolveFirstGranted(overlayStatus, previousRecords[PermissionId.OVERLAY], now),
                lastVerifiedAt = now,
                detail = if (overlayGranted) {
                    "Overlay authorization verified for instant blocking surface."
                } else {
                    "Optional: allows drawing an instant block shield over blocked applications."
                },
                remediationHint = "Allow Display Over Other Apps for Oxam in Settings.",
                failureReason = if (!overlayGranted) "Overlay permission not granted." else null
            ),
            PermissionDiagnostic(
                id = PermissionId.DEVICE_ADMIN,
                status = adminStatus,
                isRequired = false,
                firstGrantedAt = resolveFirstGranted(adminStatus, previousRecords[PermissionId.DEVICE_ADMIN], now),
                lastVerifiedAt = now,
                detail = if (deviceAdminActive) {
                    "Optional Strict Mode tamper warning is armed."
                } else {
                    "Optional: warns before deactivating admin during Strict Mode."
                },
                remediationHint = "Enable optionally if using Strict Mode hardening.",
                failureReason = null
            )
        )

        val newRecords = diagnostics.associate { diag ->
            diag.id to PermissionStateRecord(
                permissionId = diag.id,
                permissionStatus = diag.status,
                isRequired = diag.isRequired,
                firstGrantedAt = diag.firstGrantedAt,
                lastVerifiedAt = now,
                failureReason = diag.failureReason,
                recoveryInstructions = diag.remediationHint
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

    private fun resolvePermissionStatus(
        id: PermissionId,
        isGranted: Boolean,
        isRestricted: Boolean,
        previous: PermissionStateRecord?
    ): PermissionStatus {
        if (isGranted) return PermissionStatus.GRANTED
        if (isRestricted) return PermissionStatus.RESTRICTED
        val wasPreviouslyGranted = previous?.permissionStatus == PermissionStatus.GRANTED ||
            previous?.firstGrantedAt != null
        if (wasPreviouslyGranted) {
            return PermissionStatus.REVOKED
        }
        return when (previous?.permissionStatus) {
            PermissionStatus.REQUESTED, PermissionStatus.DENIED -> PermissionStatus.DENIED
            PermissionStatus.UNSUPPORTED, PermissionStatus.ERROR -> previous.permissionStatus
            else -> PermissionStatus.NOT_REQUESTED
        }
    }

    private fun resolveFirstGranted(
        status: PermissionStatus,
        previous: PermissionStateRecord?,
        now: Long
    ): Long? {
        return when {
            previous?.firstGrantedAt != null -> previous.firstGrantedAt
            status == PermissionStatus.GRANTED -> now
            else -> null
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
