package com.example.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.OxamMainTab
import com.example.model.OxamUiState
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.haptics.LocalReducedMotion
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySoftBorder
import com.example.viewmodel.OxamViewModel

@Composable
fun OxamMainShell(
    uiState: OxamUiState,
    viewModel: OxamViewModel,
    onNavigateToPermissions: (com.example.permission.OnboardingStep?) -> Unit,
    onLaunchDeviceAdmin: () -> Unit
) {
    val context = LocalContext.current
    val tabBackStack = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { saved ->
                if (saved.isEmpty()) mutableStateListOf(OxamMainTab.HOME.name)
                else saved.toMutableStateList()
            }
        )
    ) {
        mutableStateListOf(OxamMainTab.HOME.name)
    }
    val currentTab = tabBackStack.lastOrNull()?.let {
        runCatching { OxamMainTab.valueOf(it) }.getOrNull()
    } ?: OxamMainTab.HOME

    var showInstalledAppsPicker by rememberSaveable { mutableStateOf(false) }
    var showClockStudio by rememberSaveable { mutableStateOf(false) }
    var lastBackPressMillis by remember { mutableLongStateOf(0L) }

    fun navigateToTab(tab: OxamMainTab) {
        if (currentTab != tab) {
            tabBackStack.add(tab.name)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = !showClockStudio && !showInstalledAppsPicker) {
        if (tabBackStack.size > 1) {
            tabBackStack.removeAt(tabBackStack.lastIndex)
        } else {
            val now = System.currentTimeMillis()
            if (now - lastBackPressMillis < 2000L) {
                (context as? Activity)?.finish()
            } else {
                lastBackPressMillis = now
                Toast.makeText(context, "Press back again to exit Oxam", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showClockStudio) {
        ClockStudioScreen(
            savedClockStyle = uiState.selectedClockStyle,
            onSaveClock = { style ->
                viewModel.saveSelectedClockStyle(style)
                showClockStudio = false
            },
            onBack = { showClockStudio = false }
        )
        return
    }

    if (showInstalledAppsPicker) {
        InstalledAppsScreen(
            uiState = uiState,
            onRefreshApps = { viewModel.loadInstalledApps() },
            onTogglePackage = { viewModel.toggleDiscoveryPackage(it) },
            onClearSelection = { viewModel.clearDiscoverySelection() },
            onConfirmAdd = {
                if (viewModel.confirmAddSelectedApps()) {
                    showInstalledAppsPicker = false
                }
            },
            onBack = {
                showInstalledAppsPicker = false
            }
        )
        return
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite),
        containerColor = MavlyGhostWhite,
        bottomBar = {
            OxamBottomNavBar(
                selectedTab = currentTab,
                onSelectTab = { navigateToTab(it) }
            )
        }
    ) { innerPadding ->
        val reducedMotion = LocalReducedMotion.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            Crossfade(
                targetState = currentTab,
                animationSpec = if (reducedMotion) snap() else tween(160),
                label = "tabCrossfade"
            ) { tab ->
                when (tab) {
                    OxamMainTab.HOME -> HomeDashboardScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onNavigateToPermissions = onNavigateToPermissions,
                        onOpenMyApps = { navigateToTab(OxamMainTab.MY_APPS) },
                        onOpenClockStudio = { showClockStudio = true }
                    )
                    OxamMainTab.MY_APPS -> MyAppsScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenInstalledApps = {
                            viewModel.loadInstalledApps()
                            showInstalledAppsPicker = true
                        }
                    )
                    OxamMainTab.ACTIVITY -> ActivityScreen(
                        uiState = uiState,
                        viewModel = viewModel
                    )
                    OxamMainTab.SETTINGS -> SettingsScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenPermissions = { onNavigateToPermissions(null) },
                        onLaunchDeviceAdmin = onLaunchDeviceAdmin
                    )
                }
            }
        }
    }
}

@Composable
private fun OxamBottomNavBar(
    selectedTab: OxamMainTab,
    onSelectTab: (OxamMainTab) -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(26.dp),
        color = MavlyPureWhite,
        border = BorderStroke(1.dp, MavlySoftBorder),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OxamMainTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val icon: ImageVector = when (tab) {
                    OxamMainTab.HOME -> Icons.Rounded.Home
                    OxamMainTab.MY_APPS -> Icons.Rounded.Apps
                    OxamMainTab.ACTIVITY -> Icons.Rounded.BarChart
                    OxamMainTab.SETTINGS -> Icons.Rounded.Settings
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bottom_nav_tab_${tab.name.lowercase()}")
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            haptics?.triggerClick()
                            onSelectTab(tab)
                        },
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) MavlyGhostWhite else MavlyPureWhite,
                    border = if (isSelected) BorderStroke(1.dp, MavlySoftBorder) else null
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(22.dp),
                                tint = if (isSelected) MavlyPianoBlack else MavlyCoolGray
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MavlySignatureRed)
                                )
                            }
                        }
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) MavlyDeepSlate else MavlyCoolGray,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
