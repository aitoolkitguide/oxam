package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.BlockedApp
import com.example.model.OxamUiState
import com.example.session.ProtectionSessionState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayProtectionToggle
import com.example.ui.components.OxamScreenFrame
import com.example.ui.components.OxamStatusPill
import com.example.ui.components.formatSecondsToHhMmSs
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
import com.example.ui.theme.QuicksandFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDashboardScreen(
    uiState: OxamUiState,
    onRefreshPermissions: () -> Unit,
    onToggleProtection: () -> Unit,
    onResetTimer: () -> Unit,
    onToggleAppBlock: (String) -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    buildDeviceAdminIntent: () -> Intent,
    onSignOut: () -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit = {},
    onOpenOemBackgroundSettings: () -> Unit = {},
    onRunRecoveryCheck: () -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedbackManager.current
    var showSettingsSheet by remember { mutableStateOf(false) }

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        onRefreshPermissions()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val isPreparing = uiState.sessionState == ProtectionSessionState.PREPARING
    val isDegraded = uiState.sessionState == ProtectionSessionState.DEGRADED
    val isRecovering = uiState.sessionState == ProtectionSessionState.RECOVERING

    OxamScreenFrame {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Clean Header: Oxam Logo on Left, Minimal Settings Icon on Right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ClayCard(
                        modifier = Modifier.size(44.dp),
                        cornerRadius = 15.dp
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.oxam_logo_mark),
                                contentDescription = stringResource(id = R.string.cd_oxam_logo),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = stringResource(id = R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MavlyDeepSlate
                    )
                }

                ClayCard(
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("settings_nav_button"),
                    cornerRadius = 16.dp,
                    onClick = {
                        haptics.triggerClick()
                        showSettingsSheet = true
                    }
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(id = R.string.cd_settings),
                            tint = MavlyDeepSlate,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Hero Headline & Dynamic Bodyguard State Subtitle
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.focus_headline),
                        style = MaterialTheme.typography.displayMedium,
                        color = MavlyDeepSlate
                    )
                    Text(
                        text = when {
                            uiState.isProtectionActive -> stringResource(id = R.string.focus_subtitle_on)
                            isPreparing -> "Connecting protection service..."
                            isDegraded || isRecovering -> "Protection interrupted — action required."
                            else -> stringResource(id = R.string.focus_subtitle_off)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (uiState.isProtectionActive || isDegraded || isRecovering) {
                            MavlySignatureRed
                        } else {
                            MavlyCoolGray
                        },
                        fontWeight = if (uiState.isProtectionActive || isDegraded) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.testTag("focus_state_subtitle")
                    )
                }

                // Inline warning if Accessibility is missing/revoked, restricted, or session degraded
                AnimatedVisibility(visible = !uiState.protectionFeedbackMessage.isNullOrBlank()) {
                    ClayCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("protection_permission_warning"),
                        cornerRadius = 24.dp,
                        containerColor = MavlySignatureRedTint,
                        borderColor = MavlySignatureRedBorder,
                        shadowColor = MavlySignatureRed.copy(alpha = 0.08f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MavlySignatureRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = uiState.protectionFeedbackMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MavlyDeepSlate,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    if (isDegraded || isRecovering) {
                                        onRunRecoveryCheck()
                                    } else {
                                        onOpenPermissionsSetup()
                                    }
                                }) {
                                    Text(
                                        text = if (isDegraded || isRecovering) "Recover" else "Fix",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MavlySignatureRed
                                    )
                                }
                            }
                            if (uiState.permissionSnapshot?.restrictedSettingsSuspected == true) {
                                TextButton(
                                    onClick = onOpenAppInfoForRestrictedSettings,
                                    modifier = Modifier.testTag("dashboard_open_app_info_button")
                                ) {
                                    Text(
                                        text = "Open App Info → Allow restricted settings",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MavlySignatureRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Large Tactile Claymorphism Protection ON/OFF Control
                ClayProtectionToggle(
                    isActive = uiState.isProtectionActive,
                    onToggle = {
                        haptics.triggerToggle()
                        onToggleProtection()
                    },
                    modifier = Modifier.testTag("protection_toggle_button")
                )

                // Centered Digital Elapsed Timer Display (HH:MM:SS)
                ClayCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protection_timer_card"),
                    cornerRadius = 32.dp,
                    borderColor = if (uiState.isProtectionActive || isDegraded) MavlySignatureRedBorder else MavlySoftBorder
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OxamStatusPill(
                            label = when {
                                uiState.isProtectionActive -> "ACTIVE SESSION"
                                isPreparing -> "STARTING SERVICE"
                                isRecovering -> "RECOVERING (${uiState.sessionSnapshot.recoveryAttempts}/3)"
                                isDegraded -> "DEGRADED"
                                uiState.elapsedProtectionSeconds > 0 -> "PAUSED"
                                else -> "READY"
                            },
                            accentColor = if (uiState.isProtectionActive || isDegraded || isRecovering) {
                                MavlySignatureRed
                            } else {
                                MavlyCoolGray
                            },
                            showDot = uiState.isProtectionActive || isDegraded || isRecovering
                        )

                        Text(
                            text = formatSecondsToHhMmSs(uiState.elapsedProtectionSeconds),
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontFamily = QuicksandFontFamily,
                                fontSize = 52.sp,
                                lineHeight = 58.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (uiState.isProtectionActive) MavlyDeepSlate else MavlyCoolGray,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("protection_elapsed_timer")
                        )

                        Text(
                            text = when {
                                uiState.isProtectionActive -> "Elapsed focus protection time"
                                isPreparing -> "Waiting for Android Accessibility Service bind"
                                isDegraded -> "Timer paused cleanly while service is offline"
                                else -> "Timer runs only while protection is active"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MavlyCoolGray,
                            textAlign = TextAlign.Center
                        )

                        if (!uiState.isProtectionActive &&
                            !uiState.sessionSnapshot.isLiveSession &&
                            uiState.elapsedProtectionSeconds > 0
                        ) {
                            TextButton(
                                onClick = {
                                    haptics.triggerStepTick()
                                    onResetTimer()
                                },
                                modifier = Modifier.testTag("reset_timer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = MavlyCoolGray,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Reset Session Timer",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MavlyCoolGray
                                )
                            }
                        }
                    }
                }

                // Protection Summary Card (Strictly Real, Supported Features Only)
                ClayCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protection_summary_card"),
                    cornerRadius = 28.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "PROTECTION SUMMARY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MavlyCoolGray
                        )

                        SummaryMetricRow(
                            label = "Protection Status",
                            value = when {
                                uiState.isProtectionActive -> "Active"
                                isPreparing -> "Starting"
                                isRecovering -> "Recovering"
                                isDegraded -> "Degraded"
                                else -> "Paused"
                            },
                            highlight = uiState.isProtectionActive || isDegraded
                        )

                        HorizontalDivider(color = MavlySoftBorder)

                        SummaryMetricRow(
                            label = "Session Duration",
                            value = formatSecondsToHhMmSs(uiState.elapsedProtectionSeconds),
                            highlight = false
                        )

                        HorizontalDivider(color = MavlySoftBorder)

                        SummaryMetricRow(
                            label = "Tamper Guard",
                            value = if (uiState.deviceAdminActive) {
                                "Device Admin + Shade Guard"
                            } else if (uiState.accessibilityGranted) {
                                "Shade Guard Ready"
                            } else {
                                "Permissions Needed"
                            },
                            highlight = uiState.accessibilityGranted && uiState.isProtectionActive
                        )

                        HorizontalDivider(color = MavlySoftBorder)

                        Text(
                            text = "Protected Feeds (${uiState.activeShieldCount} active)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MavlyDeepSlate
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            uiState.apps.forEach { app ->
                                ProtectedFeedToggleRow(
                                    app = app,
                                    onToggle = {
                                        haptics.triggerToggle()
                                        onToggleAppBlock(app.id)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = MavlyGhostWhite,
            contentColor = MavlyDeepSlate,
            dragHandle = null
        ) {
            MinimalSettingsSheetContent(
                uiState = uiState,
                onOpenAccessibilitySettings = {
                    showSettingsSheet = false
                    onOpenAccessibilitySettings()
                },
                onOpenUsageAccessSettings = {
                    showSettingsSheet = false
                    onOpenUsageAccessSettings()
                },
                onOpenBatteryOptimizationSettings = {
                    showSettingsSheet = false
                    onOpenBatteryOptimizationSettings()
                },
                onOpenAppInfoForRestrictedSettings = {
                    showSettingsSheet = false
                    onOpenAppInfoForRestrictedSettings()
                },
                onOpenOemBackgroundSettings = {
                    showSettingsSheet = false
                    onOpenOemBackgroundSettings()
                },
                onLaunchDeviceAdmin = {
                    runCatching { deviceAdminLauncher.launch(buildDeviceAdminIntent()) }
                },
                onSignOut = {
                    showSettingsSheet = false
                    onSignOut()
                }
            )
        }
    }
}

@Composable
private fun SummaryMetricRow(
    label: String,
    value: String,
    highlight: Boolean
) {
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
            style = MaterialTheme.typography.titleSmall.copy(
                fontFeatureSettings = "tnum"
            ),
            color = if (highlight) MavlySignatureRed else MavlyDeepSlate,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ProtectedFeedToggleRow(
    app: BlockedApp,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MavlyGhostWhite)
            .border(1.dp, MavlySoftBorder, RoundedCornerShape(18.dp))
            .clickable { onToggle() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (app.isBlocked) MavlySignatureRedTint else MavlyPureWhite)
                    .border(
                        1.dp,
                        if (app.isBlocked) MavlySignatureRedBorder else MavlySoftBorder,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (app.isBlocked) MavlySignatureRed else MavlyCoolGray,
                    modifier = Modifier.size(17.dp)
                )
            }
            Column {
                Text(
                    text = app.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MavlyDeepSlate
                )
                Text(
                    text = app.blockedTargetLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
        }

        Switch(
            checked = app.isBlocked,
            onCheckedChange = { onToggle() },
            modifier = Modifier.testTag("toggle_${app.id}"),
            colors = SwitchDefaults.colors(
                checkedThumbColor = MavlyPureWhite,
                checkedTrackColor = MavlySignatureRed,
                uncheckedThumbColor = MavlyPureWhite,
                uncheckedTrackColor = MavlySoftBorder,
                uncheckedBorderColor = MavlySoftBorder
            )
        )
    }
}

@Composable
private fun MinimalSettingsSheetContent(
    uiState: OxamUiState,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit,
    onOpenOemBackgroundSettings: () -> Unit,
    onLaunchDeviceAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    val snapshot = uiState.permissionSnapshot

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = MavlyDeepSlate
        )

        ClayCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 24.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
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
                        text = "Google Sign-In (Supabase) available soon",
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                }
            }
        }

        ClayCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 24.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "SYSTEM PERMISSIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )
                SettingsPermRow("Accessibility Service", uiState.accessibilityGranted, onOpenAccessibilitySettings)
                SettingsPermRow("Usage Access", uiState.usageAccessGranted, onOpenUsageAccessSettings)
                SettingsPermRow("Device Admin", uiState.deviceAdminActive, onLaunchDeviceAdmin)
                SettingsPermRow("Battery Exclusion", uiState.batteryOptimizationIgnored, onOpenBatteryOptimizationSettings)
                SettingsPermRow("App Info (Restricted Settings)", !snapshot?.restrictedSettingsSuspected.let { it == true }, onOpenAppInfoForRestrictedSettings)
                if (snapshot?.oemGuidance?.autostartSupported == true) {
                    SettingsPermRow("${snapshot.oemFamily.displayName} Background", false, onOpenOemBackgroundSettings)
                }
            }
        }

        ClayCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_diagnostics_card"),
            cornerRadius = 24.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "PROTECTION DIAGNOSTICS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )
                DiagnosticRow("Android Version", snapshot?.androidVersionLabel ?: "Android")
                DiagnosticRow("Device OEM", snapshot?.oemFamily?.displayName ?: "Standard Android")
                DiagnosticRow("Install Origin", snapshot?.installOrigin?.displayLabel ?: "Verified")
                DiagnosticRow(
                    "Service Health",
                    when {
                        uiState.isServiceOperational -> "Bound & Operational"
                        uiState.isServiceConnected -> "Connected (Idle)"
                        uiState.accessibilityGranted -> "Enabled (Not Bound)"
                        else -> "Disabled"
                    }
                )
                DiagnosticRow("Management Mode", uiState.deviceManagementMode.label)
                if (uiState.uninstallLimitationNotice.isNotBlank()) {
                    Text(
                        text = uiState.uninstallLimitationNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                }
            }
        }

        ClayButton(
            onClick = {
                haptics.triggerAlert()
                onSignOut()
            },
            isPrimary = false,
            modifier = Modifier.testTag("logout_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                tint = MavlyPianoBlack,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(id = R.string.btn_logout),
                style = MaterialTheme.typography.labelLarge,
                color = MavlyDeepSlate,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MavlyCoolGray
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MavlyDeepSlate,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SettingsPermRow(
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
            color = if (granted) MavlySignatureRedTint else MavlyGhostWhite,
            border = BorderStroke(1.dp, if (granted) MavlySignatureRedBorder else MavlySoftBorder)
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
                        tint = MavlySignatureRed,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = if (granted) "Active" else "Manage",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (granted) MavlySignatureRed else MavlyCoolGray
                )
            }
        }
    }
}
