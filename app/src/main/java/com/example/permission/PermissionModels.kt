package com.example.permission

enum class PermissionId(val title: String) {
    ACCESSIBILITY("Accessibility Protection"),
    USAGE_ACCESS("Usage Access"),
    NOTIFICATIONS("Notifications"),
    BATTERY_OPTIMIZATION("Battery Optimization"),
    OVERLAY("Display Over Other Apps"),
    DEVICE_ADMIN("Device Admin Hardening")
}

enum class PermissionStatus(val label: String) {
    NOT_REQUESTED("Not Requested"),
    REQUESTED("Requested"),
    DENIED("Denied"),
    RESTRICTED("Restricted"),
    GRANTED("Granted"),
    REVOKED("Revoked"),
    NEEDS_ATTENTION("Needs Attention"),
    UNSUPPORTED("Unsupported"),
    ERROR("Error");

    val isGranted: Boolean
        get() = this == GRANTED
}

/**
 * Explicit Accessibility permission & service health state machine.
 * Never infers Restricted Settings solely from Android version or install origin.
 */
enum class AccessibilityStateMachine(val label: String) {
    ACCESSIBILITY_ENABLED("Accessibility Enabled"),
    ACCESSIBILITY_DISABLED("Accessibility Disabled"),
    ACCESSIBILITY_SERVICE_CONNECTED("Service Operational"),
    ACCESSIBILITY_SERVICE_DISCONNECTED("Service Disconnected"),
    RESTRICTED_SETTINGS_SUSPECTED("Restricted Settings Suspected"),
    RESTRICTED_SETTINGS_BLOCK_CONFIRMED("Restricted Settings Confirmed"),
    PERMISSION_ERROR("Permission Error")
}

/**
 * Guided interactive setup state for each permission step.
 */
enum class PermissionFlowState(val label: String) {
    NOT_STARTED("Not Requested"),
    REQUIRED("Required"),
    OPENING_SETTINGS("Opening Settings"),
    WAITING_FOR_USER("Waiting for User"),
    VERIFYING("Verifying"),
    GRANTED("Granted"),
    RESTRICTED("Restricted"),
    REVOKED("Revoked"),
    UNSUPPORTED("Not Needed"),
    ERROR("Error")
}

enum class IntentAvailabilityStatus {
    AVAILABLE,
    FALLBACK_AVAILABLE,
    UNAVAILABLE
}

/**
 * Persisted sequential onboarding step so interrupted setup resumes at the exact next missing requirement.
 */
enum class OnboardingStep(
    val stepIndex: Int,
    val title: String
) {
    WELCOME(0, "Welcome"),
    CHECK_PERMISSIONS(1, "Checking Setup"),
    ACCESSIBILITY(2, "Accessibility Protection"),
    ACCESSIBILITY_RESTRICTED(3, "Restricted Settings Recovery"),
    USAGE_ACCESS(4, "Usage Access"),
    OPTIONAL_SETUP(5, "Optional Reliability"),
    VERIFY_ENGINE(6, "Verify Engine"),
    COMPLETE(7, "Ready");

    companion object {
        fun fromName(raw: String?): OnboardingStep {
            if (raw.isNullOrBlank()) return WELCOME
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: WELCOME
        }
    }
}

data class PermissionStateRecord(
    val permissionId: PermissionId,
    val permissionStatus: PermissionStatus,
    val isRequired: Boolean = true,
    val firstGrantedAt: Long? = null,
    val lastVerifiedAt: Long = 0L,
    val failureReason: String? = null,
    val recoveryInstructions: String? = null
)

enum class InstallOrigin(val label: String) {
    PLAY_STORE("Google Play"),
    SIDELOAD_OR_ADB("Direct APK / ADB"),
    UNKNOWN("Other Installer")
}

enum class OemFamily(val displayName: String) {
    STOCK_GOOGLE("Pixel / Stock Android"),
    SAMSUNG("Samsung One UI"),
    XIAOMI("Xiaomi / HyperOS / MIUI"),
    OPPO_REALME("OPPO / Realme / ColorOS"),
    ONEPLUS("OnePlus / OxygenOS"),
    VIVO("vivo / FuntouchOS"),
    MOTOROLA("Motorola / MyUX"),
    OTHER("Android Device")
}

data class OemGuidance(
    val family: OemFamily,
    val autostartSupported: Boolean,
    val securityAppRestrictionNote: String,
    val manualSteps: List<String>
)

enum class AccessibilityHealthState(val label: String) {
    NOT_ENABLED("Not Enabled"),
    ENABLED_STOPPED("Enabled, Service Disconnected"),
    ACTIVE_HEALTHY("Connected & Operational")
}

data class PermissionDiagnostic(
    val id: PermissionId,
    val status: PermissionStatus,
    val isRequired: Boolean,
    val firstGrantedAt: Long? = null,
    val lastVerifiedAt: Long = 0L,
    val detail: String,
    val remediationHint: String,
    val failureReason: String? = null,
    val flowState: PermissionFlowState = when (status) {
        PermissionStatus.GRANTED -> PermissionFlowState.GRANTED
        PermissionStatus.RESTRICTED -> PermissionFlowState.RESTRICTED
        PermissionStatus.REVOKED -> PermissionFlowState.REVOKED
        PermissionStatus.UNSUPPORTED -> PermissionFlowState.UNSUPPORTED
        PermissionStatus.ERROR -> PermissionFlowState.ERROR
        PermissionStatus.REQUESTED -> PermissionFlowState.WAITING_FOR_USER
        PermissionStatus.NOT_REQUESTED -> if (isRequired) PermissionFlowState.REQUIRED else PermissionFlowState.NOT_STARTED
        PermissionStatus.DENIED,
        PermissionStatus.NEEDS_ATTENTION -> PermissionFlowState.REQUIRED
    },
    val whyNeeded: String = detail,
    val stepInstructions: List<String> = emptyList(),
    val troubleshootingSteps: List<String> = emptyList(),
    val isApplicableOnDevice: Boolean = true,
    val intentAvailability: IntentAvailabilityStatus = IntentAvailabilityStatus.AVAILABLE
)

data class PermissionSnapshot(
    val diagnostics: List<PermissionDiagnostic> = emptyList(),
    val records: Map<PermissionId, PermissionStateRecord> = emptyMap(),
    val installOrigin: InstallOrigin = InstallOrigin.UNKNOWN,
    val oemGuidance: OemGuidance = OemGuidance(
        family = OemFamily.OTHER,
        autostartSupported = false,
        securityAppRestrictionNote = "Keep Oxam unrestricted in battery settings.",
        manualSteps = emptyList()
    ),
    val accessibilityHealth: AccessibilityHealthState = AccessibilityHealthState.NOT_ENABLED,
    val accessibilityState: AccessibilityStateMachine = AccessibilityStateMachine.ACCESSIBILITY_DISABLED,
    val restrictedSettingsLikely: Boolean = false,
    val lastVerifiedAt: Long = 0L,
    val recommendedNextStep: OnboardingStep = OnboardingStep.ACCESSIBILITY
) {
    val isAccessibilityPermissionEnabled: Boolean
        get() = accessibilityState == AccessibilityStateMachine.ACCESSIBILITY_ENABLED ||
            accessibilityState == AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED ||
            accessibilityState == AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED

    val isRestrictedConfirmed: Boolean
        get() = accessibilityState == AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED

    val isRestrictedSuspected: Boolean
        get() = accessibilityState == AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED

    val isServiceDisconnectedRecoveryNeeded: Boolean
        get() = accessibilityState == AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED

    val allRequiredGranted: Boolean
        get() = diagnostics.filter { it.isRequired }.all { it.status == PermissionStatus.GRANTED }

    val hasRevokedPermissions: Boolean
        get() = diagnostics.any { it.status == PermissionStatus.REVOKED || it.status == PermissionStatus.NEEDS_ATTENTION }

    val revokedRequiredPermissions: List<PermissionDiagnostic>
        get() = diagnostics.filter {
            it.isRequired && (
                it.status == PermissionStatus.REVOKED ||
                    it.status == PermissionStatus.NEEDS_ATTENTION
                )
        }

    fun statusOf(id: PermissionId): PermissionStatus {
        return records[id]?.permissionStatus ?: PermissionStatus.NOT_REQUESTED
    }
}
