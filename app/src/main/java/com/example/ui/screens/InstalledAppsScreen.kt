package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.model.AppDiscoveryState
import com.example.model.OxamUiState
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamPrimaryButton
import com.example.ui.components.OxamSecondaryButton
import com.example.ui.components.OxamStatusBadge
import com.example.ui.components.RealAppIcon
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySoftBorder

@Composable
fun InstalledAppsScreen(
    uiState: OxamUiState,
    onRefreshApps: () -> Unit,
    onTogglePackage: (String) -> Unit,
    onClearSelection: () -> Unit,
    onConfirmAdd: () -> Unit,
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    var searchQuery by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(uiState.appDiscoveryState) {
        if (uiState.appDiscoveryState == AppDiscoveryState.IDLE) {
            onRefreshApps()
        }
    }

    BackHandler(onBack = onBack)

    val filtered = remember(uiState.installedApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            uiState.installedApps
        } else {
            uiState.installedApps.filter {
                it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
    }
    val selectedCount = uiState.selectedDiscoveryPackages.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to My Apps",
                            tint = MavlyDeepSlate
                        )
                    }
                    Column {
                        Text(
                            text = "Select Apps",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MavlyDeepSlate
                        )
                        Text(
                            text = if (selectedCount > 0) "$selectedCount selected" else "Choose installed apps to block",
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyCoolGray
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectedCount > 0) {
                        TextButton(onClick = onClearSelection) {
                            Text("Clear", color = MavlyDeepSlate)
                        }
                    }
                    IconButton(onClick = onRefreshApps) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh installed apps",
                            tint = MavlyDeepSlate
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = MavlyCoolGray)
                },
                placeholder = { Text("Search installed applications...") },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            when (uiState.appDiscoveryState) {
                AppDiscoveryState.LOADING -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MavlyPianoBlack)
                    }
                }
                AppDiscoveryState.ERROR -> {
                    ClayCard(modifier = Modifier.align(Alignment.Center)) {
                        Text(
                            text = "Unable to Discover Apps",
                            style = MaterialTheme.typography.titleMedium,
                            color = MavlyDeepSlate
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiState.appDiscoveryError ?: "Package discovery failed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyCoolGray
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OxamSecondaryButton(text = "Retry", onClick = onRefreshApps)
                    }
                }
                AppDiscoveryState.EMPTY -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No discoverable launchable apps found on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MavlyCoolGray
                        )
                    }
                }
                else -> {
                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No installed apps match \"$searchQuery\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MavlyCoolGray
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.packageName }) { candidate ->
                                val isChecked = candidate.packageName in uiState.selectedDiscoveryPackages
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !candidate.alreadyAdded && candidate.isSelectable) {
                                            haptics?.triggerAppSelection(!isChecked)
                                            onTogglePackage(candidate.packageName)
                                        },
                                    shape = RoundedCornerShape(22.dp),
                                    color = MavlyPureWhite,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isChecked) MavlyPianoBlack else MavlySoftBorder
                                    ),
                                    shadowElevation = 3.dp
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        RealAppIcon(
                                            packageName = candidate.packageName,
                                            appName = candidate.appName,
                                            size = 42.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = candidate.appName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MavlyDeepSlate
                                            )
                                            Text(
                                                text = candidate.categoryLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MavlyCoolGray
                                            )
                                        }
                                        if (candidate.alreadyAdded) {
                                            OxamStatusBadge(text = "Added", isAccent = false)
                                        } else {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = {
                                                    haptics?.triggerAppSelection(!isChecked)
                                                    onTogglePackage(candidate.packageName)
                                                },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = MavlyPianoBlack,
                                                    checkmarkColor = MavlyPureWhite
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(12.dp)) }
                        }
                    }
                }
            }
        }

        // Sticky bottom confirmation bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MavlyPureWhite,
            border = BorderStroke(1.dp, MavlySoftBorder),
            shadowElevation = 10.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                OxamPrimaryButton(
                    text = if (selectedCount > 0) {
                        "Add Selected Apps ($selectedCount)"
                    } else {
                        "Add Selected Apps"
                    },
                    onClick = {
                        haptics?.triggerConfirm()
                        onConfirmAdd()
                    },
                    enabled = selectedCount > 0
                )
            }
        }
    }
}
