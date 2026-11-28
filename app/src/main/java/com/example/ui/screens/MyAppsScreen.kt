package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppProtectionStatus
import com.example.model.BlockedApp
import com.example.model.OxamUiState
import com.example.ui.components.AppPackageIcon
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamStatusPill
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

@Composable
fun MyAppsScreen(
    uiState: OxamUiState,
    onOpenAddApps: () -> Unit,
    onToggleAppBlock: (String) -> Unit,
    onRemoveApp: (String) -> Unit,
    onDismissFeedback: () -> Unit = {}
) {
    val haptics = LocalHapticFeedbackManager.current
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val filteredApps = remember(uiState.apps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) {
            uiState.apps
        } else {
            uiState.apps.filter { app ->
                app.name.lowercase().contains(q) ||
                    app.category.lowercase().contains(q) ||
                    app.packageNames.any { it.lowercase().contains(q) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(id = R.string.my_apps_headline),
                            style = MaterialTheme.typography.displayMedium,
                            color = MavlyDeepSlate
                        )
                        OxamStatusPill(
                            label = "${uiState.activeShieldCount} PROTECTED",
                            accentColor = if (uiState.isProtectionActive && uiState.activeShieldCount > 0) {
                                MavlySignatureRed
                            } else {
                                MavlyDeepSlate
                            },
                            showDot = uiState.isProtectionActive && uiState.activeShieldCount > 0
                        )
                    }
                    Text(
                        text = stringResource(id = R.string.my_apps_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MavlyCoolGray
                    )
                }
            }

            item {
                ClayButton(
                    onClick = {
                        haptics.triggerClick()
                        onOpenAddApps()
                    },
                    isPrimary = true,
                    containerColor = MavlyPianoBlack,
                    contentColor = MavlyPureWhite,
                    cornerRadius = 22.dp,
                    minHeight = 56.dp,
                    modifier = Modifier.testTag("add_apps_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MavlyPureWhite,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(id = R.string.btn_add_apps),
                        style = MaterialTheme.typography.labelLarge,
                        color = MavlyPureWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                AnimatedVisibility(visible = !uiState.myAppsFeedbackMessage.isNullOrBlank()) {
                    ClayCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("my_apps_feedback_banner"),
                        cornerRadius = 20.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MavlySignatureRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = uiState.myAppsFeedbackMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyDeepSlate,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissFeedback) {
                                Text(
                                    text = "OK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MavlyPianoBlack
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("my_apps_search_input"),
                    placeholder = {
                        Text(
                            text = "Search protected apps...",
                            color = MavlyCoolGray
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MavlyCoolGray
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = MavlyCoolGray
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MavlyPureWhite,
                        unfocusedContainerColor = MavlyPureWhite,
                        focusedBorderColor = MavlyPianoBlack,
                        unfocusedBorderColor = MavlySoftBorder,
                        focusedTextColor = MavlyDeepSlate,
                        unfocusedTextColor = MavlyDeepSlate
                    )
                )
            }

            if (filteredApps.isEmpty()) {
                item {
                    ClayCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("my_apps_empty_state"),
                        cornerRadius = 26.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(MavlyGhostWhite)
                                    .border(1.dp, MavlySoftBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Apps,
                                    contentDescription = null,
                                    tint = MavlyDeepSlate,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = if (uiState.apps.isEmpty()) {
                                    "No protected apps yet"
                                } else {
                                    "No apps match \"$searchQuery\""
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MavlyDeepSlate
                            )
                            Text(
                                text = if (uiState.apps.isEmpty()) {
                                    "Tap + Add Apps above to select distracting apps installed on your phone."
                                } else {
                                    "Try clearing your search query or add another app."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MavlyCoolGray
                            )
                        }
                    }
                }
            } else {
                items(filteredApps, key = { it.id }) { app ->
                    ProtectedAppCard(
                        app = app,
                        status = app.resolveProtectionStatus(
                            isSessionActive = uiState.isProtectionActive,
                            sessionState = uiState.sessionState,
                            isServiceOperational = uiState.isServiceOperational
                        ),
                        onToggle = {
                            haptics.triggerToggle()
                            onToggleAppBlock(app.id)
                        },
                        onRemove = {
                            haptics.triggerClick()
                            onRemoveApp(app.id)
                        }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ProtectedAppCard(
    app: BlockedApp,
    status: AppProtectionStatus,
    onToggle: () -> Unit,
    onRemove: () -> Unit
) {
    ClayCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("protected_app_card_${app.id}"),
        cornerRadius = 24.dp,
        borderColor = if (status == AppProtectionStatus.PROTECTED) MavlySignatureRedBorder else MavlySoftBorder
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppPackageIcon(
                packageName = app.primaryPackageName,
                appName = app.name,
                size = 46.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = app.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MavlyDeepSlate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MavlyGhostWhite,
                        border = BorderStroke(1.dp, MavlySoftBorder)
                    ) {
                        Text(
                            text = app.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MavlyCoolGray,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when (status) {
                            AppProtectionStatus.PROTECTED -> MavlySignatureRedTint
                            AppProtectionStatus.DEGRADED,
                            AppProtectionStatus.UNAVAILABLE -> MavlySignatureRedTint
                            else -> MavlyGhostWhite
                        },
                        border = BorderStroke(
                            1.dp,
                            if (status == AppProtectionStatus.PROTECTED || status == AppProtectionStatus.DEGRADED) {
                                MavlySignatureRedBorder
                            } else {
                                MavlySoftBorder
                            }
                        )
                    ) {
                        Text(
                            text = status.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (status == AppProtectionStatus.PROTECTED || status == AppProtectionStatus.DEGRADED) {
                                MavlySignatureRed
                            } else {
                                MavlyCoolGray
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = app.blockedTargetLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("remove_app_${app.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove ${app.name}",
                    tint = MavlyCoolGray,
                    modifier = Modifier.size(20.dp)
                )
            }

            Switch(
                checked = app.isBlocked,
                onCheckedChange = { onToggle() },
                enabled = app.isInstalledOnDevice,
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
}
