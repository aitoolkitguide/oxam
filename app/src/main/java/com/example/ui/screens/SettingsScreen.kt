package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.OxamUiState
import com.example.model.ProtectionDurationConfig
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder

private data class SettingsInfoModalContent(
    val title: String,
    val body: String
)

@Composable
fun SettingsScreen(
    uiState: OxamUiState,
    onRefreshPermissions: () -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit,
    onOpenOemBackgroundSettings: () -> Unit,
    buildDeviceAdminIntent: () -> Intent,
    onSetLimitAlertsEnabled: (Boolean) -> Unit,
    onSetStrictLockActive: (Boolean) -> Unit,
    onRequestEmergencyUnlock: () -> Unit,
    onRunRecoveryCheck: () -> Unit,
    onSignOut: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    val snapshot = uiState.permissionSnapshot
    var infoModal by remember { mutableStateOf<SettingsInfoModalContent?>(null) }

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPermissions()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.displayMedium,
                    color = MavlyDeepSlate
                )
                Text(
                    text = "Protection configuration, diagnostics & preferences.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MavlyCoolGray
                )
            }
        }

        // 1. Account
        item {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_account_card"),
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "ACCOUNT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlyCoolGray
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(MavlySignatureRedTint)
                                .border(1.dp, MavlySignatureRedBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MavlySignatureRed,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Account & Authentication",
                                style = MaterialTheme.typography.titleMedium,
                                color = MavlyDeepSlate
                            )
                            Text(
                                text = "Google Sign-In integration will be available soon.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyCoolGray
                            )
                        }
                    }
                    ClayButton(
                        onClick = {
                            haptics.triggerClick()
                            onSignOut()
                        },
                        enabled = !uiState.isOverrideLocked,
                        isPrimary = true,
                        containerColor = MavlyPianoBlack,
                        contentColor = MavlyPureWhite,
                        cornerRadius = 20.dp,
                        minHeight = 48.dp,
                        modifier = Modifier.testTag("logout_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = MavlyPureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(id = R.string.btn_logout),
                            style = MaterialTheme.typography.labelLarge,
                            color = MavlyPureWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 2. Protection
        item {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_protection_card"),
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "PROTECTION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlyCoolGray
                    )
                    SettingsKeyValueRow(
                        label = "Session Duration",
                        value = ProtectionDurationConfig.formatDurationLabel(uiState.selectedDurationMinutes)
                    )
                    SettingsKeyValueRow(
                        label = "Protected Apps",
                        value = "${uiState.activeShieldCount} enabled"
                    )
                    HorizontalDivider(color = MavlySoftBorder)
                    SettingsPermStatusRow(
                        label = "Accessibility Service",
                        granted = uiState.accessibilityGranted,
                        onClick = onOpenAccessibilitySettings
                    )
                    SettingsPermStatusRow(
                        label = "Usage Access",
                        granted = uiState.usageAccessGranted,
                        onClick = onOpenUsageAccessSettings
                    )
                    SettingsPermStatusRow(
                        label = "Device Admin Guard",
                        granted = uiState.deviceAdminActive,
                        onClick = {
                            runCatching { deviceAdminLauncher.launch(buildDeviceAdminIntent()) }
                        }
                    )
                    SettingsPermStatusRow(
                        label = "Battery Optimization",
                        granted = uiState.batteryOptimizationIgnored,
                        onClick = onOpenBatteryOptimizationSettings
                    )
                    if (snapshot?.restrictedSettingsSuspected == true) {
                        SettingsPermStatusRow(
                            label = "Restricted Settings (App Info)",
                            granted = false,
                            onClick = onOpenAppInfoForRestrictedSettings
                        )
                    }
                    if (snapshot?.oemGuidance?.autostartSupported == true) {
                        SettingsPermStatusRow(
                            label = "${snapshot.oemFamily.displayName} Background",
                            granted = false,
                            onClick = onOpenOemBackgroundSettings
                        )
                    }
                    TextButton(
                        onClick = {
                            haptics.triggerClick()
                            onOpenPermissionsSetup()
                        },
                        modifier = Modifier.testTag("open_permissions_setup_button")
                    ) {
                        Text(
                            text = "Open Guided Permissions Setup",
                            style = MaterialTheme.typography.labelMedium,
                            color = MavlySignatureRed
                        )
                    }
                }
            }
        }

        // Protection Diagnostics
        item {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_diagnostics_card"),
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "PROTECTION DIAGNOSTICS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlyCoolGray
                    )
                    SettingsKeyValueRow("Android Version", snapshot?.androidVersionLabel ?: "Android")
                    SettingsKeyValueRow("Device OEM", snapshot?.oemFamily?.displayName ?: "Standard Android")
                    SettingsKeyValueRow("Install Origin", snapshot?.installOrigin?.displayLabel ?: "Verified")
                    SettingsKeyValueRow(
                        "Service Health",
                        when {
                            uiState.isServiceOperational -> "Bound & Operational"
                            uiState.isServiceConnected -> "Connected (Idle)"
                            uiState.accessibilityGranted -> "Enabled (Not Bound)"
                            else -> "Disabled"
                        }
                    )
                    SettingsKeyValueRow("Management Mode", uiState.deviceManagementMode.label)
                }
            }
        }

        // 3. Preferences
        item {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_preferences_card"),
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "PREFERENCES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlyCoolGray
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = null,
                                tint = MavlyDeepSlate,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Protection & Mindful Alerts",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MavlyDeepSlate
                                )
                                Text(
                                    text = if (uiState.notificationPermissionGranted) {
                                        "System notifications permitted"
                                    } else {
                                        "Grant notification permission for status alerts"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MavlyCoolGray
                                )
                            }
                        }
                        Switch(
                            checked = uiState.limitAlertsEnabled,
                            onCheckedChange = {
                                haptics.triggerToggle()
                                onSetLimitAlertsEnabled(it)
                            },
                            modifier = Modifier.testTag("settings_alerts_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MavlyPureWhite,
                                checkedTrackColor = MavlySignatureRed,
                                uncheckedThumbColor = MavlyPureWhite,
                                uncheckedTrackColor = MavlySoftBorder
                            )
                        )
                    }
                    HorizontalDivider(color = MavlySoftBorder)
                    SettingsKeyValueRow("Appearance", "Mavly Claymorphism (Light)")
                }
            }
        }

        // 4. Security
        item {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_security_card"),
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "SECURITY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlyCoolGray
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MavlyDeepSlate,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Strict Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MavlyDeepSlate
                                )
                                Text(
                                    text = "Requires cooldown before stopping active protection",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MavlyCoolGray
                                )
                            }
                        }
                        Switch(
                            checked = uiState.isStrictLockActive,
                            enabled = !uiState.isOverrideLocked,
                            onCheckedChange = {
                                haptics.triggerToggle()
                                onSetStrictLockActive(it)
                            },
                            modifier = Modifier.testTag("settings_strict_mode_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MavlyPureWhite,
                                checkedTrackColor = MavlySignatureRed,
                                uncheckedThumbColor = MavlyPureWhite,
                                uncheckedTrackColor = MavlySoftBorder
                            )
                        )
                    }

                    HorizontalDivider(color = MavlySoftBorder)

                    SettingsKeyValueRow(
                        label = "Emergency Unlock Quota",
                        value = "${uiState.unlocksRemaining} of ${uiState.dailyUnlockQuota} left today"
                    )

                    if (uiState.isProtectionActive && !uiState.isOverrideLocked) {
                        ClayButton(
                            onClick = {
                                haptics.triggerAlert()
                                onRequestEmergencyUnlock()
                            },
                            isPrimary = false,
                            cornerRadius = 18.dp,
                            minHeight = 48.dp,
                            modifier = Modifier.testTag("settings_emergency_unlock_button")
                        ) {
                            Text(
                                text = "Request Emergency Unlock",
                                style = MaterialTheme.typography.labelLarge,
                                color = MavlySignatureRed
                            )
                        }
                    }

                    HorizontalDivider(color = MavlySoftBorder)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptics.triggerClick()
                                onRunRecoveryCheck()
                            }
                            .padding(vertical = 6.dp)
                            .testTag("settings_recovery_check_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = MavlyDeepSlate,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Verify Service & Session Recovery",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MavlyDeepSlate
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MavlyCoolGray
                        )
                    }

                    if (uiState.uninstallLimitationNotice.isNotBlank()) {
                        Text(
                            text = uiState.uninstallLimitationNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyCoolGray
                        )
                    }
                }
            }
        }

        // 5. Support
        item {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_support_card"),
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "SUPPORT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlyCoolGray
                    )
                    SettingsSupportRow(
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        label = "Help & Support",
                        onClick = {
                            infoModal = SettingsInfoModalContent(
                                title = "Help & Support",
                                body = "Oxam runs locally on your device using Android Accessibility and Usage Access. If protection pauses, open Settings → Protection Diagnostics to inspect Restricted Settings or OEM battery restrictions."
                            )
                        }
                    )
                    HorizontalDivider(color = MavlySoftBorder)
                    SettingsSupportRow(
                        icon = Icons.Rounded.PrivacyTip,
                        label = "Privacy Policy",
                        onClick = {
                            infoModal = SettingsInfoModalContent(
                                title = "Privacy Policy",
                                body = "Oxam inspects only active foreground app events needed to block selected apps and short-form video feeds. No screen contents, keystrokes, or personal messages are stored or transmitted off your device."
                            )
                        }
                    )
                    HorizontalDivider(color = MavlySoftBorder)
                    SettingsSupportRow(
                        icon = Icons.Rounded.Description,
                        label = "Terms of Service",
                        onClick = {
                            infoModal = SettingsInfoModalContent(
                                title = "Terms of Service",
                                body = "Oxam is a personal focus tool designed to help reduce digital distraction. Protection relies on user-granted Android Accessibility and Usage Access permissions."
                            )
                        }
                    )
                    HorizontalDivider(color = MavlySoftBorder)
                    SettingsSupportRow(
                        icon = Icons.Rounded.Info,
                        label = "About Oxam",
                        trailingText = "v1.0",
                        onClick = {
                            infoModal = SettingsInfoModalContent(
                                title = "About Oxam",
                                body = "Oxam — Your Digital Bodyguard.\nLocal protection engine with monotonic session timing, encrypted state persistence, and Android 9–17 compatibility."
                            )
                        }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    infoModal?.let { modal ->
        AlertDialog(
            onDismissRequest = { infoModal = null },
            containerColor = MavlyPureWhite,
            titleContentColor = MavlyDeepSlate,
            textContentColor = MavlyCoolGray,
            title = {
                Text(
                    text = modal.title,
                    style = MaterialTheme.typography.headlineMedium
                )
            },
            text = {
                Text(
                    text = modal.body,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { infoModal = null }) {
                    Text(
                        text = "Close",
                        style = MaterialTheme.typography.labelLarge,
                        color = MavlyPianoBlack
                    )
                }
            }
        )
    }
}

@Composable
private fun SettingsKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MavlyCoolGray
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MavlyDeepSlate,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SettingsPermStatusRow(
    label: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MavlyDeepSlate
        )
        Surface(
            shape = CircleShape,
            color = if (granted) MavlyGhostWhite else MavlySignatureRedTint,
            border = BorderStroke(
                1.dp,
                if (granted) MavlySoftBorder else MavlySignatureRedBorder
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (granted) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MavlyPianoBlack,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = if (granted) "Active" else "Manage",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (granted) MavlyPianoBlack else MavlySignatureRed
                )
            }
        }
    }
}

@Composable
private fun SettingsSupportRow(
    icon: ImageVector,
    label: String,
    trailingText: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MavlyDeepSlate,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MavlyDeepSlate
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!trailingText.isNullOrBlank()) {
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MavlyCoolGray
            )
        }
    }
}
