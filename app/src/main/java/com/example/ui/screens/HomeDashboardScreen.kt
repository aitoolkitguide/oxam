package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.clock.ClockRenderMode
import com.example.clock.toClockTimerState
import com.example.model.OxamUiState
import com.example.model.ServiceStatus
import com.example.model.formatDurationLabel
import com.example.permission.OnboardingStep
import com.example.session.ReadinessTargetAction
import com.example.session.RecoveryOption
import com.example.session.RecoveryResult
import com.example.session.SessionLifecycleState
import com.example.ui.clocks.OxamClockDisplay
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamOfficialLogo
import com.example.ui.components.OxamPrimaryButton
import com.example.ui.components.OxamSecondaryButton
import com.example.ui.components.OxamStatusBadge
import com.example.ui.components.RealAppIcon
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyInsetHighlight
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder
import com.example.viewmodel.OxamViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardScreen(
    uiState: OxamUiState,
    viewModel: OxamViewModel,
    onNavigateToPermissions: (OnboardingStep?) -> Unit,
    onOpenMyApps: () -> Unit,
    onOpenClockStudio: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    var showCustomDurationDialog by remember { mutableStateOf(false) }

    val session = uiState.activeSession
    val isOngoing = session.isActiveOrOngoing
    val isVerifiedActive = session.sessionStatus == SessionLifecycleState.ACTIVE &&
        uiState.serviceState.serviceStatus == ServiceStatus.CONNECTED
    val displayedStateLabel = when (session.sessionStatus) {
        SessionLifecycleState.ACTIVE -> if (isVerifiedActive) "ACTIVE" else "DEGRADED"
        else -> session.sessionStatus.name
    }
    val clockTimerState = uiState.toClockTimerState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Luxury Header: Official Oxam Logo + Wordmark on Left, Clock Studio Menu Button on Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MavlyPureWhite,
                        border = BorderStroke(1.dp, MavlyInsetHighlight),
                        shadowElevation = 6.dp
                    ) {
                        OxamOfficialLogo(
                            size = 34.dp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MavlyDeepSlate,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyCoolGray
                        )
                    }
                }

                ClockStudioEntryButton(
                    onClick = {
                        haptics?.triggerClick()
                        onOpenClockStudio()
                    }
                )
            }

            // Hero Typography Section
            Column(
                modifier = Modifier.padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_headline),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 26.sp,
                        lineHeight = 32.sp
                    ),
                    color = MavlyDeepSlate,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.home_supporting),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MavlyCoolGray
                )
            }

            // High-Priority Permission Revocation Notice
            if (uiState.hasRevokedPermissions) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("revoked_permission_banner"),
                    shape = RoundedCornerShape(22.dp),
                    color = MavlySignatureRedTint,
                    border = BorderStroke(1.dp, MavlySignatureRedBorder),
                    shadowElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MavlySignatureRed,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Permission Revoked",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MavlyDeepSlate
                                )
                                Text(
                                    text = "${uiState.revokedPermissionTitles.joinToString(", ")} was disabled outside Oxam. Re-enable to resume app protection.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MavlyCoolGray
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OxamPrimaryButton(
                                text = "Re-enable",
                                onClick = {
                                    haptics?.triggerClick()
                                    onNavigateToPermissions(OnboardingStep.ACCESSIBILITY)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            OxamSecondaryButton(
                                text = "Verify State",
                                onClick = {
                                    haptics?.triggerClick()
                                    viewModel.refreshPermissions()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Protection Readiness Check Banner (Pre-activation prerequisites with direct recovery)
            val readiness = uiState.readinessReport
            if (!isOngoing && !readiness.isReadyToActivate && !uiState.hasRevokedPermissions) {
                val blocker = readiness.primaryBlocker
                ClayCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protection_readiness_card"),
                    cornerRadius = 24.dp,
                    containerColor = MavlyPureWhite,
                    borderColor = MavlySignatureRedBorder,
                    elevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OxamStatusBadge(text = "SETUP NEEDED BEFORE ACTIVATION", isAccent = true)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = blocker?.title ?: "Complete Protection Setup",
                        style = MaterialTheme.typography.titleMedium,
                        color = MavlyDeepSlate
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = readiness.summaryMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                    if (blocker?.targetAction != null && blocker.recoveryLabel != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OxamSecondaryButton(
                            text = blocker.recoveryLabel,
                            onClick = {
                                when (blocker.targetAction) {
                                    ReadinessTargetAction.OPEN_ACCESSIBILITY ->
                                        onNavigateToPermissions(OnboardingStep.ACCESSIBILITY)
                                    ReadinessTargetAction.OPEN_RESTRICTED_SETTINGS ->
                                        onNavigateToPermissions(OnboardingStep.ACCESSIBILITY_RESTRICTED)
                                    ReadinessTargetAction.OPEN_USAGE_ACCESS ->
                                        onNavigateToPermissions(OnboardingStep.USAGE_ACCESS)
                                    ReadinessTargetAction.OPEN_MY_APPS -> onOpenMyApps()
                                    ReadinessTargetAction.OPEN_NOTIFICATIONS ->
                                        onNavigateToPermissions(OnboardingStep.OPTIONAL_SETUP)
                                    ReadinessTargetAction.OPEN_PERMISSIONS_SETUP ->
                                        onNavigateToPermissions(null)
                                }
                            },
                            modifier = Modifier.testTag("readiness_recovery_button")
                        )
                    }
                }
            }

            // Status / Save Confirmation Pill
            if (!uiState.statusMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { viewModel.clearStatusMessage() },
                    shape = RoundedCornerShape(18.dp),
                    color = MavlyPureWhite,
                    border = BorderStroke(1.dp, MavlySoftBorder),
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MavlyDeepSlate,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = uiState.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyDeepSlate
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            tint = MavlyCoolGray,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Session Completed Confirmation
            if (uiState.completedSessionBanner != null) {
                val completed = uiState.completedSessionBanner
                ClayCard(
                    cornerRadius = 24.dp,
                    containerColor = MavlyPureWhite,
                    borderColor = MavlySoftBorder,
                    elevation = 5.dp
                ) {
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
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MavlySignatureRed
                            )
                            Column {
                                Text(
                                    text = "Focus Session Completed",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MavlyDeepSlate
                                )
                                Text(
                                    text = "${completed.durationMinutes}m guarding ${completed.selectedPackagesCount} apps • Recorded in Activity",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MavlyCoolGray
                                )
                            }
                        }
                        IconButton(onClick = { viewModel.dismissCompletedBanner() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = MavlyCoolGray)
                        }
                    }
                }
            }

            // Activation Failure / Degraded Service Banner
            if (!uiState.activationFailureMessage.isNullOrBlank() || session.sessionStatus == SessionLifecycleState.DEGRADED) {
                val failureText = uiState.activationFailureMessage ?: session.failureReason
                    ?: "Protection service is unavailable."
                val remediationText = uiState.activationRemediation
                    ?: "Verify Accessibility Service is enabled and running."

                ClayCard(
                    cornerRadius = 24.dp,
                    containerColor = MavlySignatureRedTint,
                    borderColor = MavlySignatureRedBorder,
                    elevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MavlySignatureRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (session.sessionStatus == SessionLifecycleState.DEGRADED) {
                                    "Protection Degraded"
                                } else {
                                    "Protection Not Activated"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MavlyDeepSlate
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "$failureText $remediationText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyCoolGray
                            )
                        }
                        if (uiState.activationFailureMessage != null) {
                            IconButton(onClick = { viewModel.dismissActivationFailure() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = MavlyCoolGray)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (uiState.activationNeedsRestrictedSettings) {
                        OxamSecondaryButton(
                            text = "Open App Info (Restricted Settings)",
                            onClick = { viewModel.openRestrictedSettings() }
                        )
                    } else if (uiState.activationNeedsAccessibility || session.sessionStatus == SessionLifecycleState.DEGRADED) {
                        OxamSecondaryButton(
                            text = "Open Permission Setup",
                            onClick = { onNavigateToPermissions(OnboardingStep.ACCESSIBILITY) }
                        )
                    } else {
                        OxamSecondaryButton(
                            text = "Select Apps in My Apps",
                            onClick = onOpenMyApps
                        )
                    }
                }
            }

            // Primary Protection Card — Refined Claymorphism & Dominant Selected Clock
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_protection_card"),
                cornerRadius = 32.dp,
                borderColor = if (isVerifiedActive || session.sessionStatus == SessionLifecycleState.DEGRADED) {
                    MavlySignatureRedBorder
                } else {
                    MavlySoftBorder
                },
                elevation = if (isVerifiedActive) 12.dp else 9.dp,
                contentPadding = 22.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OxamStatusBadge(
                        text = if (isOngoing) "PROTECTION ON • $displayedStateLabel" else "PROTECTION OFF • $displayedStateLabel",
                        isAccent = isVerifiedActive || session.sessionStatus == SessionLifecycleState.DEGRADED
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics?.triggerClick()
                                    onOpenClockStudio()
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = MavlyGhostWhite,
                            border = BorderStroke(1.dp, MavlySoftBorder)
                        ) {
                            Text(
                                text = uiState.selectedClockStyle.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MavlyDeepSlate,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isVerifiedActive) MavlySignatureRedTint else MavlyGhostWhite,
                            border = BorderStroke(
                                1.dp,
                                if (isVerifiedActive) MavlySignatureRedBorder else MavlySoftBorder
                            )
                        ) {
                            Icon(
                                imageVector = if (session.strictModeEnabled || uiState.strictModePreferred) {
                                    Icons.Rounded.Lock
                                } else {
                                    Icons.Rounded.Shield
                                },
                                contentDescription = if (session.strictModeEnabled || uiState.strictModePreferred) {
                                    "Strict Mode Lock"
                                } else {
                                    "Protection Shield"
                                },
                                tint = if (isVerifiedActive) MavlySignatureRed else MavlyDeepSlate,
                                modifier = Modifier
                                    .padding(7.dp)
                                    .size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Dominant Selected Clock Timer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OxamClockDisplay(
                        style = uiState.selectedClockStyle,
                        timerState = clockTimerState,
                        renderMode = ClockRenderMode.HERO
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Concise Telemetry Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${formatDurationLabel(uiState.durationConfig.selectedMinutes)}  •  " +
                            "${uiState.selectedAppsCount} app${if (uiState.selectedAppsCount == 1) "" else "s"}  •  " +
                            "Engine: ${uiState.serviceState.serviceStatus.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(thickness = 1.dp, color = MavlySoftBorder)
                Spacer(modifier = Modifier.height(16.dp))

                if (!isOngoing) {
                    Text(
                        text = "SESSION DURATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlyCoolGray
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.durationConfig.presets.forEach { preset ->
                            val isSelected = !uiState.durationConfig.isCustomDuration &&
                                preset == uiState.durationConfig.selectedMinutes
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        haptics?.triggerStepTick()
                                        viewModel.selectPresetDuration(preset)
                                    },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) MavlyPianoBlack else MavlyGhostWhite,
                                border = BorderStroke(1.dp, if (isSelected) MavlyPianoBlack else MavlySoftBorder)
                            ) {
                                Text(
                                    text = when (preset) {
                                        15 -> "15m"
                                        30 -> "30m"
                                        60 -> "1h"
                                        120 -> "2h"
                                        240 -> "4h"
                                        else -> "${preset}m"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) MavlyPureWhite else MavlyDeepSlate,
                                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    haptics?.triggerClick()
                                    viewModel.clearCustomDurationError()
                                    showCustomDurationDialog = true
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = if (uiState.durationConfig.isCustomDuration) MavlyPianoBlack else MavlyGhostWhite,
                            border = BorderStroke(
                                1.dp,
                                if (uiState.durationConfig.isCustomDuration) MavlyPianoBlack else MavlySoftBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = if (uiState.durationConfig.isCustomDuration) MavlyPureWhite else MavlyDeepSlate,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (uiState.durationConfig.isCustomDuration) {
                                        formatDurationLabel(uiState.durationConfig.selectedMinutes)
                                    } else {
                                        "Custom"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (uiState.durationConfig.isCustomDuration) MavlyPureWhite else MavlyDeepSlate
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Clean Inline Strict Mode Control (avoids heavy nested cards)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = "Strict Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = MavlyDeepSlate
                        )
                        Text(
                            text = "Requires cooldown or commitment phrase to end early.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyCoolGray
                        )
                    }
                    Switch(
                        checked = if (isOngoing) session.strictModeEnabled else uiState.strictModePreferred,
                        onCheckedChange = {
                            haptics?.triggerToggle(it)
                            viewModel.toggleStrictModePreferred(it)
                        },
                        enabled = !isOngoing,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MavlyPureWhite,
                            checkedTrackColor = MavlySignatureRed
                        )
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                OxamPrimaryButton(
                    text = when {
                        session.sessionStatus == SessionLifecycleState.PREPARING -> "Verifying Engine..."
                        isOngoing && session.strictModeEnabled && session.sessionStatus != SessionLifecycleState.DEGRADED ->
                            "Request Early Unlock"
                        isOngoing -> "End Protection"
                        else -> "Activate Protection"
                    },
                    onClick = {
                        haptics?.triggerProtectionToggle(!isOngoing)
                        if (isOngoing) {
                            viewModel.stopProtection()
                        } else {
                            viewModel.activateProtection()
                        }
                    },
                    enabled = session.sessionStatus != SessionLifecycleState.PREPARING,
                    icon = if (isOngoing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    modifier = Modifier.testTag("primary_protection_button")
                )
            }

            // Protected Apps Preview Card (no duplicate Add Apps CTA on Home)
            ClayCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 28.dp,
                elevation = 7.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PROTECTED APPS (${uiState.selectedAppsCount} SELECTED)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MavlyCoolGray
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isVerifiedActive) {
                                "${uiState.activelyProtectedCount} actively guarded"
                            } else {
                                "Apps ready for next session"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MavlyDeepSlate
                        )
                    }

                    TextButton(onClick = onOpenMyApps) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("My Apps", color = MavlyDeepSlate, fontWeight = FontWeight.Bold)
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Open My Apps",
                                tint = MavlyDeepSlate,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val previewApps = uiState.protectedApps.filter { it.selectedStatus }.take(4)
                if (previewApps.isEmpty()) {
                    Text(
                        text = "No apps selected yet. Open My Apps to choose installed applications.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                } else {
                    Column {
                        previewApps.forEachIndexed { index, app ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    thickness = 1.dp,
                                    color = MavlySoftBorder
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                RealAppIcon(packageName = app.packageName, appName = app.appName, size = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MavlyDeepSlate
                                    )
                                    Text(
                                        text = app.category,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MavlyCoolGray
                                    )
                                }
                                OxamStatusBadge(
                                    text = app.protectionStatus.badgeText,
                                    isAccent = app.protectionStatus.name == "ACTIVE_PROTECTED"
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }

    if (showCustomDurationDialog) {
        CustomDurationDialog(
            initialHours = uiState.durationConfig.customHours,
            initialMinutes = uiState.durationConfig.customMinutes,
            validationError = uiState.durationConfig.customValidationError,
            onApply = { hrs, mins ->
                if (viewModel.applyCustomDuration(hrs, mins)) {
                    haptics?.triggerConfirm()
                    showCustomDurationDialog = false
                } else {
                    haptics?.triggerAlert()
                }
            },
            onDismiss = {
                viewModel.clearCustomDurationError()
                showCustomDurationDialog = false
            }
        )
    }

    if (uiState.selectedRecoveryOption != null) {
        StrictLockRecoveryDialog(
            uiState = uiState,
            onSelectOption = { viewModel.selectRecoveryOption(it) },
            onStartCooldown = { viewModel.startRecoveryCooldown() },
            onCompleteCooldown = { viewModel.completeRecoveryCooldown() },
            onSubmitChallenge = { viewModel.submitRecoveryChallenge(it) },
            onSubmitEmergency = { viewModel.submitEmergencyCode(it) },
            onDismiss = { viewModel.selectRecoveryOption(null) }
        )
    }
}

@Composable
private fun ClockStudioEntryButton(
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("clock_studio_button")
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Clock Studio" },
        shape = RoundedCornerShape(18.dp),
        color = MavlyPureWhite,
        border = BorderStroke(1.dp, MavlyInsetHighlight),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MavlyDeepSlate,
                    modifier = Modifier.size(20.dp)
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MavlySignatureRed)
                )
            }
            Text(
                text = "Clock Studio",
                style = MaterialTheme.typography.labelLarge,
                color = MavlyDeepSlate
            )
        }
    }
}

@Composable
private fun CustomDurationDialog(
    initialHours: Int,
    initialMinutes: Int,
    validationError: String?,
    onApply: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var hoursText by remember { mutableStateOf(initialHours.toString()) }
    var minutesText by remember { mutableStateOf(initialMinutes.toString()) }

    val hVal = hoursText.trim().toIntOrNull() ?: 0
    val mVal = minutesText.trim().toIntOrNull() ?: 0
    val previewLabel = if (hVal >= 0 && mVal in 0..59 && (hVal * 60 + mVal) > 0) {
        "Session length: ${formatDurationLabel(hVal * 60 + mVal)}"
    } else {
        "Enter hours (0-24) and minutes (0-59)"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MavlyPureWhite,
        title = {
            Text(
                text = "Custom Duration",
                style = MaterialTheme.typography.titleLarge,
                color = MavlyDeepSlate
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = previewLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it.filter { ch -> ch.isDigit() || ch == '-' }.take(3) },
                        label = { Text("Hours") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter { ch -> ch.isDigit() || ch == '-' }.take(3) },
                        label = { Text("Minutes") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlySignatureRed
                    )
                }
            }
        },
        confirmButton = {
            OxamPrimaryButton(
                text = "Apply Duration",
                onClick = { onApply(hoursText, minutesText) }
            )
        },
        dismissButton = {
            OxamSecondaryButton(
                text = "Cancel",
                onClick = onDismiss
            )
        }
    )
}

@Composable
private fun StrictLockRecoveryDialog(
    uiState: OxamUiState,
    onSelectOption: (RecoveryOption) -> Unit,
    onStartCooldown: () -> Unit,
    onCompleteCooldown: () -> Unit,
    onSubmitChallenge: (String) -> Unit,
    onSubmitEmergency: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var typedInput by remember { mutableStateOf("") }
    val selected = uiState.selectedRecoveryOption ?: RecoveryOption.WAIT_COOLDOWN

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MavlyPureWhite,
        title = {
            Text(
                text = "Strict Mode Recovery",
                style = MaterialTheme.typography.titleLarge,
                color = MavlyDeepSlate
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Choose how to end your Strict Mode session intentionally:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RecoveryOption.entries.forEach { option ->
                        val active = option == selected
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectOption(option) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) MavlyPianoBlack else MavlyGhostWhite,
                            border = BorderStroke(1.dp, if (active) MavlyPianoBlack else MavlySoftBorder)
                        ) {
                            Text(
                                text = when (option) {
                                    RecoveryOption.WAIT_COOLDOWN -> "Wait"
                                    RecoveryOption.TYPED_COMMITMENT -> "Commit"
                                    RecoveryOption.EMERGENCY_CODE -> "Code"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MavlyPureWhite else MavlyDeepSlate,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            )
                        }
                    }
                }

                when (selected) {
                    RecoveryOption.WAIT_COOLDOWN -> {
                        Text(selected.description, style = MaterialTheme.typography.bodySmall, color = MavlyDeepSlate)
                        if (uiState.recoveryCooldownRemainingSeconds > 0L) {
                            Text(
                                text = "Cooldown remaining: ${uiState.recoveryCooldownRemainingSeconds}s",
                                style = MaterialTheme.typography.titleSmall,
                                color = MavlySignatureRed
                            )
                        }
                    }
                    RecoveryOption.TYPED_COMMITMENT -> {
                        Text(
                            text = "Type exactly: \"${uiState.recoveryChallengePrompt}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyDeepSlate
                        )
                        OutlinedTextField(
                            value = typedInput,
                            onValueChange = { typedInput = it },
                            singleLine = true,
                            placeholder = { Text("Enter commitment phrase") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    RecoveryOption.EMERGENCY_CODE -> {
                        Text(
                            text = "Enter emergency code (OXAM-UNLOCK):",
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyDeepSlate
                        )
                        OutlinedTextField(
                            value = typedInput,
                            onValueChange = { typedInput = it },
                            singleLine = true,
                            placeholder = { Text("OXAM-UNLOCK") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                val rejected = uiState.lastRecoveryResult as? RecoveryResult.Rejected
                if (rejected != null) {
                    Text(
                        text = rejected.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlySignatureRed
                    )
                }
            }
        },
        confirmButton = {
            OxamPrimaryButton(
                text = when {
                    selected == RecoveryOption.WAIT_COOLDOWN && uiState.activeSession.cooldownUntilMillis == null -> "Start 45s Cooldown"
                    selected == RecoveryOption.WAIT_COOLDOWN -> "Unlock Now"
                    else -> "Confirm Unlock"
                },
                onClick = {
                    when (selected) {
                        RecoveryOption.WAIT_COOLDOWN -> {
                            if (uiState.activeSession.cooldownUntilMillis == null) {
                                onStartCooldown()
                            } else {
                                onCompleteCooldown()
                            }
                        }
                        RecoveryOption.TYPED_COMMITMENT -> onSubmitChallenge(typedInput)
                        RecoveryOption.EMERGENCY_CODE -> onSubmitEmergency(typedInput)
                    }
                }
            )
        },
        dismissButton = {
            OxamSecondaryButton(
                text = "Stay Protected",
                onClick = onDismiss
            )
        }
    )
}
