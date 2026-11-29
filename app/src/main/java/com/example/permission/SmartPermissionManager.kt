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
        val oemGuidance = OemCompatibilityManager.detectOemGuidance()

        val accessibilityEnabled = OxamPermissionChecker.isAccessibilityEnabled(context)
        val serviceConnected = OxamShieldRepository.telemetry.value.isServiceConnected
        val usageGranted = OxamPermissionChecker.isUsageAccessGranted(context)
        val batteryIgnored = OxamPermissionChecker.isBatteryOptimizationIgnored(context)
        val notificationsGranted = OxamPermissionChecker.isNotificationPermissionGranted(context)
        val deviceAdminActive = OxamDevicePolicyHelper.isDeviceAdminActive(context)

        val installOrigin = resolveInstallOrigin(context)
        val accPrev = previousRecords[PermissionId.ACCESSIBILITY]
        val accPreviouslyGranted = accPrev?.permissionStatus == PermissionStatus.GRANTED ||
            accPrev?.firstGrantedAt != null

        if (accessibilityEnabled) {
            store.resetAccessibilityRestrictionSignals()
        } else if (store.isAccessibilityReturnPending()) {
            store.clearAccessibilityReturnPending()
        }

        val accSettingsAttempts = if (accessibilityEnabled) 0 else store.getAccessibilitySettingsAttempts()
        val restrictedConfirmed = !accessibilityEnabled && store.isRestrictedSettingsConfirmed()
        val lastPermError = if (accessibilityEnabled) null else store.readLastPermissionError()
        val restrictedSuspected = !accessibilityEnabled &&
            !restrictedConfirmed &&
            !accPreviouslyGranted &&
            lastPermError == null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            accSettingsAttempts >= 1

        val accessibilityState = when {
            accessibilityEnabled && serviceConnected -> AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED
            accessibilityEnabled -> AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED
            lastPermError != null -> AccessibilityStateMachine.PERMISSION_ERROR
            restrictedConfirmed -> AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED
            restrictedSuspected -> AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED
            else -> AccessibilityStateMachine.ACCESSIBILITY_DISABLED
        }

        val accessibilityHealth = when {
            !accessibilityEnabled -> AccessibilityHealthState.NOT_ENABLED
            serviceConnected -> AccessibilityHealthState.ACTIVE_HEALTHY
            else -> AccessibilityHealthState.ENABLED_STOPPED
        }

        val accStatus = when (accessibilityState) {
            AccessibilityStateMachine.ACCESSIBILITY_ENABLED,
            AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED,
            AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED -> PermissionStatus.GRANTED
            AccessibilityStateMachine.PERMISSION_ERROR -> PermissionStatus.ERROR
            AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED -> PermissionStatus.RESTRICTED
            AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED -> PermissionStatus.DENIED
            AccessibilityStateMachine.ACCESSIBILITY_DISABLED -> resolvePermissionStatus(
                isGranted = false,
                isRestricted = false,
                isSupported = true,
                previous = accPrev
            )
        }

        val usageStatus = resolvePermissionStatus(
            isGranted = usageGranted,
            isRestricted = false,
            isSupported = true,
            previous = previousRecords[PermissionId.USAGE_ACCESS]
        )

        val notificationsSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val notifStatus = resolvePermissionStatus(
            isGranted = notificationsGranted,
            isRestricted = false,
            isSupported = notificationsSupported,
            previous = previousRecords[PermissionId.NOTIFICATIONS]
        )

        val batteryStatus = resolvePermissionStatus(
            isGranted = batteryIgnored,
            isRestricted = false,
            isSupported = true,
            previous = previousRecords[PermissionId.BATTERY_OPTIMIZATION]
        )

        val adminStatus = resolvePermissionStatus(
            isGranted = deviceAdminActive,
            isRestricted = false,
            isSupported = true,
            previous = previousRecords[PermissionId.DEVICE_ADMIN]
        )

        val accSteps = when (accessibilityState) {
            AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED -> listOf(
                "Tap Open App Info below.",
                "Tap the 3-dot menu (⋮) in the top-right corner of App Info.",
                "Choose \"Allow restricted settings\" and confirm with your device lock.",
                "Return to Oxam, then open Accessibility Settings to turn Oxam ON."
            )
            AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED -> listOf(
                "Accessibility permission is already granted — do not worry about reinstalling.",
                "Tap Verify Service below or wait a few seconds for Android to finish binding.",
                "If it stays disconnected, open Accessibility Settings and toggle Oxam OFF and back ON."
            )
            else -> listOf(
                "Tap Open Accessibility Settings below.",
                "Find Oxam (often under 'Downloaded apps' or 'Installed services').",
                "Turn ON the Oxam switch and confirm the Android accessibility prompt.",
                "Return to Oxam — status updates automatically."
            )
        }

        val accTroubleshooting = buildList {
            add("If Oxam doesn't appear on the main Accessibility page, look inside 'Downloaded apps' or 'Installed services'.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add("On Android ${Build.VERSION.RELEASE}, if the Oxam switch is greyed out with a 'Restricted setting' notice, use Restricted Settings Recovery.")
            }
            addAll(oemGuidance.manualSteps)
        }

        val usageSteps = listOf(
            "Tap Open Usage Access Settings below.",
            "Locate Oxam in the Usage Access list.",
            "Turn on 'Permit usage access' and return to Oxam."
        )

        val usageTroubleshooting = listOf(
            "If the list is long, use the Search icon in Settings to type 'Oxam'.",
            "Verify your device profile is the primary owner account (work profiles restrict Usage Access)."
        )

        val notifSteps = if (notificationsSupported) {
            listOf(
                "Tap Allow Notifications below when prompted by Android.",
                "If previously dismissed, open Notification Settings and turn ON 'Show notifications'."
            )
        } else {
            listOf("Included automatically on Android ${Build.VERSION.RELEASE} — no permission prompt required.")
        }

        val batterySteps = listOf(
            "Tap Configure Battery to exclude Oxam from background sleep.",
            "Choose 'Unrestricted' or 'Don't optimize' if shown.",
            *oemGuidance.manualSteps.toTypedArray()
        )

        val adminSteps = listOf(
            "Tap Enable Device Admin only if you want an extra uninstall warning during Strict Mode.",
            "Confirm activation on the Android Device Admin screen."
        )

        // Activity-based StrictLockBlockActivity enforces blocking; SYSTEM_ALERT_WINDOW is not used or requested.
        val diagnostics = listOf(
            PermissionDiagnostic(
                id = PermissionId.ACCESSIBILITY,
                status = accStatus,
                isRequired = true,
                firstGrantedAt = resolveFirstGranted(accStatus, accPrev, now),
                lastVerifiedAt = now,
                detail = when (accessibilityState) {
                    AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED ->
                        "Connected and guarding selected applications during active focus sessions."
                    AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED ->
                        "Accessibility permission is granted, but Android hasn't bound the service yet."
                    AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED ->
                        "Restricted Settings authorization is needed in App Info before Android lets you turn Oxam on."
                    AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED ->
                        "Returned from Settings with Accessibility still off. Follow the steps below or check if the toggle was greyed out."
                    AccessibilityStateMachine.PERMISSION_ERROR ->
                        lastPermError ?: "Unable to verify or open Accessibility Settings cleanly."
                    AccessibilityStateMachine.ACCESSIBILITY_DISABLED,
                    AccessibilityStateMachine.ACCESSIBILITY_ENABLED ->
                        "Allows Oxam to detect when a selected application is opened and display its protection screen."
                },
                whyNeeded = "Oxam monitors foreground app switches strictly on-device during focus timers so it can shield selected apps immediately. It never reads passwords or private messages.",
                remediationHint = when (accessibilityState) {
                    AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED ->
                        "Protection engine is active and healthy."
                    AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED ->
                        "Permission is already enabled. Verify connection or toggle Oxam OFF/ON in Accessibility Settings to rebind."
                    AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED ->
                        "Open App Info -> 3-dot menu (⋮) -> Allow restricted settings, then enable Accessibility."
                    AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED ->
                        "Verify you turned Oxam ON under Downloaded apps. If Android blocked the switch, tap 'Toggle Blocked / Greyed Out?'."
                    AccessibilityStateMachine.PERMISSION_ERROR ->
                        "Retry opening Accessibility Settings or open Android Settings -> Accessibility manually."
                    AccessibilityStateMachine.ACCESSIBILITY_DISABLED,
                    AccessibilityStateMachine.ACCESSIBILITY_ENABLED ->
                        if (accStatus == PermissionStatus.REVOKED) {
                            "Accessibility was turned off outside Oxam. Re-enable Oxam in Accessibility Settings."
                        } else {
                            "Open Accessibility Settings and turn on Oxam."
                        }
                },
                failureReason = when (accessibilityState) {
                    AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED -> null
                    AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED ->
                        "Accessibility enabled in Settings, waiting for OS service binding."
                    AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED ->
                        "User confirmed Restricted Settings blocked Accessibility toggle."
                    AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED ->
                        "Returned from Accessibility Settings with service still disabled."
                    AccessibilityStateMachine.PERMISSION_ERROR -> lastPermError
                    AccessibilityStateMachine.ACCESSIBILITY_DISABLED,
                    AccessibilityStateMachine.ACCESSIBILITY_ENABLED ->
                        if (accStatus == PermissionStatus.REVOKED) {
                            "Accessibility Protection was turned off outside Oxam."
                        } else {
                            "Accessibility Protection is not enabled yet."
                        }
                },
                stepInstructions = accSteps,
                troubleshootingSteps = accTroubleshooting,
                isApplicableOnDevice = true,
                intentAvailability = OxamPermissionChecker.accessibilityIntentAvailability(context)
            ),
            PermissionDiagnostic(
                id = PermissionId.USAGE_ACCESS,
                status = usageStatus,
                isRequired = true,
                firstGrantedAt = resolveFirstGranted(usageStatus, previousRecords[PermissionId.USAGE_ACCESS], now),
                lastVerifiedAt = now,
                detail = "Allows Oxam to identify which application is currently in use, where required by the protection engine.",
                whyNeeded = "Usage Access gives Oxam accurate foreground app telemetry and backup verification on OEM ROMs where Accessibility events alone can lag.",
                remediationHint = when (usageStatus) {
                    PermissionStatus.GRANTED -> "Usage Access verified."
                    PermissionStatus.REVOKED -> "Usage Access was revoked. Re-enable Oxam under Usage Access settings."
                    else -> "Open Usage Access settings and allow Oxam."
                },
                failureReason = if (!usageGranted) {
                    if (usageStatus == PermissionStatus.REVOKED) "Usage Access was revoked in Settings."
                    else "Usage Access not granted."
                } else {
                    null
                },
                stepInstructions = usageSteps,
                troubleshootingSteps = usageTroubleshooting,
                isApplicableOnDevice = true,
                intentAvailability = OxamPermissionChecker.usageAccessIntentAvailability(context)
            ),
            PermissionDiagnostic(
                id = PermissionId.NOTIFICATIONS,
                status = notifStatus,
                isRequired = false,
                firstGrantedAt = resolveFirstGranted(notifStatus, previousRecords[PermissionId.NOTIFICATIONS], now),
                lastVerifiedAt = now,
                detail = if (notificationsSupported) {
                    "Allows Oxam to display your ongoing protection session and relevant timer notifications."
                } else {
                    "Notifications are enabled automatically on Android ${Build.VERSION.RELEASE}; no runtime grant is needed."
                },
                whyNeeded = "Lets Oxam keep your active countdown visible in the notification shade and warn you immediately if protection is interrupted.",
                remediationHint = if (!notificationsSupported) {
                    "No action required on Android ${Build.VERSION.RELEASE}."
                } else {
                    "Optional: allow notifications for live timer status and alerts."
                },
                failureReason = if (notificationsSupported && !notificationsGranted) "Notifications disabled." else null,
                stepInstructions = notifSteps,
                troubleshootingSteps = listOf(
                    "If the Android prompt no longer appears, tap Open Notification Settings to turn on alerts manually."
                ),
                isApplicableOnDevice = notificationsSupported
            ),
            PermissionDiagnostic(
                id = PermissionId.BATTERY_OPTIMIZATION,
                status = batteryStatus,
                isRequired = false,
                firstGrantedAt = resolveFirstGranted(batteryStatus, previousRecords[PermissionId.BATTERY_OPTIMIZATION], now),
                lastVerifiedAt = now,
                detail = if (batteryIgnored) {
                    "Oxam is excluded from background battery throttling."
                } else {
                    "Recommended on ${oemGuidance.family.displayName} so long focus timers are never paused in the background."
                },
                whyNeeded = "Manufacturer battery savers can suspend background timers or unbind Accessibility during multi-hour sessions.",
                remediationHint = oemGuidance.securityAppRestrictionNote,
                failureReason = if (!batteryIgnored) "Battery optimization active (optional)." else null,
                stepInstructions = batterySteps,
                troubleshootingSteps = oemGuidance.manualSteps,
                isApplicableOnDevice = true
            ),
            PermissionDiagnostic(
                id = PermissionId.DEVICE_ADMIN,
                status = adminStatus,
                isRequired = false,
                firstGrantedAt = resolveFirstGranted(adminStatus, previousRecords[PermissionId.DEVICE_ADMIN], now),
                lastVerifiedAt = now,
                detail = if (deviceAdminActive) {
                    "Optional Strict Mode tamper protection is armed."
                } else {
                    "Optional hardening: warns before removing Oxam while Strict Mode is active."
                },
                whyNeeded = "Adds a deliberate friction step if someone tries to disable Oxam during a Strict Mode commitment.",
                remediationHint = "Optional: enable from Settings -> Security only if you want Strict Mode tamper resistance.",
                failureReason = null,
                stepInstructions = adminSteps,
                troubleshootingSteps = listOf("You can disable Device Admin anytime from Oxam Settings when no Strict Mode session is active."),
                isApplicableOnDevice = true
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

        val recommendedStep = computeRecommendedStep(
            accGranted = accessibilityEnabled,
            restrictedConfirmed = restrictedConfirmed,
            usageGranted = usageGranted,
            serviceConnected = serviceConnected,
            notificationsGranted = notificationsGranted,
            batteryIgnored = batteryIgnored,
            storedStep = store.readOnboardingStep()
        )

        return PermissionSnapshot(
            diagnostics = diagnostics,
            records = newRecords,
            installOrigin = installOrigin,
            oemGuidance = oemGuidance,
            accessibilityHealth = accessibilityHealth,
            accessibilityState = accessibilityState,
            restrictedSettingsLikely = restrictedConfirmed,
            lastVerifiedAt = now,
            recommendedNextStep = recommendedStep
        )
    }

    fun computeRecommendedStep(
        accGranted: Boolean,
        restrictedConfirmed: Boolean,
        usageGranted: Boolean,
        serviceConnected: Boolean,
        notificationsGranted: Boolean,
        batteryIgnored: Boolean,
        storedStep: OnboardingStep
    ): OnboardingStep {
        if (!accGranted) {
            return if (restrictedConfirmed) {
                OnboardingStep.ACCESSIBILITY_RESTRICTED
            } else {
                OnboardingStep.ACCESSIBILITY
            }
        }
        if (!usageGranted) {
            return OnboardingStep.USAGE_ACCESS
        }
        if (!serviceConnected) {
            return OnboardingStep.VERIFY_ENGINE
        }
        if (storedStep == OnboardingStep.OPTIONAL_SETUP && (!notificationsGranted || !batteryIgnored)) {
            return OnboardingStep.OPTIONAL_SETUP
        }
        return if (storedStep == OnboardingStep.COMPLETE) {
            OnboardingStep.COMPLETE
        } else {
            OnboardingStep.VERIFY_ENGINE
        }
    }

    private fun resolvePermissionStatus(
        isGranted: Boolean,
        isRestricted: Boolean,
        isSupported: Boolean,
        previous: PermissionStateRecord?
    ): PermissionStatus {
        if (!isSupported) return if (isGranted) PermissionStatus.GRANTED else PermissionStatus.UNSUPPORTED
        if (isGranted) return PermissionStatus.GRANTED
        val wasPreviouslyGranted = previous?.permissionStatus == PermissionStatus.GRANTED ||
            previous?.firstGrantedAt != null
        if (wasPreviouslyGranted) {
            return PermissionStatus.REVOKED
        }
        if (isRestricted) return PermissionStatus.RESTRICTED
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
