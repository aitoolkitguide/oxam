package com.example.permission

enum class PermissionId(val title: String) {
    ACCESSIBILITY("Accessibility Service"),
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
    SIDELOAD_OR_ADB("Sideload / Direct APK"),
    UNKNOWN("Unknown Source")
}

enum class OemFamily(val displayName: String) {
    STOCK_GOOGLE("Pixel / Stock Android"),
    SAMSUNG("Samsung One UI"),
    XIAOMI("Xiaomi / HyperOS / MIUI"),
    OPPO_REALME("OPPO / Realme / ColorOS"),
    ONEPLUS("OnePlus / OxygenOS"),
    VIVO("vivo / FuntouchOS"),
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
    val failureReason: String? = null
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
    val restrictedSettingsLikely: Boolean = false,
    val lastVerifiedAt: Long = 0L
) {
    val allRequiredGranted: Boolean
        get() = diagnostics.filter { it.isRequired }.all { it.status == PermissionStatus.GRANTED }

    val hasRevokedPermissions: Boolean
        get() = diagnostics.any { it.status == PermissionStatus.REVOKED || it.status == PermissionStatus.NEEDS_ATTENTION }

    val revokedRequiredPermissions: List<PermissionDiagnostic>
        get() = diagnostics.filter { it.isRequired && (it.status == PermissionStatus.REVOKED || it.status == PermissionStatus.NEEDS_ATTENTION || it.status == PermissionStatus.DENIED) }

    fun statusOf(id: PermissionId): PermissionStatus {
        return records[id]?.permissionStatus ?: PermissionStatus.NOT_REQUESTED
    }
}
