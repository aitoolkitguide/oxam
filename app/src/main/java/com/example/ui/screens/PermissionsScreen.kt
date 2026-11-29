package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.OxamUiState
import com.example.permission.AccessibilityStateMachine
import com.example.permission.IntentAvailabilityStatus
import com.example.permission.OnboardingStep
import com.example.permission.PermissionDiagnostic
import com.example.permission.PermissionFlowState
import com.example.permission.PermissionId
import com.example.permission.PermissionStatus
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamOfficialLogo
import com.example.ui.components.OxamPrimaryButton
import com.example.ui.components.OxamSecondaryButton
import com.example.ui.components.OxamStatusBadge
import com.example.ui.components.PermissionCard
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionsScreen(
    uiState: OxamUiState,
    onRefreshPermissions: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenRestrictedSettings: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenBatteryOptimization: () -> Unit,
    onOpenOemBackgroundSettings: () -> Unit = {},
    onMarkNotificationsRequested: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onLaunchDeviceAdmin: () -> Unit,
    onSelectStep: (OnboardingStep) -> Unit = {},
    onSkipOptionalSetup: () -> Unit = {},
    onConfirmRestrictedBlocked: () -> Unit = {},
    onDismissRestrictedBlocked: () -> Unit = {},
    onDismissNavigationNotice: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onContinueToApp: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val fontScale = LocalDensity.current.fontScale

    var showOverviewDashboard by rememberSaveable {
        mutableStateOf(uiState.isPermissionOnboardingCompleted)
    }
    var detailPermissionName by rememberSaveable { mutableStateOf<String?>(null) }

    val detailPermissionId = detailPermissionName?.let { raw ->
        PermissionId.entries.firstOrNull { it.name == raw }
    }
    val detailDiag = detailPermissionId?.let { id ->
        uiState.permissionSnapshot.diagnostics.firstOrNull { it.id == id }
    }

    if (detailDiag == null && onBack != null) {
        BackHandler(onBack = onBack)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    val triggerNotificationAction: () -> Unit = {
        onMarkNotificationsRequested()
        val notifStatus = uiState.permissionSnapshot.statusOf(PermissionId.NOTIFICATIONS)
        if (notifStatus == PermissionStatus.DENIED || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onOpenNotificationSettings()
        } else {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val openSettingsForPermission: (PermissionId) -> Unit = { id ->
        haptics?.triggerClick()
        when (id) {
            PermissionId.ACCESSIBILITY -> onOpenAccessibility()
            PermissionId.USAGE_ACCESS -> onOpenUsageAccess()
            PermissionId.BATTERY_OPTIMIZATION -> onOpenBatteryOptimization()
            PermissionId.NOTIFICATIONS -> triggerNotificationAction()
            PermissionId.OVERLAY -> Unit
            PermissionId.DEVICE_ADMIN -> onLaunchDeviceAdmin()
        }
    }

    if (detailDiag != null) {
        PermissionDetailScreen(
            diag = detailDiag,
            icon = permissionIcon(detailDiag.id),
            oemGuidance = uiState.permissionSnapshot.oemGuidance,
            accessibilityState = uiState.permissionSnapshot.accessibilityState,
            onOpenSettings = { openSettingsForPermission(detailDiag.id) },
            onOpenRestrictedAppInfo = {
                haptics?.triggerClick()
                onOpenRestrictedSettings()
            },
            onConfirmRestrictedBlocked = {
                haptics?.triggerClick()
                onConfirmRestrictedBlocked()
            },
            onVerifyPermission = {
                haptics?.triggerClick()
                onRefreshPermissions()
            },
            onBack = { detailPermissionName = null }
        )
        return
    }

    val snapshot = uiState.permissionSnapshot
    val accDiag = snapshot.diagnostics.firstOrNull { it.id == PermissionId.ACCESSIBILITY }
    val usageDiag = snapshot.diagnostics.firstOrNull { it.id == PermissionId.USAGE_ACCESS }
    val notifDiag = snapshot.diagnostics.firstOrNull { it.id == PermissionId.NOTIFICATIONS }
    val batteryDiag = snapshot.diagnostics.firstOrNull { it.id == PermissionId.BATTERY_OPTIMIZATION }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPadding = if (maxWidth < 360.dp) 14.dp else 20.dp
        val containerMaxWidth = if (maxWidth >= 700.dp) 820.dp else 640.dp
        val isTwoColumnGrid = maxWidth >= 680.dp && fontScale < 1.35f
        val stackModeChips = maxWidth < 350.dp && fontScale >= 1.35f
        val compactHeader = maxWidth < 360.dp || fontScale >= 1.3f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = containerMaxWidth)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Responsive Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = {
                                haptics?.triggerClick()
                                onBack()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("permissions_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = MavlyDeepSlate
                            )
                        }
                    } else {
                        OxamOfficialLogo(size = if (compactHeader) 34.dp else 38.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.permissions_title),
                            style = if (compactHeader) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.headlineMedium
                            },
                            fontWeight = FontWeight.Bold,
                            color = MavlyDeepSlate
                        )
                        Text(
                            text = if (showOverviewDashboard) {
                                "Interactive status dashboard & guided setup"
                            } else {
                                "Step ${uiState.onboardingStep.stepIndex.coerceIn(1, 6)} of 6 • ${uiState.onboardingStep.title}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyCoolGray
                        )
                    }
                }
                IconButton(
                    onClick = {
                        haptics?.triggerClick()
                        onRefreshPermissions()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("permissions_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Verify permissions",
                        tint = MavlyDeepSlate
                    )
                }
            }

            // Progress Bar
            val progressFraction = when {
                uiState.isAccessibilityGranted && uiState.isUsageAccessGranted -> 1f
                uiState.isAccessibilityGranted -> 0.65f
                else -> (uiState.onboardingStep.stepIndex / 7f).coerceIn(0.12f, 0.9f)
            }
            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = if (uiState.isAccessibilityGranted && uiState.isUsageAccessGranted) MavlyPianoBlack else MavlySignatureRed,
                trackColor = MavlySoftBorder,
                strokeCap = StrokeCap.Round
            )

            // Responsive Mode Switcher
            if (stackModeChips) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeToggleChip(
                        label = "Guided Setup",
                        selected = !showOverviewDashboard,
                        onClick = {
                            haptics?.triggerClick()
                            showOverviewDashboard = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mode_guided_setup")
                    )
                    ModeToggleChip(
                        label = "All Permissions",
                        selected = showOverviewDashboard,
                        onClick = {
                            haptics?.triggerClick()
                            showOverviewDashboard = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mode_all_permissions")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeToggleChip(
                        label = "Guided Setup",
                        selected = !showOverviewDashboard,
                        onClick = {
                            haptics?.triggerClick()
                            showOverviewDashboard = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_guided_setup")
                    )
                    ModeToggleChip(
                        label = "All Permissions",
                        selected = showOverviewDashboard,
                        onClick = {
                            haptics?.triggerClick()
                            showOverviewDashboard = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_all_permissions")
                    )
                }
            }

            // Settings Navigation Fallback / Error Notice
            if (!uiState.settingsNavigationNotice.isNullOrBlank()) {
                ClayCard(
                    containerColor = MavlyPureWhite,
                    borderColor = MavlySignatureRedBorder,
                    modifier = Modifier.testTag("settings_navigation_notice")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MavlySignatureRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = uiState.settingsNavigationNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyDeepSlate
                            )
                        }
                        IconButton(
                            onClick = onDismissNavigationNotice,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss notice",
                                tint = MavlyCoolGray,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (!showOverviewDashboard) {
                GuidedSequentialSetupContent(
                    uiState = uiState,
                    accDiag = accDiag,
                    usageDiag = usageDiag,
                    notifDiag = notifDiag,
                    batteryDiag = batteryDiag,
                    onRefreshPermissions = onRefreshPermissions,
                    onOpenAccessibility = onOpenAccessibility,
                    onOpenRestrictedSettings = onOpenRestrictedSettings,
                    onConfirmRestrictedBlocked = onConfirmRestrictedBlocked,
                    onDismissRestrictedBlocked = onDismissRestrictedBlocked,
                    onOpenUsageAccess = onOpenUsageAccess,
                    onOpenBatteryOptimization = onOpenBatteryOptimization,
                    onOpenOemBackgroundSettings = onOpenOemBackgroundSettings,
                    onTriggerNotificationAction = triggerNotificationAction,
                    onSelectStep = onSelectStep,
                    onSkipOptionalSetup = onSkipOptionalSetup,
                    onOpenPermissionDetails = { id -> detailPermissionName = id.name },
                    onContinueToApp = {
                        onRefreshPermissions()
                        onContinueToApp()
                    }
                )
            } else {
                // Separate Service Disconnected Recovery Banner (Accessibility enabled, service unbound)
                if (snapshot.isServiceDisconnectedRecoveryNeeded) {
                    AccessibilityServiceRecoveryCard(
                        onVerifyConnection = {
                            haptics?.triggerClick()
                            onRefreshPermissions()
                        },
                        onOpenAccessibility = {
                            haptics?.triggerClick()
                            onOpenAccessibility()
                        }
                    )
                }

                // Restricted Settings Recovery ONLY when explicitly confirmed (never inferred from API level or install source)
                if (snapshot.isRestrictedConfirmed) {
                    RestrictedSettingsRecoveryCard(
                        onOpenAppInfo = {
                            haptics?.triggerClick()
                            onOpenRestrictedSettings()
                        },
                        onOpenAccessibility = {
                            haptics?.triggerClick()
                            onOpenAccessibility()
                        },
                        onDismissRecovery = {
                            haptics?.triggerClick()
                            onDismissRestrictedBlocked()
                        }
                    )
                }

                val diagnostics = snapshot.diagnostics
                if (isTwoColumnGrid) {
                    diagnostics.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            rowItems.forEach { diag ->
                                Box(modifier = Modifier.weight(1f)) {
                                    DiagnosticPermissionCardItem(
                                        diag = diag,
                                        accessibilityState = snapshot.accessibilityState,
                                        onPrimaryAction = { openSettingsForPermission(diag.id) },
                                        onVerifyPermissions = {
                                            haptics?.triggerClick()
                                            onRefreshPermissions()
                                        },
                                        onConfirmRestrictedBlocked = {
                                            haptics?.triggerClick()
                                            onConfirmRestrictedBlocked()
                                        },
                                        onOpenDetails = {
                                            haptics?.triggerClick()
                                            detailPermissionName = diag.id.name
                                        }
                                    )
                                }
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    diagnostics.forEach { diag ->
                        DiagnosticPermissionCardItem(
                            diag = diag,
                            accessibilityState = snapshot.accessibilityState,
                            onPrimaryAction = { openSettingsForPermission(diag.id) },
                            onVerifyPermissions = {
                                haptics?.triggerClick()
                                onRefreshPermissions()
                            },
                            onConfirmRestrictedBlocked = {
                                haptics?.triggerClick()
                                onConfirmRestrictedBlocked()
                            },
                            onOpenDetails = {
                                haptics?.triggerClick()
                                detailPermissionName = diag.id.name
                            }
                        )
                    }
                }

                OemGuidanceCard(uiState = uiState, onOpenOemSettings = onOpenOemBackgroundSettings)

                OxamPrimaryButton(
                    text = if (uiState.isAccessibilityGranted && uiState.isUsageAccessGranted) {
                        "Continue to Oxam"
                    } else {
                        "Verify & Enter Dashboard"
                    },
                    onClick = {
                        onRefreshPermissions()
                        onContinueToApp()
                    },
                    modifier = Modifier.testTag("permissions_continue_button")
                )
            }

            if (!uiState.isAccessibilityGranted || !uiState.isUsageAccessGranted) {
                TextButton(
                    onClick = {
                        haptics?.triggerClick()
                        onContinueToApp()
                    },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("configure_later_button")
                ) {
                    Text(
                        text = "Configure later in Settings (protection stays inactive)",
                        color = MavlyCoolGray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticPermissionCardItem(
    diag: PermissionDiagnostic,
    accessibilityState: AccessibilityStateMachine,
    onPrimaryAction: () -> Unit,
    onVerifyPermissions: () -> Unit,
    onConfirmRestrictedBlocked: () -> Unit,
    onOpenDetails: () -> Unit
) {
    val isAcc = diag.id == PermissionId.ACCESSIBILITY
    val accDisconnected = isAcc && accessibilityState == AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED
    val accSuspectedRestricted = isAcc && accessibilityState == AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED
    val accConfirmedRestricted = isAcc && accessibilityState == AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED
    val accError = isAcc && accessibilityState == AccessibilityStateMachine.PERMISSION_ERROR

    val badgeLabel = when {
        diag.id == PermissionId.NOTIFICATIONS && !diag.isApplicableOnDevice ->
            "Included (Android ${Build.VERSION.RELEASE})"
        accDisconnected -> "Service Disconnected"
        else -> null
    }

    val primaryLabel = when {
        !diag.isApplicableOnDevice -> null
        accDisconnected -> "Open Accessibility Settings"
        accConfirmedRestricted -> "Open Accessibility Settings"
        diag.status == PermissionStatus.GRANTED -> null
        diag.id == PermissionId.ACCESSIBILITY -> "Open Accessibility Settings"
        diag.id == PermissionId.USAGE_ACCESS -> "Open Usage Access Settings"
        diag.id == PermissionId.NOTIFICATIONS ->
            if (diag.status == PermissionStatus.DENIED) "Open Notification Settings" else "Allow Notifications"
        diag.id == PermissionId.BATTERY_OPTIMIZATION -> "Configure Battery"
        diag.id == PermissionId.DEVICE_ADMIN -> "Enable Device Admin"
        else -> "Open Settings"
    }

    val secondaryLabel = when {
        accDisconnected -> "Verify Connection"
        accSuspectedRestricted -> "Switch Was Blocked / Greyed Out?"
        diag.flowState == PermissionFlowState.WAITING_FOR_USER ||
            diag.flowState == PermissionFlowState.ERROR ||
            accError -> "Verify Permission"
        else -> null
    }

    val secondaryClick: (() -> Unit)? = when {
        accSuspectedRestricted -> onConfirmRestrictedBlocked
        secondaryLabel != null -> onVerifyPermissions
        else -> null
    }

    val secondaryTag = when {
        accSuspectedRestricted -> "confirm_restricted_blocked_button"
        secondaryLabel != null -> "permission_verify_${diag.id.name.lowercase()}"
        else -> null
    }

    val recoveryText = when {
        accDisconnected -> "Permission is already enabled. Verify connection or toggle Oxam OFF/ON once to rebind."
        accConfirmedRestricted -> diag.remediationHint
        accSuspectedRestricted -> diag.remediationHint
        diag.status == PermissionStatus.REVOKED -> diag.remediationHint
        else -> null
    }

    PermissionCard(
        title = diag.id.title,
        shortDescription = diag.detail,
        whyNeeded = diag.whyNeeded,
        icon = permissionIcon(diag.id),
        flowState = if (accDisconnected) PermissionFlowState.VERIFYING else diag.flowState,
        badgeLabel = badgeLabel,
        instructions = diag.stepInstructions,
        instructionsDefaultExpanded = false,
        verificationFeedback = if (diag.status == PermissionStatus.GRANTED && !accDisconnected) {
            diag.remediationHint
        } else {
            null
        },
        recoveryGuidance = recoveryText,
        errorText = if (accError) diag.failureReason else null,
        primaryActionLabel = primaryLabel,
        onPrimaryAction = if (primaryLabel != null) onPrimaryAction else null,
        primaryActionTestTag = "permission_action_${diag.id.name.lowercase()}",
        secondaryActionLabel = secondaryLabel,
        onSecondaryAction = secondaryClick,
        secondaryActionTestTag = secondaryTag,
        detailsActionLabel = "View Setup Guide",
        onOpenDetails = onOpenDetails,
        detailsActionTestTag = "permission_details_${diag.id.name.lowercase()}",
        highlightedBorder = (diag.isRequired && diag.status != PermissionStatus.GRANTED) || accDisconnected,
        modifier = Modifier.testTag("permission_card_${diag.id.name.lowercase()}")
    )
}

@Composable
private fun GuidedSequentialSetupContent(
    uiState: OxamUiState,
    accDiag: PermissionDiagnostic?,
    usageDiag: PermissionDiagnostic?,
    notifDiag: PermissionDiagnostic?,
    batteryDiag: PermissionDiagnostic?,
    onRefreshPermissions: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenRestrictedSettings: () -> Unit,
    onConfirmRestrictedBlocked: () -> Unit,
    onDismissRestrictedBlocked: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenBatteryOptimization: () -> Unit,
    onOpenOemBackgroundSettings: () -> Unit,
    onTriggerNotificationAction: () -> Unit,
    onSelectStep: (OnboardingStep) -> Unit,
    onSkipOptionalSetup: () -> Unit,
    onOpenPermissionDetails: (PermissionId) -> Unit,
    onContinueToApp: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    val snapshot = uiState.permissionSnapshot
    val step = uiState.onboardingStep

    when (step) {
        OnboardingStep.WELCOME, OnboardingStep.CHECK_PERMISSIONS -> {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_step_welcome"),
                cornerRadius = 28.dp
            ) {
                OxamStatusBadge(text = "QUICK PRIVATE SETUP", isAccent = false)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Set up focus protection in under a minute.",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MavlyDeepSlate
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Oxam only asks for the Android permissions needed to detect distracting apps and block them during your chosen timer. Already-granted permissions are skipped automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MavlyCoolGray
                )
                Spacer(modifier = Modifier.height(14.dp))
                SetupSummaryRow("1. Accessibility Protection", uiState.isAccessibilityGranted, required = true)
                Spacer(modifier = Modifier.height(8.dp))
                SetupSummaryRow("2. Usage Access", uiState.isUsageAccessGranted, required = true)
                Spacer(modifier = Modifier.height(8.dp))
                SetupSummaryRow(
                    "3. Alerts & Battery (Optional)",
                    uiState.isNotificationGranted && uiState.isBatteryUnrestricted,
                    required = false
                )
                Spacer(modifier = Modifier.height(18.dp))
                OxamPrimaryButton(
                    text = if (uiState.isAccessibilityGranted && uiState.isUsageAccessGranted) {
                        "Verify Engine & Continue"
                    } else {
                        "Start Guided Setup"
                    },
                    onClick = {
                        onRefreshPermissions()
                        onSelectStep(snapshot.recommendedNextStep)
                    },
                    modifier = Modifier.testTag("start_guided_setup_button")
                )
            }
        }

        OnboardingStep.ACCESSIBILITY -> {
            val accState = snapshot.accessibilityState
            val accEnabled = snapshot.isAccessibilityPermissionEnabled
            val fallbackHint = if (accDiag?.intentAvailability == IntentAvailabilityStatus.FALLBACK_AVAILABLE) {
                "Your device uses a custom Settings layout; Oxam will open the nearest compatible Settings page."
            } else {
                null
            }

            if (accState == AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED) {
                AccessibilityServiceRecoveryCard(
                    onVerifyConnection = {
                        haptics?.triggerClick()
                        onRefreshPermissions()
                    },
                    onOpenAccessibility = {
                        haptics?.triggerClick()
                        onOpenAccessibility()
                    }
                )
                OxamPrimaryButton(
                    text = if (uiState.isUsageAccessGranted) "Next: Engine Check" else "Next: Usage Access",
                    onClick = {
                        onSelectStep(
                            if (uiState.isUsageAccessGranted) OnboardingStep.VERIFY_ENGINE else OnboardingStep.USAGE_ACCESS
                        )
                    },
                    modifier = Modifier.testTag("next_to_usage_button")
                )
            } else if (accEnabled) {
                PermissionCard(
                    title = "Accessibility Protection",
                    shortDescription = "Accessibility Protection is enabled and ready.",
                    whyNeeded = accDiag?.whyNeeded
                        ?: "Detects selected distracting apps during active focus sessions.",
                    icon = Icons.Rounded.AccessibilityNew,
                    flowState = PermissionFlowState.GRANTED,
                    verificationFeedback = "Permission verified — proceeding without extra prompts.",
                    primaryActionLabel = if (uiState.isUsageAccessGranted) "Next: Optional Reliability" else "Next: Usage Access",
                    onPrimaryAction = {
                        onSelectStep(
                            if (uiState.isUsageAccessGranted) OnboardingStep.OPTIONAL_SETUP else OnboardingStep.USAGE_ACCESS
                        )
                    },
                    primaryActionTestTag = "next_to_usage_button",
                    onOpenDetails = { onOpenPermissionDetails(PermissionId.ACCESSIBILITY) },
                    modifier = Modifier.testTag("onboarding_step_accessibility")
                )
            } else if (accState == AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED) {
                RestrictedSettingsRecoveryCard(
                    onOpenAppInfo = {
                        haptics?.triggerClick()
                        onOpenRestrictedSettings()
                    },
                    onOpenAccessibility = {
                        haptics?.triggerClick()
                        onOpenAccessibility()
                    },
                    onDismissRecovery = {
                        haptics?.triggerClick()
                        onDismissRestrictedBlocked()
                    }
                )
            } else {
                val isSuspected = accState == AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED
                val isError = accState == AccessibilityStateMachine.PERMISSION_ERROR
                PermissionCard(
                    title = "Enable Accessibility Protection",
                    shortDescription = accDiag?.detail
                        ?: "Allows Oxam to recognize when a selected app opens during an active timer and shield it.",
                    whyNeeded = accDiag?.whyNeeded
                        ?: "Oxam processes app switches strictly on-device and never reads passwords or messages.",
                    icon = Icons.Rounded.AccessibilityNew,
                    flowState = accDiag?.flowState ?: PermissionFlowState.REQUIRED,
                    badgeLabel = "STEP 1 • REQUIRED",
                    instructions = accDiag?.stepInstructions.orEmpty(),
                    instructionsDefaultExpanded = true,
                    verificationFeedback = fallbackHint,
                    recoveryGuidance = if (isSuspected) accDiag?.remediationHint else null,
                    errorText = if (isError) accDiag?.failureReason else null,
                    primaryActionLabel = "Open Accessibility Settings",
                    onPrimaryAction = {
                        haptics?.triggerClick()
                        onOpenAccessibility()
                    },
                    primaryActionTestTag = "open_accessibility_button",
                    secondaryActionLabel = if (isSuspected) {
                        "Switch Was Blocked / Greyed Out?"
                    } else {
                        "I Enabled It — Verify Now"
                    },
                    onSecondaryAction = {
                        haptics?.triggerClick()
                        if (isSuspected) {
                            onConfirmRestrictedBlocked()
                        } else {
                            onRefreshPermissions()
                        }
                    },
                    secondaryActionTestTag = if (isSuspected) {
                        "confirm_restricted_blocked_button"
                    } else {
                        "verify_accessibility_button"
                    },
                    onOpenDetails = { onOpenPermissionDetails(PermissionId.ACCESSIBILITY) },
                    detailsActionTestTag = "accessibility_view_guide_button",
                    highlightedBorder = true,
                    modifier = Modifier.testTag("onboarding_step_accessibility")
                )
            }
        }

        OnboardingStep.ACCESSIBILITY_RESTRICTED -> {
            if (snapshot.isAccessibilityPermissionEnabled) {
                PermissionCard(
                    title = "Accessibility Protection",
                    shortDescription = "Accessibility Protection is now enabled.",
                    whyNeeded = accDiag?.whyNeeded ?: "",
                    icon = Icons.Rounded.AccessibilityNew,
                    flowState = PermissionFlowState.GRANTED,
                    primaryActionLabel = if (uiState.isUsageAccessGranted) "Next: Optional Reliability" else "Next: Usage Access",
                    onPrimaryAction = {
                        onSelectStep(
                            if (uiState.isUsageAccessGranted) OnboardingStep.OPTIONAL_SETUP else OnboardingStep.USAGE_ACCESS
                        )
                    },
                    primaryActionTestTag = "next_to_usage_button",
                    modifier = Modifier.testTag("onboarding_step_restricted")
                )
            } else {
                Box(modifier = Modifier.fillMaxWidth().testTag("onboarding_step_restricted")) {
                    RestrictedSettingsRecoveryCard(
                        onOpenAppInfo = {
                            haptics?.triggerClick()
                            onOpenRestrictedSettings()
                        },
                        onOpenAccessibility = {
                            haptics?.triggerClick()
                            onSelectStep(OnboardingStep.ACCESSIBILITY)
                            onOpenAccessibility()
                        },
                        onDismissRecovery = {
                            haptics?.triggerClick()
                            onDismissRestrictedBlocked()
                        }
                    )
                }
            }
        }

        OnboardingStep.USAGE_ACCESS -> {
            val granted = usageDiag?.status == PermissionStatus.GRANTED
            PermissionCard(
                title = "Allow Usage Access",
                shortDescription = usageDiag?.detail
                    ?: "Oxam uses Android Usage Stats strictly on your device to verify foreground activity and keep your focus history accurate.",
                whyNeeded = usageDiag?.whyNeeded
                    ?: "Provides accurate foreground telemetry on OEM ROMs.",
                icon = Icons.Rounded.QueryStats,
                flowState = usageDiag?.flowState ?: PermissionFlowState.REQUIRED,
                badgeLabel = if (granted) "GRANTED" else "STEP 2 • REQUIRED",
                instructions = usageDiag?.stepInstructions.orEmpty(),
                instructionsDefaultExpanded = !granted,
                primaryActionLabel = if (granted) "Next: Optional Reliability" else "Open Usage Access Settings",
                onPrimaryAction = {
                    haptics?.triggerClick()
                    if (granted) {
                        onSelectStep(OnboardingStep.OPTIONAL_SETUP)
                    } else {
                        onOpenUsageAccess()
                    }
                },
                primaryActionTestTag = if (granted) "next_to_optional_button" else "open_usage_access_button",
                secondaryActionLabel = if (granted) null else "Verify Usage Access",
                onSecondaryAction = if (granted) null else {
                    {
                        haptics?.triggerClick()
                        onRefreshPermissions()
                    }
                },
                secondaryActionTestTag = if (granted) null else "verify_usage_access_button",
                onOpenDetails = { onOpenPermissionDetails(PermissionId.USAGE_ACCESS) },
                highlightedBorder = !granted,
                modifier = Modifier.testTag("onboarding_step_usage")
            )
        }

        OnboardingStep.OPTIONAL_SETUP -> {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_step_optional"),
                cornerRadius = 28.dp
            ) {
                OxamStatusBadge(text = "STEP 3 • OPTIONAL", isAccent = false)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Boost Timer Reliability",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MavlyDeepSlate
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "These optional settings improve countdown alerts and prevent aggressive battery savers from pausing your focus timer. You can skip them safely.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MavlyCoolGray
                )
                Spacer(modifier = Modifier.height(14.dp))

                if (notifDiag != null && notifDiag.isApplicableOnDevice) {
                    val notifGranted = notifDiag.status == PermissionStatus.GRANTED
                    PermissionCard(
                        title = notifDiag.id.title,
                        shortDescription = notifDiag.detail,
                        whyNeeded = notifDiag.whyNeeded,
                        icon = Icons.Rounded.NotificationsActive,
                        flowState = notifDiag.flowState,
                        instructions = notifDiag.stepInstructions,
                        primaryActionLabel = if (notifGranted) null else {
                            if (notifDiag.status == PermissionStatus.DENIED) "Open Notification Settings" else "Allow Notifications"
                        },
                        onPrimaryAction = if (notifGranted) null else onTriggerNotificationAction,
                        onOpenDetails = { onOpenPermissionDetails(PermissionId.NOTIFICATIONS) }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (batteryDiag != null) {
                    val batteryGranted = batteryDiag.status == PermissionStatus.GRANTED
                    PermissionCard(
                        title = batteryDiag.id.title,
                        shortDescription = batteryDiag.detail,
                        whyNeeded = batteryDiag.whyNeeded,
                        icon = Icons.Rounded.BatteryChargingFull,
                        flowState = batteryDiag.flowState,
                        instructions = batteryDiag.stepInstructions,
                        primaryActionLabel = if (batteryGranted) null else "Configure Battery",
                        onPrimaryAction = if (batteryGranted) null else onOpenBatteryOptimization,
                        onOpenDetails = { onOpenPermissionDetails(PermissionId.BATTERY_OPTIMIZATION) }
                    )
                }

                if (snapshot.oemGuidance.autostartSupported) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OxamSecondaryButton(
                        text = "Open ${snapshot.oemGuidance.family.displayName} Startup Settings",
                        onClick = onOpenOemBackgroundSettings
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                OxamPrimaryButton(
                    text = "Continue to Engine Check",
                    onClick = { onSelectStep(OnboardingStep.VERIFY_ENGINE) },
                    modifier = Modifier.testTag("continue_to_verify_engine_button")
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        haptics?.triggerClick()
                        onSkipOptionalSetup()
                    },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("skip_optional_setup_button")
                ) {
                    Text("Skip optional setup", color = MavlyCoolGray)
                }
            }
        }

        OnboardingStep.VERIFY_ENGINE, OnboardingStep.COMPLETE -> {
            val accEnabled = uiState.isAccessibilityGranted
            val serviceBound = uiState.readinessReport.checks
                .firstOrNull { it.id == "accessibility_engine" }?.passed == true
            val usageGranted = uiState.isUsageAccessGranted

            if (accEnabled && !serviceBound) {
                AccessibilityServiceRecoveryCard(
                    onVerifyConnection = {
                        haptics?.triggerClick()
                        onRefreshPermissions()
                    },
                    onOpenAccessibility = {
                        haptics?.triggerClick()
                        onOpenAccessibility()
                    }
                )
            }

            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_step_verify"),
                cornerRadius = 28.dp
            ) {
                OxamStatusBadge(
                    text = if (accEnabled && serviceBound) "ENGINE READY" else "VERIFYING ENGINE",
                    isAccent = !(accEnabled && serviceBound)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (accEnabled && serviceBound) "Oxam Shield Is Armed" else "Final Protection Check",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MavlyDeepSlate
                )
                Spacer(modifier = Modifier.height(10.dp))
                SetupSummaryRow("Accessibility Permission", accEnabled, required = true)
                Spacer(modifier = Modifier.height(8.dp))
                SetupSummaryRow("Accessibility Service Bound", serviceBound, required = true)
                Spacer(modifier = Modifier.height(8.dp))
                SetupSummaryRow("Usage Access Telemetry", usageGranted, required = false)

                if (!accEnabled) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OxamSecondaryButton(
                        text = "Enable Accessibility Protection",
                        onClick = { onSelectStep(OnboardingStep.ACCESSIBILITY) }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                OxamPrimaryButton(
                    text = if (accEnabled && serviceBound) "Enter Oxam Dashboard" else "Verify & Enter Dashboard",
                    onClick = onContinueToApp,
                    modifier = Modifier.testTag("complete_onboarding_button")
                )
            }
        }
    }
}

@Composable
private fun ModeToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MavlyPianoBlack else MavlyPureWhite,
        border = BorderStroke(1.dp, if (selected) MavlyPianoBlack else MavlySoftBorder)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MavlyPureWhite else MavlyDeepSlate,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupSummaryRow(
    title: String,
    passed: Boolean,
    required: Boolean
) {
    val fontScale = LocalDensity.current.fontScale
    val statusColor = if (passed) MavlyDeepSlate else if (required) MavlySignatureRed else MavlyCoolGray
    val statusText = if (passed) "Ready" else if (required) "Required" else "Optional"

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackVertically = maxWidth < 300.dp || fontScale >= 1.35f
        if (stackVertically) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MavlyDeepSlate
                    )
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MavlyDeepSlate
                    )
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AccessibilityServiceRecoveryCard(
    onVerifyConnection: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    ClayCard(
        containerColor = MavlyPureWhite,
        borderColor = MavlySignatureRedBorder,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("accessibility_service_recovery_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SyncProblem,
                contentDescription = "Service disconnected",
                tint = MavlySignatureRed,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = "SERVICE RECOVERY • PERMISSION GRANTED",
                style = MaterialTheme.typography.labelSmall,
                color = MavlySignatureRed,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Accessibility Protection is already enabled in Settings, but Android has not finished binding OxamAccessibilityService yet. Tap Verify Connection below, or toggle Oxam OFF and ON once in Accessibility Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MavlyDeepSlate
        )
        Spacer(modifier = Modifier.height(12.dp))
        OxamPrimaryButton(
            text = "Verify Connection",
            onClick = onVerifyConnection,
            modifier = Modifier.testTag("service_recovery_verify_button")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OxamSecondaryButton(
            text = "Open Accessibility Settings",
            onClick = onOpenAccessibility,
            modifier = Modifier.testTag("service_recovery_open_settings_button")
        )
    }
}

@Composable
private fun RestrictedSettingsRecoveryCard(
    onOpenAppInfo: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onDismissRecovery: () -> Unit,
    modifier: Modifier = Modifier
) {
    ClayCard(
        containerColor = MavlySignatureRedTint,
        borderColor = MavlySignatureRedBorder,
        modifier = modifier
            .fillMaxWidth()
            .testTag("restricted_settings_recovery_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Restricted Settings",
                tint = MavlySignatureRed,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "RESTRICTED SETTINGS RECOVERY",
                style = MaterialTheme.typography.labelSmall,
                color = MavlySignatureRed,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Allow Restricted Settings in App Info",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MavlyDeepSlate
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Android is temporarily blocking the Accessibility switch until you authorize Restricted Settings in App Info:\n" +
                "1. Tap Open App Info below.\n" +
                "2. Tap the 3-dot menu (⋮) in the top-right corner.\n" +
                "3. Select \"Allow restricted settings\" and verify with your device lock.\n" +
                "4. Return here and open Accessibility Settings to turn Oxam ON.",
            style = MaterialTheme.typography.bodySmall,
            color = MavlyDeepSlate
        )
        Spacer(modifier = Modifier.height(12.dp))
        OxamPrimaryButton(
            text = "1. Open App Info",
            onClick = onOpenAppInfo,
            modifier = Modifier.testTag("restricted_open_app_info_button")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OxamSecondaryButton(
            text = "2. Open Accessibility Settings",
            onClick = onOpenAccessibility,
            modifier = Modifier.testTag("restricted_continue_accessibility_button")
        )
        Spacer(modifier = Modifier.height(4.dp))
        TextButton(
            onClick = onDismissRecovery,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("dismiss_restricted_recovery_button")
        ) {
            Text(
                text = "Switch wasn't blocked? Return to standard setup",
                style = MaterialTheme.typography.labelMedium,
                color = MavlyCoolGray
            )
        }
    }
}

@Composable
private fun OemGuidanceCard(
    uiState: OxamUiState,
    onOpenOemSettings: () -> Unit
) {
    ClayCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "OEM BACKGROUND COMPATIBILITY (${uiState.permissionSnapshot.oemGuidance.family.displayName})",
            style = MaterialTheme.typography.labelSmall,
            color = MavlyCoolGray
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = uiState.permissionSnapshot.oemGuidance.securityAppRestrictionNote,
            style = MaterialTheme.typography.bodySmall,
            color = MavlyDeepSlate
        )
        if (uiState.permissionSnapshot.oemGuidance.manualSteps.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            uiState.permissionSnapshot.oemGuidance.manualSteps.forEach { step ->
                Text(
                    text = "• $step",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
        }
        if (uiState.permissionSnapshot.oemGuidance.autostartSupported) {
            Spacer(modifier = Modifier.height(10.dp))
            OxamSecondaryButton(
                text = "Open Device Background Settings",
                onClick = onOpenOemSettings
            )
        }
    }
}

private fun permissionIcon(id: PermissionId): ImageVector {
    return when (id) {
        PermissionId.ACCESSIBILITY -> Icons.Rounded.AccessibilityNew
        PermissionId.USAGE_ACCESS -> Icons.Rounded.QueryStats
        PermissionId.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
        PermissionId.BATTERY_OPTIMIZATION -> Icons.Rounded.BatteryChargingFull
        PermissionId.OVERLAY -> Icons.Rounded.Layers
        PermissionId.DEVICE_ADMIN -> Icons.Rounded.AdminPanelSettings
    }
}
