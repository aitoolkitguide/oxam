package com.example.permission

enum class PermissionId {
    ACCESSIBILITY_SERVICE,
    USAGE_ACCESS,
    DISPLAY_OVER_OTHER_APPS,
    FOREGROUND_SERVICE,
    POST_NOTIFICATIONS,
    BATTERY_OPTIMIZATION
}

enum class PermissionState {
    NOT_REQUESTED,
    REQUESTED,
    DENIED,
    RESTRICTED,
    GRANTED,
    UNSUPPORTED,
    ERROR
}

enum class InstallOrigin(val displayLabel: String) {
    PLAY_STORE("Google Play Store"),
    SESSION_INSTALLER("Verified App Store"),
    SIDELOADED_OR_UNKNOWN("Sideloaded / Direct APK"),
    SYSTEM_OR_ADB("System / ADB Installer")
}

enum class OemFamily(val displayName: String) {
    GOOGLE_PIXEL("Google Pixel"),
    SAMSUNG("Samsung One UI"),
    XIAOMI_HYPEROS("Xiaomi HyperOS / MIUI"),
    ONEPLUS_OXYGENOS("OnePlus OxygenOS"),
    OPPO_COLOROS("OPPO ColorOS"),
    VIVO_FUNTOUCH("Vivo Funtouch OS"),
    REALME_UI("Realme UI"),
    MOTOROLA("Motorola"),
    GENERIC_AOSP("Standard Android")
}

data class OemGuidance(
    val oemFamily: OemFamily,
    val backgroundKillRisk: String,
    val autostartSupported: Boolean,
    val securityAppRestrictionNote: String?,
    val manualSteps: List<String>
)

data class AccessibilityHealthState(
    val permissionEnabledInSettings: Boolean = false,
    val serviceBoundAndConnected: Boolean = false,
    val serviceOperational: Boolean = false,
    val disconnectedUnexpectedly: Boolean = false,
    val lastDisconnectReason: String? = null,
    val unexpectedDisconnectCount: Int = 0
)

data class PermissionDiagnostic(
    val id: PermissionId,
    val title: String,
    val isRequired: Boolean,
    val state: PermissionState,
    val supportedApiRange: IntRange,
    val settingsActionDescription: String,
    val verificationMethod: String,
    val failureReason: String? = null,
    val recoverySteps: List<String> = emptyList(),
    val restrictedSettingsLikely: Boolean = false,
    val advancedProtectionBlocked: Boolean = false
) {
    val isGranted: Boolean
        get() = state == PermissionState.GRANTED
}

data class PermissionSnapshot(
    val androidApiLevel: Int,
    val androidVersionLabel: String,
    val oemFamily: OemFamily,
    val oemGuidance: OemGuidance,
    val installOrigin: InstallOrigin,
    val isAdvancedProtectionEnabled: Boolean,
    val isBackgroundRestricted: Boolean,
    val devicePolicyBlocksAccessibility: Boolean,
    val accessibilityHealth: AccessibilityHealthState,
    val deviceAdminActive: Boolean,
    val isDeviceOwner: Boolean,
    val isProfileOwner: Boolean,
    val diagnostics: Map<PermissionId, PermissionDiagnostic>
) {
    fun diagnostic(id: PermissionId): PermissionDiagnostic? = diagnostics[id]

    val accessibilityState: PermissionState
        get() = diagnostics[PermissionId.ACCESSIBILITY_SERVICE]?.state ?: PermissionState.NOT_REQUESTED

    val usageAccessState: PermissionState
        get() = diagnostics[PermissionId.USAGE_ACCESS]?.state ?: PermissionState.NOT_REQUESTED

    val batteryOptimizationState: PermissionState
        get() = diagnostics[PermissionId.BATTERY_OPTIMIZATION]?.state ?: PermissionState.NOT_REQUESTED

    val notificationState: PermissionState
        get() = diagnostics[PermissionId.POST_NOTIFICATIONS]?.state ?: PermissionState.NOT_REQUESTED

    val foregroundServiceState: PermissionState
        get() = diagnostics[PermissionId.FOREGROUND_SERVICE]?.state ?: PermissionState.GRANTED

    val displayOverOtherAppsState: PermissionState
        get() = diagnostics[PermissionId.DISPLAY_OVER_OTHER_APPS]?.state ?: PermissionState.UNSUPPORTED

    val accessibilityGranted: Boolean
        get() = accessibilityState == PermissionState.GRANTED

    val usageAccessGranted: Boolean
        get() = usageAccessState == PermissionState.GRANTED

    val batteryOptimizationIgnored: Boolean
        get() = batteryOptimizationState == PermissionState.GRANTED

    val notificationPermissionGranted: Boolean
        get() = notificationState == PermissionState.GRANTED

    val restrictedSettingsSuspected: Boolean
        get() = diagnostics[PermissionId.ACCESSIBILITY_SERVICE]?.restrictedSettingsLikely == true

    val requiredPermissionsGranted: Boolean
        get() = accessibilityGranted && usageAccessGranted

    val failingDiagnostics: List<PermissionDiagnostic>
        get() = diagnostics.values.filter {
            it.state == PermissionState.RESTRICTED ||
                it.state == PermissionState.DENIED ||
                it.state == PermissionState.ERROR
        }
}
