package com.example.session

import android.content.Context
import com.example.model.ProtectedApp
import com.example.model.ProtectionServiceState
import com.example.model.ServiceStatus
import com.example.permission.PermissionId
import com.example.permission.PermissionSnapshot
import com.example.permission.PermissionStatus

enum class ReadinessTargetAction {
    OPEN_ACCESSIBILITY,
    OPEN_RESTRICTED_SETTINGS,
    OPEN_USAGE_ACCESS,
    OPEN_MY_APPS,
    OPEN_NOTIFICATIONS,
    OPEN_PERMISSIONS_SETUP
}

data class ReadinessCheckItem(
    val id: String,
    val title: String,
    val passed: Boolean,
    val isBlocking: Boolean,
    val detail: String,
    val recoveryLabel: String? = null,
    val targetAction: ReadinessTargetAction? = null
)

data class ProtectionReadinessReport(
    val checks: List<ReadinessCheckItem> = emptyList(),
    val isReadyToActivate: Boolean = false,
    val hasWarnings: Boolean = false,
    val primaryBlocker: ReadinessCheckItem? = null,
    val summaryMessage: String = "Checking protection readiness..."
)

object ProtectionReadinessChecker {

    fun evaluate(
        context: Context,
        permissionSnapshot: PermissionSnapshot,
        serviceState: ProtectionServiceState,
        protectedApps: List<ProtectedApp>
    ): ProtectionReadinessReport {
        val accDiag = permissionSnapshot.diagnostics.firstOrNull { it.id == PermissionId.ACCESSIBILITY }
        val usageDiag = permissionSnapshot.diagnostics.firstOrNull { it.id == PermissionId.USAGE_ACCESS }
        val notifDiag = permissionSnapshot.diagnostics.firstOrNull { it.id == PermissionId.NOTIFICATIONS }

        val accGranted = accDiag?.status == PermissionStatus.GRANTED
        val serviceConnected = accGranted && serviceState.serviceStatus == ServiceStatus.CONNECTED
        val selectedInstalledApps = protectedApps.filter { it.selectedStatus && it.isInstalledOnDevice }
        val usageGranted = usageDiag?.status == PermissionStatus.GRANTED
        val notifGranted = notifDiag?.status == PermissionStatus.GRANTED

        val restrictedConfirmed = permissionSnapshot.isRestrictedConfirmed

        val checks = listOf(
            ReadinessCheckItem(
                id = "accessibility_permission",
                title = "Accessibility Protection",
                passed = accGranted,
                isBlocking = true,
                detail = when {
                    accGranted -> "Authorized in Android Settings."
                    restrictedConfirmed -> "Restricted Settings authorization is needed in App Info first."
                    accDiag?.status == PermissionStatus.REVOKED -> "Revoked outside Oxam. Re-enable Accessibility to block apps."
                    else -> "Required so Oxam can detect and block selected apps."
                },
                recoveryLabel = if (restrictedConfirmed) "Open App Info" else "Enable Accessibility",
                targetAction = if (restrictedConfirmed) {
                    ReadinessTargetAction.OPEN_RESTRICTED_SETTINGS
                } else {
                    ReadinessTargetAction.OPEN_ACCESSIBILITY
                }
            ),
            ReadinessCheckItem(
                id = "accessibility_engine",
                title = "Protection Engine Bound",
                passed = serviceConnected,
                isBlocking = true,
                detail = when {
                    serviceConnected -> "Accessibility service active and connected."
                    accGranted -> serviceState.lastFailureReason
                        ?: "Accessibility is enabled, waiting for Android to finish binding Oxam. Tap Verify or toggle OFF/ON in Settings."
                    else -> "Engine stays inactive until Accessibility Protection is enabled."
                },
                recoveryLabel = if (accGranted) "Verify Service" else "Enable Accessibility",
                targetAction = ReadinessTargetAction.OPEN_ACCESSIBILITY
            ),
            ReadinessCheckItem(
                id = "selected_apps",
                title = "Protected Apps Selected",
                passed = selectedInstalledApps.isNotEmpty(),
                isBlocking = true,
                detail = if (selectedInstalledApps.isNotEmpty()) {
                    "${selectedInstalledApps.size} installed app${if (selectedInstalledApps.size == 1) "" else "s"} ready to guard."
                } else {
                    "Select at least one installed app in My Apps before activating."
                },
                recoveryLabel = "Choose Apps",
                targetAction = ReadinessTargetAction.OPEN_MY_APPS
            ),
            ReadinessCheckItem(
                id = "usage_access",
                title = "Usage Access Telemetry",
                passed = usageGranted,
                isBlocking = false,
                detail = if (usageGranted) {
                    "Usage stats verified for app telemetry."
                } else {
                    "Recommended for complete session telemetry and enforcement visibility."
                },
                recoveryLabel = "Grant Usage Access",
                targetAction = ReadinessTargetAction.OPEN_USAGE_ACCESS
            ),
            ReadinessCheckItem(
                id = "notifications",
                title = "Session Timer Notifications",
                passed = notifGranted,
                isBlocking = false,
                detail = if (notifGranted) {
                    "Foreground timer notifications enabled."
                } else {
                    "Recommended so you can see your countdown in the notification shade."
                },
                recoveryLabel = "Enable Alerts",
                targetAction = ReadinessTargetAction.OPEN_NOTIFICATIONS
            )
        )

        val blockers = checks.filter { it.isBlocking && !it.passed }
        val warnings = checks.filter { !it.isBlocking && !it.passed }
        val primaryBlocker = blockers.firstOrNull()
        val isReady = blockers.isEmpty()

        val summary = when {
            !isReady -> primaryBlocker?.detail ?: "Complete required setup before activating protection."
            warnings.isNotEmpty() -> "Ready to protect (${warnings.size} optional recommendation${if (warnings.size == 1) "" else "s"})."
            else -> "All protection checks passed. Engine ready."
        }

        return ProtectionReadinessReport(
            checks = checks,
            isReadyToActivate = isReady,
            hasWarnings = warnings.isNotEmpty(),
            primaryBlocker = primaryBlocker,
            summaryMessage = summary
        )
    }
}
