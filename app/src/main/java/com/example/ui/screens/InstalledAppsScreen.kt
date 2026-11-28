package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppDiscoveryState
import com.example.model.InstalledAppCandidate
import com.example.ui.components.AppPackageIcon
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamScreenFrame
import com.example.ui.components.OxamTopBar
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
fun InstalledAppsScreen(
    discoveryState: AppDiscoveryState,
    onLoadInstalledApps: () -> Unit,
    onConfirmSelection: (List<InstalledAppCandidate>) -> Unit,
    onNavigateBack: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedPackages by rememberSaveable { mutableStateOf(listOf<String>()) }

    BackHandler(onBack = onNavigateBack)

    LaunchedEffect(Unit) {
        if (discoveryState.candidates.isEmpty() && !discoveryState.isLoading && discoveryState.errorMessage == null) {
            onLoadInstalledApps()
        }
    }

    val selectedSet = remember(selectedPackages) { selectedPackages.toSet() }
    val filteredCandidates = remember(discoveryState.candidates, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) {
            discoveryState.candidates
        } else {
            discoveryState.candidates.filter { candidate ->
                candidate.appName.lowercase().contains(q) ||
                    candidate.category.lowercase().contains(q)
            }
        }
    }

    OxamScreenFrame {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            OxamTopBar(
                title = "Select Apps",
                navigationIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                navigationContentDescription = stringResource(id = R.string.cd_back),
                onNavigationClick = onNavigateBack,
                trailing = {
                    IconButton(
                        onClick = {
                            haptics.triggerClick()
                            onLoadInstalledApps()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("refresh_installed_apps_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh installed apps",
                            tint = MavlyDeepSlate
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("installed_apps_search"),
                    placeholder = {
                        Text(
                            text = "Search installed apps...",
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

                if (!discoveryState.limitedVisibilityNotice.isNullOrBlank()) {
                    Text(
                        text = discoveryState.limitedVisibilityNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                }

                when {
                    discoveryState.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = MavlyPianoBlack)
                                Text(
                                    text = "Inspecting installed apps...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MavlyCoolGray
                                )
                            }
                        }
                    }

                    !discoveryState.errorMessage.isNullOrBlank() -> {
                        ClayCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("installed_apps_error_card"),
                            cornerRadius = 24.dp,
                            containerColor = MavlySignatureRedTint,
                            borderColor = MavlySignatureRedBorder
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = MavlySignatureRed
                                    )
                                    Text(
                                        text = "App Discovery Failed",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MavlyDeepSlate
                                    )
                                }
                                Text(
                                    text = discoveryState.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MavlyCoolGray
                                )
                                TextButton(onClick = onLoadInstalledApps) {
                                    Text(
                                        text = "Retry",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MavlySignatureRed
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    filteredCandidates.isEmpty() -> {
                        ClayCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("installed_apps_empty_card"),
                            cornerRadius = 24.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (discoveryState.candidates.isEmpty()) {
                                        "No installed apps found"
                                    } else {
                                        "No matching apps"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MavlyDeepSlate
                                )
                                Text(
                                    text = if (discoveryState.candidates.isEmpty()) {
                                        "Android returned zero visible launcher apps for selection."
                                    } else {
                                        "No installed app matched \"$searchQuery\"."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MavlyCoolGray
                                )
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("installed_apps_list"),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredCandidates, key = { it.packageName }) { candidate ->
                                val isChecked = candidate.packageName in selectedSet
                                val canToggle = candidate.isSupported && !candidate.alreadyAdded
                                InstalledAppRow(
                                    candidate = candidate,
                                    isSelected = isChecked,
                                    onToggle = {
                                        if (!canToggle) return@InstalledAppRow
                                        haptics.triggerStepTick()
                                        selectedPackages = if (isChecked) {
                                            selectedPackages.filterNot { it == candidate.packageName }
                                        } else {
                                            (selectedPackages + candidate.packageName).distinct()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Sticky Bottom Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MavlyPureWhite,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = MavlySoftBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedSet.isEmpty()) {
                                    "None selected"
                                } else {
                                    "${selectedSet.size} selected"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MavlyDeepSlate,
                                modifier = Modifier.testTag("selected_apps_count_label")
                            )
                            Text(
                                text = "Tap apps to multi-select",
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyCoolGray
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        ClayButton(
                            onClick = {
                                haptics.triggerConfirm()
                                val chosen = discoveryState.candidates.filter {
                                    it.packageName in selectedSet && !it.alreadyAdded && it.isSupported
                                }
                                onConfirmSelection(chosen)
                            },
                            enabled = selectedSet.isNotEmpty(),
                            isPrimary = true,
                            containerColor = MavlyPianoBlack,
                            contentColor = MavlyPureWhite,
                            cornerRadius = 20.dp,
                            minHeight = 52.dp,
                            modifier = Modifier
                                .width(200.dp)
                                .testTag("add_selected_apps_button")
                        ) {
                            Text(
                                text = stringResource(id = R.string.btn_add_selected_apps),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selectedSet.isNotEmpty()) MavlyPureWhite else MavlyCoolGray,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledAppRow(
    candidate: InstalledAppCandidate,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    val canSelect = candidate.isSupported && !candidate.alreadyAdded
    ClayCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("candidate_app_${candidate.packageName}"),
        cornerRadius = 22.dp,
        containerColor = when {
            isSelected -> MavlyPureWhite
            !canSelect -> MavlyGhostWhite
            else -> MavlyPureWhite
        },
        borderColor = if (isSelected) MavlyPianoBlack else MavlySoftBorder,
        onClick = if (canSelect) onToggle else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppPackageIcon(
                packageName = candidate.packageName,
                appName = candidate.appName,
                size = 44.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = candidate.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (canSelect) MavlyDeepSlate else MavlyCoolGray,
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
                            text = candidate.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MavlyCoolGray,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (candidate.alreadyAdded) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MavlySignatureRedTint,
                            border = BorderStroke(1.dp, MavlySignatureRedBorder)
                        ) {
                            Text(
                                text = "Added",
                                style = MaterialTheme.typography.labelSmall,
                                color = MavlySignatureRed,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (!candidate.isSupported) {
                        Text(
                            text = candidate.unsupportedReason ?: "Unsupported",
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlySignatureRed,
                            maxLines = 1
                        )
                    }
                }
            }

            Checkbox(
                checked = isSelected || candidate.alreadyAdded,
                onCheckedChange = if (canSelect) { _ -> onToggle() } else null,
                enabled = canSelect,
                modifier = Modifier.testTag("checkbox_${candidate.packageName}"),
                colors = CheckboxDefaults.colors(
                    checkedColor = MavlyPianoBlack,
                    checkmarkColor = MavlyPureWhite,
                    uncheckedColor = MavlyCoolGray,
                    disabledCheckedColor = MavlySoftBorder,
                    disabledUncheckedColor = MavlySoftBorder
                )
            )
        }
    }
}
