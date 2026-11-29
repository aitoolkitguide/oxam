package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.OxamUiState
import com.example.model.ServiceStatus
import com.example.permission.PermissionId
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamOfficialLogo
import com.example.ui.components.OxamPrimaryButton
import com.example.ui.components.OxamSecondaryButton
import com.example.ui.components.OxamStatusBadge
import com.example.ui.components.PermissionChecklistChip
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySoftBorder
import com.example.viewmodel.OxamViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SupportDialogKind(val title: String) {
    HELP("Help & Support"),
    PRIVACY("Privacy Policy"),
    TERMS("Terms of Service"),
    ABOUT("About Oxam")
}

@Composable
fun SettingsScreen(
    uiState: OxamUiState,
    viewModel: OxamViewModel,
    onOpenPermissions: () -> Unit,
    onLaunchDeviceAdmin: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    var supportDialog by remember { mutableStateOf<SupportDialogKind?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineLarge,
            color = MavlyDeepSlate
        )

        if (!uiState.statusMessage.isNullOrBlank()) {
            ClayCard(onClick = { viewModel.clearStatusMessage() }) {
                Text(
                    text = uiState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyDeepSlate
                )
            }
        }

        // 1. ACCOUNT
        ClayCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "ACCOUNT",
                style = MaterialTheme.typography.labelSmall,
                color = MavlyCoolGray
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = uiState.accountLabel,
                style = MaterialTheme.typography.titleMedium,
                color = MavlyDeepSlate
            )
            Text(
                text = "Authentication status: Local profile mode (Google Sign-In placeholder not connected).",
                style = MaterialTheme.typography.bodySmall,
                color = MavlyCoolGray
            )
            Spacer(modifier = Modifier.height(12.dp))
            OxamSecondaryButton(
                text = "Return to Welcome Screen",
                onClick = { viewModel.signOut() }
            )
        }

        // 2. PROTECTION
        ClayCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PROTECTION",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )
                OxamStatusBadge(
                    text = uiState.serviceState.serviceStatus.label,
                    isAccent = uiState.serviceState.serviceStatus != ServiceStatus.CONNECTED
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            SettingsSwitchRow(
                title = "Block Full Selected Apps",
                subtitle = if (uiState.defaultFullBlockPreferred) {
                    "Opening a guarded app redirects to Oxam block screen."
                } else {
                    "Short-form feeds only for supported social apps."
                },
                checked = uiState.defaultFullBlockPreferred,
                enabled = !uiState.activeSession.isActiveOrOngoing,
                onCheckedChange = { viewModel.updateDefaultFullBlockPreferred(it) }
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PermissionChecklistChip(
                    label = "Accessibility: ${uiState.permissionSnapshot.statusOf(PermissionId.ACCESSIBILITY).label}",
                    granted = uiState.isAccessibilityGranted
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PermissionChecklistChip(
                    label = "Usage Access: ${uiState.permissionSnapshot.statusOf(PermissionId.USAGE_ACCESS).label}",
                    granted = uiState.isUsageAccessGranted
                )
            }

            if (uiState.serviceState.lastVerifiedAt > 0L) {
                Spacer(modifier = Modifier.height(8.dp))
                val verifiedTime = SimpleDateFormat("h:mm:ss a", Locale.US)
                    .format(Date(uiState.serviceState.lastVerifiedAt))
                Text(
                    text = "Service health verified at $verifiedTime",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OxamSecondaryButton(
                    text = "Permissions",
                    onClick = onOpenPermissions,
                    modifier = Modifier.weight(1f)
                )
                OxamPrimaryButton(
                    text = "Run Diagnostics",
                    onClick = { viewModel.runDiagnostics() },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. SECURITY
        ClayCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "SECURITY",
                style = MaterialTheme.typography.labelSmall,
                color = MavlyCoolGray
            )
            Spacer(modifier = Modifier.height(10.dp))
            SettingsSwitchRow(
                title = "Strict Mode Default",
                subtitle = "Require cooldown or typed commitment to end sessions early.",
                checked = uiState.strictModePreferred,
                enabled = !uiState.activeSession.isActiveOrOngoing,
                onCheckedChange = { viewModel.toggleStrictModePreferred(it) }
            )

            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MavlyGhostWhite,
                border = BorderStroke(1.dp, MavlySoftBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Active Session: ${uiState.activeSession.sessionStatus.label}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MavlyDeepSlate
                    )
                    Text(
                        text = if (uiState.activeSession.isActiveOrOngoing) {
                            "${uiState.activeSession.selectedPackages.size} apps guarded • Strict Mode ${if (uiState.activeSession.strictModeEnabled) "ON" else "OFF"}"
                        } else {
                            "No active protection session running."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = viewModel.getUninstallProtectionNotice(),
                style = MaterialTheme.typography.bodySmall,
                color = MavlyCoolGray
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OxamSecondaryButton(
                    text = "Recovery",
                    onClick = { viewModel.openRecoveryFromSettings() },
                    enabled = uiState.activeSession.isActiveOrOngoing,
                    modifier = Modifier.weight(1f)
                )
                if (!uiState.isDeviceAdminGranted) {
                    OxamSecondaryButton(
                        text = "Device Admin",
                        onClick = onLaunchDeviceAdmin,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 4. NOTIFICATIONS
        ClayCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "NOTIFICATIONS",
                style = MaterialTheme.typography.labelSmall,
                color = MavlyCoolGray
            )
            Spacer(modifier = Modifier.height(10.dp))
            SettingsSwitchRow(
                title = "Session Notifications",
                subtitle = "Notify when a timed protection session completes.",
                checked = uiState.sessionNotificationsEnabled,
                enabled = true,
                onCheckedChange = {
                    viewModel.updateNotificationPreferences(it, uiState.statusNotificationsEnabled)
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
            SettingsSwitchRow(
                title = "Protection Status Alerts",
                subtitle = "Alert immediately if Accessibility disconnects mid-session.",
                checked = uiState.statusNotificationsEnabled,
                enabled = true,
                onCheckedChange = {
                    viewModel.updateNotificationPreferences(uiState.sessionNotificationsEnabled, it)
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
            SettingsSwitchRow(
                title = "Haptic Feedback",
                subtitle = "Subtle tactile responses on buttons, timer controls, and apps.",
                checked = uiState.hapticsEnabled,
                enabled = true,
                onCheckedChange = {
                    haptics?.triggerToggle(it)
                    viewModel.updateHapticFeedbackEnabled(it)
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            OxamSecondaryButton(
                text = "Android Notification Preferences",
                onClick = { viewModel.openNotificationSettings() }
            )
        }

        // 5. DIAGNOSTICS & COMPATIBILITY
        val compat = uiState.compatibilitySummary
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        ClayCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_diagnostics_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LOCAL DIAGNOSTICS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )
                OxamStatusBadge(
                    text = if (uiState.diagnosticEvents.isEmpty()) "0 ERRORS" else "${uiState.diagnosticEvents.size} EVENTS",
                    isAccent = uiState.diagnosticEvents.isNotEmpty()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (compat != null) {
                Text(
                    text = "Android ${compat.androidRelease} (SDK ${compat.sdkInt}) • ${compat.manufacturer} ${compat.model}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyDeepSlate
                )
                Text(
                    text = "Build ${compat.versionName} (${compat.versionCode}) • minSDK ${compat.minSdk} / targetSDK ${compat.targetSdk} • ${compat.installOrigin}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
            if (uiState.diagnosticEvents.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }
                uiState.diagnosticEvents.take(5).forEach { ev ->
                    Text(
                        text = "[${dateFmt.format(Date(ev.timestampMillis))}] ${ev.category.label}: ${ev.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyDeepSlate,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OxamSecondaryButton(
                    text = "Copy Report",
                    onClick = {
                        clipboard.setText(
                            androidx.compose.ui.text.AnnotatedString(viewModel.exportDiagnosticReportText())
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                OxamSecondaryButton(
                    text = "Clear Logs",
                    onClick = { viewModel.clearDiagnostics() },
                    enabled = uiState.diagnosticEvents.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 6. SUPPORT
        ClayCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "SUPPORT",
                style = MaterialTheme.typography.labelSmall,
                color = MavlyCoolGray
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OxamSecondaryButton(
                    text = "Help & Support",
                    onClick = { supportDialog = SupportDialogKind.HELP }
                )
                OxamSecondaryButton(
                    text = "Privacy Policy",
                    onClick = { supportDialog = SupportDialogKind.PRIVACY }
                )
                OxamSecondaryButton(
                    text = "Terms of Service",
                    onClick = { supportDialog = SupportDialogKind.TERMS }
                )
                OxamSecondaryButton(
                    text = "About Oxam",
                    onClick = { supportDialog = SupportDialogKind.ABOUT }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = MavlyCoolGray
            )
        }
    }

    val activeSupport = supportDialog
    if (activeSupport != null) {
        AlertDialog(
            onDismissRequest = { supportDialog = null },
            containerColor = MavlyPureWhite,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (activeSupport == SupportDialogKind.ABOUT) {
                        OxamOfficialLogo(size = 28.dp)
                    }
                    Text(
                        text = activeSupport.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MavlyDeepSlate
                    )
                }
            },
            text = {
                val body = when (activeSupport) {
                    SupportDialogKind.HELP ->
                        "To ensure reliable app blocking:\n• Keep Oxam Accessibility Protection enabled.\n• Set battery optimization to Unrestricted.\n• On Android 13+, if Android greys out the Accessibility switch with a Restricted Settings notice, authorize it once in App Info (⋮ -> Allow restricted settings)."
                    SupportDialogKind.PRIVACY ->
                        "Oxam stores your selected app list, timer state, and session history strictly on your device using Android EncryptedSharedPreferences. No cloud telemetry or third-party tracking is collected."
                    SupportDialogKind.TERMS ->
                        "Oxam acts as a voluntary digital focus tool using official Android Accessibility and Usage Stats APIs. You remain in control of your installed apps and permissions."
                    SupportDialogKind.ABOUT ->
                        "Oxam — Your Digital Bodyguard.\nVersion ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})."
                }
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = MavlyCoolGray)
            },
            confirmButton = {
                OxamPrimaryButton(text = "Close", onClick = { supportDialog = null })
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MavlyDeepSlate
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MavlyCoolGray
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MavlyPureWhite,
                checkedTrackColor = MavlySignatureRed
            )
        )
    }
}
