package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.InstalledAppCandidate
import com.example.model.OxamMainTab
import com.example.model.OxamUiState
import com.example.ui.components.OxamBottomNavBar
import com.example.ui.components.OxamNavigationRail
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlySoftBorder

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun OxamMainShell(
    uiState: OxamUiState,
    initialTab: OxamMainTab = OxamMainTab.HOME,
    onRefreshPermissions: () -> Unit,
    onToggleProtection: () -> Unit,
    onResetTimer: () -> Unit,
    onSelectDurationMinutes: (Int) -> String?,
    onOpenPermissionsSetup: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit,
    onOpenOemBackgroundSettings: () -> Unit,
    buildDeviceAdminIntent: () -> Intent,
    onRunRecoveryCheck: () -> Unit,
    onConfirmEmergencyUnlock: () -> Unit,
    onConfirmEndSessionViaPolicy: () -> Unit,
    onDismissEmergencySheet: () -> Unit,
    onRelockImmediately: () -> Unit,
    onStartFocusMode: (Int) -> Unit,
    onLoadInstalledApps: () -> Unit,
    onAddSelectedInstalledApps: (List<InstalledAppCandidate>) -> Unit,
    onToggleAppBlock: (String) -> Unit,
    onRemoveProtectedApp: (String) -> Unit,
    onClearMyAppsFeedback: () -> Unit,
    onSetLimitAlertsEnabled: (Boolean) -> Unit,
    onSetStrictLockActive: (Boolean) -> Unit,
    onRequestEmergencyUnlock: () -> Unit,
    onSignOut: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    var showInstalledAppsPicker by rememberSaveable { mutableStateOf(false) }

    // Sub-screen back navigation first, then return non-Home tabs cleanly to Home
    BackHandler(enabled = showInstalledAppsPicker || selectedTab != OxamMainTab.HOME) {
        if (showInstalledAppsPicker) {
            showInstalledAppsPicker = false
        } else if (selectedTab != OxamMainTab.HOME) {
            selectedTab = OxamMainTab.HOME
        }
    }

    if (showInstalledAppsPicker) {
        InstalledAppsScreen(
            discoveryState = uiState.appDiscoveryState,
            onLoadInstalledApps = onLoadInstalledApps,
            onConfirmSelection = { candidates ->
                onAddSelectedInstalledApps(candidates)
                showInstalledAppsPicker = false
            },
            onNavigateBack = {
                showInstalledAppsPicker = false
            }
        )
        return
    }

    val selectTab: (OxamMainTab) -> Unit = { tab ->
        if (selectedTab != tab) {
            haptics.triggerStepTick()
            selectedTab = tab
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite)
            .testTag("oxam_main_shell")
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        if (useNavigationRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                OxamNavigationRail(
                    selectedTab = selectedTab,
                    onSelectTab = selectTab
                )
                VerticalDivider(color = MavlySoftBorder, thickness = 1.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                    ) {
                        MainTabContent(
                            selectedTab = selectedTab,
                            uiState = uiState,
                            onSelectTab = selectTab,
                            onOpenAddApps = { showInstalledAppsPicker = true },
                            onRefreshPermissions = onRefreshPermissions,
                            onToggleProtection = onToggleProtection,
                            onResetTimer = onResetTimer,
                            onSelectDurationMinutes = onSelectDurationMinutes,
                            onOpenPermissionsSetup = onOpenPermissionsSetup,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                            onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                            onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                            onOpenAppInfoForRestrictedSettings = onOpenAppInfoForRestrictedSettings,
                            onOpenOemBackgroundSettings = onOpenOemBackgroundSettings,
                            buildDeviceAdminIntent = buildDeviceAdminIntent,
                            onRunRecoveryCheck = onRunRecoveryCheck,
                            onConfirmEmergencyUnlock = onConfirmEmergencyUnlock,
                            onConfirmEndSessionViaPolicy = onConfirmEndSessionViaPolicy,
                            onDismissEmergencySheet = onDismissEmergencySheet,
                            onRelockImmediately = onRelockImmediately,
                            onStartFocusMode = onStartFocusMode,
                            onToggleAppBlock = onToggleAppBlock,
                            onRemoveProtectedApp = onRemoveProtectedApp,
                            onClearMyAppsFeedback = onClearMyAppsFeedback,
                            onSetLimitAlertsEnabled = onSetLimitAlertsEnabled,
                            onSetStrictLockActive = onSetStrictLockActive,
                            onRequestEmergencyUnlock = onRequestEmergencyUnlock,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 560.dp)
                    ) {
                        MainTabContent(
                            selectedTab = selectedTab,
                            uiState = uiState,
                            onSelectTab = selectTab,
                            onOpenAddApps = { showInstalledAppsPicker = true },
                            onRefreshPermissions = onRefreshPermissions,
                            onToggleProtection = onToggleProtection,
                            onResetTimer = onResetTimer,
                            onSelectDurationMinutes = onSelectDurationMinutes,
                            onOpenPermissionsSetup = onOpenPermissionsSetup,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                            onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                            onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                            onOpenAppInfoForRestrictedSettings = onOpenAppInfoForRestrictedSettings,
                            onOpenOemBackgroundSettings = onOpenOemBackgroundSettings,
                            buildDeviceAdminIntent = buildDeviceAdminIntent,
                            onRunRecoveryCheck = onRunRecoveryCheck,
                            onConfirmEmergencyUnlock = onConfirmEmergencyUnlock,
                            onConfirmEndSessionViaPolicy = onConfirmEndSessionViaPolicy,
                            onDismissEmergencySheet = onDismissEmergencySheet,
                            onRelockImmediately = onRelockImmediately,
                            onStartFocusMode = onStartFocusMode,
                            onToggleAppBlock = onToggleAppBlock,
                            onRemoveProtectedApp = onRemoveProtectedApp,
                            onClearMyAppsFeedback = onClearMyAppsFeedback,
                            onSetLimitAlertsEnabled = onSetLimitAlertsEnabled,
                            onSetStrictLockActive = onSetStrictLockActive,
                            onRequestEmergencyUnlock = onRequestEmergencyUnlock,
                            onSignOut = onSignOut
                        )
                    }
                }
                OxamBottomNavBar(
                    selectedTab = selectedTab,
                    onSelectTab = selectTab
                )
            }
        }
    }
}

@Composable
private fun MainTabContent(
    selectedTab: OxamMainTab,
    uiState: OxamUiState,
    onSelectTab: (OxamMainTab) -> Unit,
    onOpenAddApps: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onToggleProtection: () -> Unit,
    onResetTimer: () -> Unit,
    onSelectDurationMinutes: (Int) -> String?,
    onOpenPermissionsSetup: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit,
    onOpenOemBackgroundSettings: () -> Unit,
    buildDeviceAdminIntent: () -> Intent,
    onRunRecoveryCheck: () -> Unit,
    onConfirmEmergencyUnlock: () -> Unit,
    onConfirmEndSessionViaPolicy: () -> Unit,
    onDismissEmergencySheet: () -> Unit,
    onRelockImmediately: () -> Unit,
    onStartFocusMode: (Int) -> Unit,
    onToggleAppBlock: (String) -> Unit,
    onRemoveProtectedApp: (String) -> Unit,
    onClearMyAppsFeedback: () -> Unit,
    onSetLimitAlertsEnabled: (Boolean) -> Unit,
    onSetStrictLockActive: (Boolean) -> Unit,
    onRequestEmergencyUnlock: () -> Unit,
    onSignOut: () -> Unit
) {
    when (selectedTab) {
        OxamMainTab.HOME -> {
            HomeDashboardScreen(
                uiState = uiState,
                onRefreshPermissions = onRefreshPermissions,
                onToggleProtection = onToggleProtection,
                onResetTimer = onResetTimer,
                onSelectDurationMinutes = onSelectDurationMinutes,
                onNavigateToMyApps = { onSelectTab(OxamMainTab.MY_APPS) },
                onNavigateToSettings = { onSelectTab(OxamMainTab.SETTINGS) },
                onOpenPermissionsSetup = onOpenPermissionsSetup,
                onOpenAppInfoForRestrictedSettings = onOpenAppInfoForRestrictedSettings,
                onRunRecoveryCheck = onRunRecoveryCheck,
                onConfirmEmergencyUnlock = onConfirmEmergencyUnlock,
                onConfirmEndSessionViaPolicy = onConfirmEndSessionViaPolicy,
                onDismissEmergencySheet = onDismissEmergencySheet,
                onRelockImmediately = onRelockImmediately,
                onStartFocusMode = onStartFocusMode
            )
        }
        OxamMainTab.MY_APPS -> {
            MyAppsScreen(
                uiState = uiState,
                onOpenAddApps = onOpenAddApps,
                onToggleAppBlock = onToggleAppBlock,
                onRemoveApp = onRemoveProtectedApp,
                onDismissFeedback = onClearMyAppsFeedback
            )
        }
        OxamMainTab.ACTIVITY -> {
            ActivityScreen(uiState = uiState)
        }
        OxamMainTab.SETTINGS -> {
            SettingsScreen(
                uiState = uiState,
                onRefreshPermissions = onRefreshPermissions,
                onOpenPermissionsSetup = onOpenPermissionsSetup,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                onOpenAppInfoForRestrictedSettings = onOpenAppInfoForRestrictedSettings,
                onOpenOemBackgroundSettings = onOpenOemBackgroundSettings,
                buildDeviceAdminIntent = buildDeviceAdminIntent,
                onSetLimitAlertsEnabled = onSetLimitAlertsEnabled,
                onSetStrictLockActive = onSetStrictLockActive,
                onRequestEmergencyUnlock = onRequestEmergencyUnlock,
                onRunRecoveryCheck = onRunRecoveryCheck,
                onSignOut = onSignOut
            )
        }
    }
}
