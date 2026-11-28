package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.OxamUiState
import com.example.model.ProtectionDurationConfig
import com.example.session.ProtectionSessionState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayProtectionToggle
import com.example.ui.components.OxamStatusPill
import com.example.ui.components.formatSecondsToHhMmSs
import com.example.ui.components.formatSecondsToMmSs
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardScreen(
    uiState: OxamUiState,
    onRefreshPermissions: () -> Unit,
    onToggleProtection: () -> Unit,
    onResetTimer: () -> Unit,
    onSelectDurationMinutes: (Int) -> String? = { null },
    onNavigateToMyApps: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onOpenPermissionsSetup: () -> Unit = {},
    onOpenAppInfoForRestrictedSettings: () -> Unit = {},
    onRunRecoveryCheck: () -> Unit = {},
    onConfirmEmergencyUnlock: () -> Unit = {},
    onConfirmEndSessionViaPolicy: () -> Unit = {},
    onDismissEmergencySheet: () -> Unit = {},
    onRelockImmediately: () -> Unit = {},
    onStartFocusMode: (Int) -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedbackManager.current

    var showCustomDurationDialog by remember { mutableStateOf(false) }
    var durationError by remember { mutableStateOf<String?>(null) }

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
    val isCompleted = uiState.sessionState == ProtectionSessionState.COMPLETED
    val isSessionLocked = uiState.isProtectionActive || uiState.sessionSnapshot.isLiveSession
    val isPresetSelected = uiState.selectedDurationMinutes in ProtectionDurationConfig.PRESET_MINUTES

    val honestStateBadge = when {
        uiState.isProtectionActive -> "ON"
        isPreparing -> "PREPARING"
        isRecovering -> "RECOVERING"
        isDegraded -> "DEGRADED"
        isCompleted -> "COMPLETED"
        else -> "OFF"
    }

    val badgeAccent = when {
        uiState.isProtectionActive || isDegraded || isRecovering || isPreparing -> MavlySignatureRed
        isCompleted -> MavlyPianoBlack
        else -> MavlyCoolGray
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Minimal Header: Oxam Logo on Left, Minimal Settings Icon on Right
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                                painter = painterResource(id = R.drawable.oxam),
                                contentDescription = stringResource(id = R.string.cd_oxam_logo),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(29.dp)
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
                        onNavigateToSettings()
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
        }

        // Hero Headline & Bodyguard Status Subtitle
        item {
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
                        isCompleted -> "Protection session completed."
                        else -> stringResource(id = R.string.focus_subtitle_off)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (uiState.isProtectionActive || isDegraded || isRecovering) {
                        MavlySignatureRed
                    } else {
                        MavlyCoolGray
                    },
                    fontWeight = if (uiState.isProtectionActive || isDegraded) {
                        FontWeight.SemiBold
                    } else {
                        FontWeight.Normal
                    },
                    modifier = Modifier.testTag("focus_state_subtitle")
                )
            }
        }

        // Inline Warning Banner for permissions / degraded state / validation
        item {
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
                            TextButton(
                                onClick = {
                                    haptics.triggerClick()
                                    when {
                                        isDegraded || isRecovering -> onRunRecoveryCheck()
                                        uiState.activeShieldCount == 0 -> onNavigateToMyApps()
                                        else -> onOpenPermissionsSetup()
                                    }
                                }
                            ) {
                                Text(
                                    text = when {
                                        isDegraded || isRecovering -> "Recover"
                                        uiState.activeShieldCount == 0 -> "Apps"
                                        else -> "Fix"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MavlySignatureRed,
                                    fontWeight = FontWeight.Bold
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
        }

        // Temporary Unlock Active Banner
        if (uiState.temporaryUnlockActive && uiState.temporaryUnlockSecondsLeft > 0) {
            item {
                ClayCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("temp_unlock_active_banner"),
                    cornerRadius = 24.dp,
                    borderColor = MavlySignatureRedBorder
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Temporary Unlock Active",
                                style = MaterialTheme.typography.titleSmall,
                                color = MavlySignatureRed,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Auto-relocks in ${formatSecondsToMmSs(uiState.temporaryUnlockSecondsLeft)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyCoolGray
                            )
                        }
                        TextButton(
                            onClick = {
                                haptics.triggerClick()
                                onRelockImmediately()
                            },
                            modifier = Modifier.testTag("relock_now_button")
                        ) {
                            Text(
                                text = "Relock Now",
                                style = MaterialTheme.typography.labelLarge,
                                color = MavlyPianoBlack,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Focus Mode Strict Lock Banner
        if (uiState.isOverrideLocked) {
            item {
                ClayCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("focus_mode_lock_banner"),
                    cornerRadius = 24.dp,
                    borderColor = MavlySignatureRedBorder
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MavlySignatureRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Strict Focus Lock Active",
                                style = MaterialTheme.typography.titleSmall,
                                color = MavlyDeepSlate,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatSecondsToHhMmSs(uiState.focusModeSecondsRemaining),
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = MavlySignatureRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { uiState.focusModeProgressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = MavlySignatureRed,
                            trackColor = MavlyGhostWhite
                        )
                        Text(
                            text = "Overrides are locked until this Focus Lock timer finishes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyCoolGray
                        )
                    }
                }
            }
        }

        // Protection Card: Honest Status, Countdown Timer, Selected Duration, Protected Apps Count & Toggle
        item {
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
                        .padding(horizontal = 22.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OxamStatusPill(
                            label = honestStateBadge,
                            accentColor = badgeAccent,
                            showDot = uiState.isProtectionActive || isDegraded || isRecovering || isPreparing,
                            modifier = Modifier.testTag("protection_status_badge")
                        )

                        Surface(
                            shape = CircleShape,
                            color = MavlyGhostWhite,
                            border = BorderStroke(1.dp, MavlySoftBorder),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    haptics.triggerClick()
                                    onNavigateToMyApps()
                                }
                                .testTag("home_protected_apps_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Apps,
                                    contentDescription = null,
                                    tint = if (uiState.activeShieldCount > 0) MavlyPianoBlack else MavlySignatureRed,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${uiState.activeShieldCount} protected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.activeShieldCount > 0) MavlyDeepSlate else MavlySignatureRed,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MavlyCoolGray,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = formatSecondsToHhMmSs(uiState.displayCountdownSeconds),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = QuicksandFontFamily,
                            fontSize = 50.sp,
                            lineHeight = 56.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (uiState.isProtectionActive) MavlyDeepSlate else MavlyCoolGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("protection_countdown_timer")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Duration: ${ProtectionDurationConfig.formatDurationLabel(uiState.selectedDurationMinutes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MavlyDeepSlate,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("selected_duration_label")
                        )
                        if (uiState.elapsedProtectionSeconds > 0) {
                            Text(
                                text = "• Elapsed ${formatSecondsToHhMmSs(uiState.elapsedProtectionSeconds)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MavlyCoolGray,
                                modifier = Modifier.testTag("protection_elapsed_timer")
                            )
                        }
                    }

                    ClayProtectionToggle(
                        isActive = uiState.isProtectionActive,
                        onToggle = {
                            haptics.triggerToggle()
                            onToggleProtection()
                        },
                        modifier = Modifier.testTag("protection_toggle_button")
                    )

                    if (!uiState.isProtectionActive &&
                        !uiState.sessionSnapshot.isLiveSession &&
                        (uiState.elapsedProtectionSeconds > 0 || isCompleted)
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
        }

        // Timer Duration Selector: 15m, 30m, 1h, 2h, 4h + Custom Modal
        item {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("duration_selector_card"),
                cornerRadius = 28.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = MavlyPianoBlack,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Protection Duration",
                                style = MaterialTheme.typography.titleMedium,
                                color = MavlyDeepSlate
                            )
                        }
                        if (isSessionLocked) {
                            Text(
                                text = "Locked while active",
                                style = MaterialTheme.typography.labelSmall,
                                color = MavlySignatureRed
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProtectionDurationConfig.PRESET_MINUTES.forEach { minutes ->
                            val selected = uiState.selectedDurationMinutes == minutes
                            val label = when (minutes) {
                                15 -> "15m"
                                30 -> "30m"
                                60 -> "1h"
                                120 -> "2h"
                                240 -> "4h"
                                else -> "${minutes}m"
                            }
                            DurationOptionChip(
                                label = label,
                                selected = selected,
                                enabled = !isSessionLocked,
                                onClick = {
                                    haptics.triggerStepTick()
                                    durationError = onSelectDurationMinutes(minutes)
                                },
                                modifier = Modifier.testTag("duration_chip_$minutes")
                            )
                        }

                        val customLabel = if (!isPresetSelected) {
                            "Custom (${ProtectionDurationConfig.formatDurationLabel(uiState.selectedDurationMinutes)})"
                        } else {
                            "Custom"
                        }
                        DurationOptionChip(
                            label = customLabel,
                            selected = !isPresetSelected,
                            enabled = !isSessionLocked,
                            onClick = {
                                haptics.triggerClick()
                                showCustomDurationDialog = true
                            },
                            modifier = Modifier.testTag("duration_chip_custom")
                        )
                    }

                    if (!durationError.isNullOrBlank()) {
                        Text(
                            text = durationError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlySignatureRed
                        )
                    }
                }
            }
        }

        // Strict Focus Lock Quick Action Card
        if (!uiState.isOverrideLocked) {
            item {
                ClayCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("focus_mode_card"),
                    cornerRadius = 26.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Unbreakable Focus Lock",
                                style = MaterialTheme.typography.titleSmall,
                                color = MavlyDeepSlate,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Lock overrides until the ${ProtectionDurationConfig.formatDurationLabel(uiState.selectedDurationMinutes)} timer ends.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyCoolGray
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Surface(
                            shape = CircleShape,
                            color = MavlyPianoBlack,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = uiState.activeShieldCount > 0) {
                                    haptics.triggerClick()
                                    onStartFocusMode(uiState.selectedDurationMinutes.coerceIn(5, 240))
                                }
                                .testTag("start_focus_mode_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MavlyPureWhite,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Lock",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MavlyPureWhite,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showCustomDurationDialog) {
        CustomDurationDialog(
            initialMinutes = uiState.selectedDurationMinutes,
            onDismiss = { showCustomDurationDialog = false },
            onConfirm = { totalMinutes ->
                val err = onSelectDurationMinutes(totalMinutes)
                if (err == null) {
                    durationError = null
                    showCustomDurationDialog = false
                } else {
                    durationError = err
                }
            }
        )
    }

    if (uiState.showEmergencySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissEmergencySheet,
            sheetState = sheetState,
            containerColor = MavlyGhostWhite,
            contentColor = MavlyDeepSlate,
            dragHandle = null
        ) {
            EmergencyUnlockPolicySheet(
                uiState = uiState,
                onConfirmTempUnlock = onConfirmEmergencyUnlock,
                onConfirmEndSession = onConfirmEndSessionViaPolicy,
                onDismiss = onDismissEmergencySheet
            )
        }
    }
}

@Composable
private fun DurationOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = when {
            selected -> MavlyPianoBlack
            else -> MavlyGhostWhite
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MavlyPianoBlack else MavlySoftBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MavlySignatureRed)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = when {
                    selected -> MavlyPureWhite
                    enabled -> MavlyDeepSlate
                    else -> MavlyCoolGray
                },
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CustomDurationDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val defaultHours = (initialMinutes / 60).coerceAtLeast(0)
    val defaultMins = (initialMinutes % 60).coerceAtLeast(0)

    var hoursText by remember { mutableStateOf(if (defaultHours > 0) defaultHours.toString() else "0") }
    var minsText by remember { mutableStateOf(defaultMins.toString()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MavlyPureWhite,
        titleContentColor = MavlyDeepSlate,
        textContentColor = MavlyCoolGray,
        title = {
            Text(
                text = "Custom Duration",
                style = MaterialTheme.typography.titleLarge,
                color = MavlyDeepSlate
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Set any focus duration from 1 minute up to 12 hours.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = {
                            hoursText = it.filter { ch -> ch.isDigit() }.take(2)
                            validationError = null
                        },
                        label = { Text("Hours") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MavlyPianoBlack,
                            unfocusedBorderColor = MavlySoftBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_hours_input")
                    )
                    OutlinedTextField(
                        value = minsText,
                        onValueChange = {
                            minsText = it.filter { ch -> ch.isDigit() }.take(3)
                            validationError = null
                        },
                        label = { Text("Minutes") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MavlyPianoBlack,
                            unfocusedBorderColor = MavlySoftBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_minutes_input")
                    )
                }
                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlySignatureRed,
                        modifier = Modifier.testTag("custom_duration_error")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val h = hoursText.toIntOrNull()
                    val m = minsText.toIntOrNull()
                    if (h == null || m == null || h < 0 || m < 0) {
                        validationError = "Enter valid non-negative numbers."
                        return@TextButton
                    }
                    val total = h * 60 + m
                    when {
                        total < ProtectionDurationConfig.MIN_CUSTOM_MINUTES -> {
                            validationError = "Duration must be at least 1 minute."
                        }
                        total > ProtectionDurationConfig.MAX_CUSTOM_MINUTES -> {
                            validationError = "Maximum allowed duration is 12 hours (720 min)."
                        }
                        else -> onConfirm(total)
                    }
                },
                modifier = Modifier.testTag("custom_duration_confirm_button")
            ) {
                Text(
                    text = "Apply",
                    color = MavlyPianoBlack,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MavlyCoolGray)
            }
        }
    )
}

@Composable
private fun EmergencyUnlockPolicySheet(
    uiState: OxamUiState,
    onConfirmTempUnlock: () -> Unit,
    onConfirmEndSession: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    val readyToConfirm = uiState.emergencyCooldownSeconds <= 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(24.dp)
            .testTag("emergency_policy_sheet"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MavlySignatureRedTint)
                    .border(1.dp, MavlySignatureRedBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = MavlySignatureRed,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column {
                Text(
                    text = "Pause or End Protection",
                    style = MaterialTheme.typography.titleLarge,
                    color = MavlyDeepSlate
                )
                Text(
                    text = "Emergency unlocks left today: ${uiState.unlocksRemaining} of ${uiState.dailyUnlockQuota}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
        }

        ClayCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (readyToConfirm) {
                        "Cooldown complete. Choose whether to pause for 5 minutes or end the active session."
                    } else {
                        "Intentional cooldown: ${uiState.emergencyCooldownSeconds}s before unlocking"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MavlyDeepSlate
                )
                HorizontalDivider(color = MavlySoftBorder)
                Text(
                    text = "Using an emergency override counts toward your daily allowance unless you keep protection running.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
        }

        ClayButton(
            onClick = {
                haptics.triggerClick()
                onConfirmTempUnlock()
            },
            enabled = readyToConfirm,
            isPrimary = true,
            modifier = Modifier.testTag("confirm_emergency_unlock_button")
        ) {
            Text(
                text = if (readyToConfirm) {
                    "5-Min Temporary Unlock"
                } else {
                    "Wait ${uiState.emergencyCooldownSeconds}s..."
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (readyToConfirm) MavlyPureWhite else MavlyCoolGray,
                fontWeight = FontWeight.Bold
            )
        }

        ClayButton(
            onClick = {
                haptics.triggerAlert()
                onConfirmEndSession()
            },
            enabled = readyToConfirm,
            isPrimary = false,
            modifier = Modifier.testTag("confirm_end_session_button")
        ) {
            Text(
                text = "End Protection Session",
                style = MaterialTheme.typography.labelLarge,
                color = if (readyToConfirm) MavlySignatureRed else MavlyCoolGray,
                fontWeight = FontWeight.Bold
            )
        }

        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .testTag("dismiss_emergency_sheet_button")
        ) {
            Text(
                text = "Keep Protection Active",
                style = MaterialTheme.typography.labelLarge,
                color = MavlyDeepSlate
            )
        }
    }
}
