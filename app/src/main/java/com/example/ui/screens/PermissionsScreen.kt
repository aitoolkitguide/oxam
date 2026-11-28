package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.OxamUiState
import com.example.permission.PermissionId
import com.example.permission.PermissionState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamLogoBadge
import com.example.ui.components.OxamScreenFrame
import com.example.ui.components.OxamStatusPill
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder

@Composable
fun PermissionsScreen(
    uiState: OxamUiState,
    onRefreshPermissions: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    buildDeviceAdminIntent: () -> Intent,
    onAllRequiredPermissionsVerified: () -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit = {},
    onOpenOemBackgroundSettings: () -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedbackManager.current

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPermissions()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    // Live verification on entry and whenever returning from Android System Settings
    DisposableEffect(lifecycleOwner, context) {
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

    // Automatically advance to the Main Timer Screen once all REQUIRED permissions are verified
    LaunchedEffect(uiState.requiredPermissionsGranted) {
        if (uiState.requiredPermissionsGranted) {
            onAllRequiredPermissionsVerified()
        }
    }

    val snapshot = uiState.permissionSnapshot
    val a11yDiag = snapshot?.diagnostic(PermissionId.ACCESSIBILITY_SERVICE)
    val usageDiag = snapshot?.diagnostic(PermissionId.USAGE_ACCESS)
    val batteryDiag = snapshot?.diagnostic(PermissionId.BATTERY_OPTIMIZATION)
    val notifDiag = snapshot?.diagnostic(PermissionId.POST_NOTIFICATIONS)
    val showRestrictedRecovery = !uiState.accessibilityGranted &&
        (a11yDiag?.restrictedSettingsLikely == true ||
            a11yDiag?.state == PermissionState.RESTRICTED ||
            uiState.showRestrictedSettingsGuide)

    OxamScreenFrame {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Minimal Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OxamLogoBadge(size = 42.dp)
                    Text(
                        text = stringResource(id = R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MavlyDeepSlate
                    )
                }

                OxamStatusPill(
                    label = when {
                        uiState.requiredPermissionsGranted -> "VERIFIED"
                        showRestrictedRecovery -> "RESTRICTED"
                        else -> "SETUP"
                    },
                    accentColor = if (uiState.requiredPermissionsGranted || showRestrictedRecovery) {
                        MavlySignatureRed
                    } else {
                        MavlyCoolGray
                    },
                    showDot = uiState.requiredPermissionsGranted || showRestrictedRecovery
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.permissions_headline),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MavlyDeepSlate
                )

                Text(
                    text = stringResource(id = R.string.permissions_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MavlyCoolGray
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "REQUIRED",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlySignatureRed
                )

                ClayPermissionCard(
                    title = "Accessibility Service",
                    explanation = a11yDiag?.failureReason
                        ?: "Identifies and blocks distracting Reels, Shorts, and Spotlight feeds while keeping helpful content accessible.",
                    icon = Icons.Rounded.AccessibilityNew,
                    granted = uiState.accessibilityGranted,
                    permissionState = a11yDiag?.state,
                    isRequired = true,
                    actionLabel = stateActionLabel(
                        granted = uiState.accessibilityGranted,
                        state = a11yDiag?.state,
                        grantedLabel = "Granted",
                        defaultLabel = "Grant Access"
                    ),
                    onClick = {
                        haptics.triggerClick()
                        onOpenAccessibilitySettings()
                    },
                    testTag = "accessibility_permission_toggle"
                )

                // Dedicated Android 13+ Restricted Settings & Security Policy Recovery Card
                AnimatedVisibility(visible = showRestrictedRecovery) {
                    RestrictedSettingsRecoveryCard(
                        isAdvancedProtection = a11yDiag?.advancedProtectionBlocked == true,
                        steps = a11yDiag?.recoverySteps.orEmpty(),
                        onOpenAppInfo = {
                            haptics.triggerClick()
                            onOpenAppInfoForRestrictedSettings()
                        },
                        onOpenAccessibility = {
                            haptics.triggerClick()
                            onOpenAccessibilitySettings()
                        }
                    )
                }

                ClayPermissionCard(
                    title = "Usage Access",
                    explanation = usageDiag?.failureReason
                        ?: "Verifies foreground app activity so Oxam knows when protected apps are opened.",
                    icon = Icons.Rounded.QueryStats,
                    granted = uiState.usageAccessGranted,
                    permissionState = usageDiag?.state,
                    isRequired = true,
                    actionLabel = stateActionLabel(
                        granted = uiState.usageAccessGranted,
                        state = usageDiag?.state,
                        grantedLabel = "Granted",
                        defaultLabel = "Grant Access"
                    ),
                    onClick = {
                        haptics.triggerClick()
                        onOpenUsageAccessSettings()
                    },
                    testTag = "usage_permission_toggle"
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "OPTIONAL HARDENING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )

                ClayPermissionCard(
                    title = "Device Administrator",
                    explanation = "Adds tamper deterrence while protection is active. Standard consumer Android devices still allow removal in Settings unless enterprise-managed.",
                    icon = Icons.Rounded.AdminPanelSettings,
                    granted = uiState.deviceAdminActive,
                    permissionState = if (uiState.deviceAdminActive) PermissionState.GRANTED else PermissionState.NOT_REQUESTED,
                    isRequired = false,
                    actionLabel = if (uiState.deviceAdminActive) "Active" else "Enable",
                    onClick = {
                        haptics.triggerClick()
                        runCatching {
                            deviceAdminLauncher.launch(buildDeviceAdminIntent())
                        }
                    },
                    testTag = "device_admin_permission_toggle"
                )

                ClayPermissionCard(
                    title = "Battery Exclusion",
                    explanation = buildString {
                        append(
                            batteryDiag?.failureReason
                                ?: "Keeps Oxam's protection service uninterrupted in the background."
                        )
                        val note = snapshot?.oemGuidance?.securityAppRestrictionNote
                        if (!note.isNullOrBlank()) {
                            append(" ")
                            append(note)
                        }
                    },
                    icon = Icons.Rounded.BatteryChargingFull,
                    granted = uiState.batteryOptimizationIgnored,
                    permissionState = batteryDiag?.state,
                    isRequired = false,
                    actionLabel = stateActionLabel(
                        granted = uiState.batteryOptimizationIgnored,
                        state = batteryDiag?.state,
                        grantedLabel = "Allowed",
                        defaultLabel = "Allow"
                    ),
                    onClick = {
                        haptics.triggerClick()
                        onOpenBatteryOptimizationSettings()
                    },
                    secondaryActionLabel = if (snapshot?.oemGuidance?.autostartSupported == true) {
                        "${snapshot.oemFamily.displayName} Background Settings"
                    } else null,
                    onSecondaryActionClick = {
                        haptics.triggerClick()
                        onOpenOemBackgroundSettings()
                    },
                    testTag = "battery_permission_toggle"
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ClayPermissionCard(
                        title = "Session Alerts (Notifications)",
                        explanation = notifDiag?.failureReason
                            ?: "Shows persistent session state and alerts you immediately if Android pauses protection.",
                        icon = Icons.Rounded.NotificationsActive,
                        granted = uiState.notificationPermissionGranted,
                        permissionState = notifDiag?.state,
                        isRequired = false,
                        actionLabel = if (uiState.notificationPermissionGranted) "Allowed" else "Allow",
                        onClick = {
                            haptics.triggerClick()
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        testTag = "notification_permission_toggle"
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Bottom Primary CTA & Retry Check
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ClayButton(
                    onClick = {
                        haptics.triggerClick()
                        when {
                            uiState.requiredPermissionsGranted -> onAllRequiredPermissionsVerified()
                            !uiState.accessibilityGranted && showRestrictedRecovery ->
                                onOpenAppInfoForRestrictedSettings()
                            !uiState.accessibilityGranted -> onOpenAccessibilitySettings()
                            else -> onOpenUsageAccessSettings()
                        }
                    },
                    isPrimary = true,
                    modifier = Modifier.testTag("grant_permissions_button")
                ) {
                    Text(
                        text = when {
                            uiState.requiredPermissionsGranted -> "Continue to Focus Timer"
                            !uiState.accessibilityGranted && showRestrictedRecovery ->
                                "Open App Info (Allow Restricted)"
                            !uiState.accessibilityGranted -> "Enable Accessibility Service"
                            else -> "Enable Usage Access"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MavlyPureWhite,
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = {
                        haptics.triggerStepTick()
                        onRefreshPermissions()
                    },
                    modifier = Modifier.testTag("verify_permissions_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = MavlyCoolGray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Re-check Permissions",
                        style = MaterialTheme.typography.labelMedium,
                        color = MavlyCoolGray
                    )
                }
            }
        }
    }
}

@Composable
private fun RestrictedSettingsRecoveryCard(
    isAdvancedProtection: Boolean,
    steps: List<String>,
    onOpenAppInfo: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    ClayCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("restricted_settings_recovery_card"),
        cornerRadius = 26.dp,
        containerColor = MavlySignatureRedTint,
        borderColor = MavlySignatureRedBorder,
        shadowColor = MavlySignatureRed.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isAdvancedProtection) Icons.Rounded.WarningAmber else Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = MavlySignatureRed,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isAdvancedProtection) {
                        "Android Security Policy Active"
                    } else {
                        "Fix \"App was denied access\" (Restricted Setting)"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MavlyDeepSlate,
                    fontWeight = FontWeight.Bold
                )
            }

            val displaySteps = steps.ifEmpty {
                listOf(
                    "Open Accessibility Settings and try toggling Oxam once so Android registers the prompt.",
                    "Tap Open App Info → tap top-right ⋮ menu → Allow restricted settings.",
                    "Confirm your device PIN or biometric, then enable Oxam in Accessibility Settings."
                )
            }

            displaySteps.forEach { step ->
                Text(
                    text = "• $step",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyDeepSlate
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ClayButton(
                    onClick = onOpenAppInfo,
                    isPrimary = true,
                    cornerRadius = 18.dp,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_app_info_restricted_button")
                ) {
                    Text(
                        text = "Open App Info",
                        style = MaterialTheme.typography.labelMedium,
                        color = MavlyPureWhite,
                        fontWeight = FontWeight.Bold
                    )
                }

                ClayButton(
                    onClick = onOpenAccessibility,
                    isPrimary = false,
                    cornerRadius = 18.dp,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_accessibility_recovery_button")
                ) {
                    Text(
                        text = "Accessibility",
                        style = MaterialTheme.typography.labelMedium,
                        color = MavlyDeepSlate,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun stateActionLabel(
    granted: Boolean,
    state: PermissionState?,
    grantedLabel: String,
    defaultLabel: String
): String {
    if (granted) return grantedLabel
    return when (state) {
        PermissionState.RESTRICTED -> "Restricted"
        PermissionState.DENIED -> "Retry"
        PermissionState.ERROR -> "Fix"
        PermissionState.UNSUPPORTED -> "Unavailable"
        else -> defaultLabel
    }
}

@Composable
private fun ClayPermissionCard(
    title: String,
    explanation: String,
    icon: ImageVector,
    granted: Boolean,
    permissionState: PermissionState?,
    isRequired: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
    testTag: String,
    secondaryActionLabel: String? = null,
    onSecondaryActionClick: (() -> Unit)? = null
) {
    val isRestrictedOrError = !granted && (
        permissionState == PermissionState.RESTRICTED ||
            permissionState == PermissionState.ERROR
        )

    ClayCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        cornerRadius = 26.dp,
        borderColor = if (granted || isRestrictedOrError) MavlySignatureRedBorder else MavlySoftBorder,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            .size(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (granted) MavlySignatureRedTint else MavlyGhostWhite)
                            .border(
                                1.dp,
                                if (granted) MavlySignatureRedBorder else MavlySoftBorder,
                                RoundedCornerShape(16.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = if (granted || isRestrictedOrError) MavlySignatureRed else MavlyDeepSlate,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MavlyDeepSlate
                        )
                        Text(
                            text = when {
                                permissionState == PermissionState.RESTRICTED -> "Restricted by Android"
                                isRequired -> "Required"
                                else -> "Optional"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if ((isRequired && !granted) || isRestrictedOrError) MavlySignatureRed else MavlyCoolGray
                        )
                    }
                }

                // Status & Action Pill
                Surface(
                    shape = CircleShape,
                    color = if (granted || isRestrictedOrError) MavlySignatureRedTint else MavlyGhostWhite,
                    border = BorderStroke(
                        1.dp,
                        if (granted || isRestrictedOrError) MavlySignatureRedBorder else MavlySoftBorder
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = if (granted || isRestrictedOrError) MavlySignatureRed else MavlyDeepSlate,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (granted || isRestrictedOrError) MavlySignatureRed else MavlyDeepSlate
                        )
                    }
                }
            }

            Text(
                text = explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MavlyCoolGray
            )

            if (!secondaryActionLabel.isNullOrBlank() && onSecondaryActionClick != null) {
                TextButton(
                    onClick = onSecondaryActionClick,
                    modifier = Modifier.testTag("${testTag}_secondary_action")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = MavlySignatureRed,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = secondaryActionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlySignatureRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
