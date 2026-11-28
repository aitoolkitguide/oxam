package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppProtectionStatus
import com.example.model.OxamUiState
import com.example.model.ProtectedApp
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamPrimaryButton
import com.example.ui.components.OxamStatusBadge
import com.example.ui.components.RealAppIcon
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.viewmodel.OxamViewModel

@Composable
fun MyAppsScreen(
    uiState: OxamUiState,
    viewModel: OxamViewModel,
    onOpenInstalledApps: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    var appPendingRemoval by remember { mutableStateOf<ProtectedApp?>(null) }

    BackHandler(enabled = appPendingRemoval != null) {
        appPendingRemoval = null
    }

    val filteredApps = remember(uiState.protectedApps, uiState.myAppsSearchQuery) {
        val q = uiState.myAppsSearchQuery.trim().lowercase()
        if (q.isEmpty()) {
            uiState.protectedApps
        } else {
            uiState.protectedApps.filter {
                it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
    }
    val sessionOngoing = uiState.activeSession.isActiveOrOngoing

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.my_apps_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MavlyDeepSlate
            )
            Text(
                text = "${uiState.selectedAppsCount} selected of ${uiState.protectedApps.size} saved applications",
                style = MaterialTheme.typography.bodySmall,
                color = MavlyCoolGray
            )
        }

        OxamPrimaryButton(
            text = "+ Add Apps",
            onClick = onOpenInstalledApps,
            icon = Icons.Rounded.Add
        )

        OutlinedTextField(
            value = uiState.myAppsSearchQuery,
            onValueChange = { viewModel.updateMyAppsSearchQuery(it) },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = MavlyCoolGray)
            },
            placeholder = { Text("Search your protected apps...") },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (!uiState.statusMessage.isNullOrBlank()) {
            ClayCard(
                containerColor = MavlySignatureRedTint,
                borderColor = MavlySignatureRedBorder,
                onClick = { viewModel.clearStatusMessage() }
            ) {
                Text(
                    text = uiState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyDeepSlate
                )
            }
        }

        if (filteredApps.isEmpty()) {
            ClayCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (uiState.protectedApps.isEmpty()) {
                        "No applications selected yet"
                    } else {
                        "No matching applications"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MavlyDeepSlate
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (uiState.protectedApps.isEmpty()) {
                        "Tap \"+ Add Apps\" above to choose installed apps on your device that Oxam should block during focus sessions."
                    } else {
                        "Try a different search query."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    ProtectedAppRowCard(
                        app = app,
                        canRemove = !sessionOngoing,
                        canToggle = !(sessionOngoing && uiState.activeSession.strictModeEnabled),
                        onToggleSelected = {
                            haptics?.triggerAppSelection(!app.selectedStatus)
                            viewModel.toggleAppSelected(app.packageName)
                        },
                        onRemove = {
                            haptics?.triggerClick()
                            appPendingRemoval = app
                        }
                    )
                }
            }
        }
    }

    if (appPendingRemoval != null) {
        val targetApp = appPendingRemoval!!
        AlertDialog(
            onDismissRequest = { appPendingRemoval = null },
            title = {
                Text(
                    text = "Remove ${targetApp.appName}?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MavlyDeepSlate
                )
            },
            text = {
                Text(
                    text = "Oxam will no longer block ${targetApp.appName} during active focus sessions. You can re-add it at any time from Add Apps.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MavlyCoolGray
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics?.triggerRemoveApp()
                        val pkg = targetApp.packageName
                        appPendingRemoval = null
                        viewModel.removeProtectedApp(pkg)
                    },
                    modifier = Modifier.testTag("confirm_remove_app_button")
                ) {
                    Text(
                        text = "Remove",
                        color = MavlySignatureRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics?.triggerClick()
                        appPendingRemoval = null
                    },
                    modifier = Modifier.testTag("cancel_remove_app_button")
                ) {
                    Text(
                        text = "Cancel",
                        color = MavlyDeepSlate,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            shape = RoundedCornerShape(24.dp),
            containerColor = MavlyPureWhite,
            modifier = Modifier.testTag("remove_app_confirmation_dialog")
        )
    }
}

@Composable
private fun ProtectedAppRowCard(
    app: ProtectedApp,
    canRemove: Boolean,
    canToggle: Boolean,
    onToggleSelected: () -> Unit,
    onRemove: () -> Unit
) {
    ClayCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RealAppIcon(packageName = app.packageName, appName = app.appName, size = 44.dp)

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MavlyDeepSlate
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = app.category,
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                    OxamStatusBadge(
                        text = app.protectionStatus.badgeText,
                        isAccent = app.protectionStatus == AppProtectionStatus.ACTIVE_PROTECTED ||
                            app.protectionStatus == AppProtectionStatus.DEGRADED
                    )
                }
            }

            IconButton(
                onClick = onRemove,
                enabled = canRemove
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove ${app.appName}",
                    tint = if (canRemove) MavlySignatureRed else MavlyCoolGray.copy(alpha = 0.4f)
                )
            }

            Switch(
                checked = app.selectedStatus,
                onCheckedChange = { onToggleSelected() },
                enabled = canToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MavlyPureWhite,
                    checkedTrackColor = MavlySignatureRed
                )
            )
        }
    }
}
