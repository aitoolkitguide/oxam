package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.clock.ClockRenderMode
import com.example.clock.ClockStyleId
import com.example.clock.ClockTimerState
import com.example.ui.clocks.OxamClockDisplay
import com.example.ui.clocks.rememberIsLifecycleResumed
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamPrimaryButton
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.haptics.LocalReducedMotion
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun ClockStudioScreen(
    savedClockStyle: ClockStyleId,
    onSaveClock: (ClockStyleId) -> Unit,
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    val reducedMotion = LocalReducedMotion.current
    val isResumed = rememberIsLifecycleResumed()
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()

    // Preview state is strictly local to Clock Studio and never modifies real protection sessions.
    var previewedStyle by remember(savedClockStyle) { mutableStateOf(savedClockStyle) }
    var simulatedActive by remember { mutableStateOf(true) }
    var simulatedRemainingSeconds by remember { mutableLongStateOf(1478L) } // 24m 38s of 30m
    var showDiscardDialog by remember { mutableStateOf(false) }

    fun attemptBack() {
        if (previewedStyle != savedClockStyle) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }

    BackHandler(enabled = true) {
        if (showDiscardDialog) {
            showDiscardDialog = false
        } else {
            attemptBack()
        }
    }

    // Single isolated simulation ticker ONLY for the active Live Preview when visible and ON.
    LaunchedEffect(isResumed, simulatedActive) {
        if (!isResumed || !simulatedActive) return@LaunchedEffect
        while (isActive) {
            delay(1_000L)
            simulatedRemainingSeconds = if (simulatedRemainingSeconds > 1L) {
                simulatedRemainingSeconds - 1L
            } else {
                1478L
            }
        }
    }

    val livePreviewTimerState = remember(simulatedRemainingSeconds, simulatedActive) {
        ClockTimerState(
            remainingSeconds = if (simulatedActive) simulatedRemainingSeconds else 1800L,
            totalSeconds = 1800L,
            isProtectionActive = simulatedActive,
            isDegraded = false,
            isPreparing = false,
            isStrictMode = false,
            statusLabel = if (simulatedActive) "PREVIEW ON" else "PREVIEW OFF"
        )
    }

    val galleryThumbnailState = remember {
        ClockTimerState(
            remainingSeconds = 1478L,
            totalSeconds = 1800L,
            isProtectionActive = true,
            isDegraded = false,
            isPreparing = false,
            isStrictMode = false,
            statusLabel = "ACTIVE"
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite),
        containerColor = MavlyGhostWhite,
        topBar = {
            ClockStudioTopBar(
                savedClockStyle = savedClockStyle,
                onBack = {
                    haptics?.triggerClick()
                    attemptBack()
                }
            )
        },
        bottomBar = {
            ClockStudioBottomSaveBar(
                previewedStyle = previewedStyle,
                isAlreadySaved = previewedStyle == savedClockStyle,
                onSaveClick = {
                    haptics?.triggerConfirm()
                    onSaveClock(previewedStyle)
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val columns = if (maxWidth >= 620.dp) 3 else 2

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("clock_studio_grid"),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(
                    key = "live_preview_header",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    LiveClockPreviewPanel(
                        previewedStyle = previewedStyle,
                        isSavedClock = previewedStyle == savedClockStyle,
                        simulatedActive = simulatedActive,
                        timerState = livePreviewTimerState,
                        onToggleSimulatedState = { active ->
                            haptics?.triggerToggle(active)
                            simulatedActive = active
                        }
                    )
                }

                item(
                    key = "gallery_section_label",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ALL 20 CLOCK DESIGNS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MavlyCoolGray
                        )
                        Text(
                            text = "Tap any card to preview",
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyCoolGray
                        )
                    }
                }

                items(
                    items = ClockStyleId.entries,
                    key = { it.id }
                ) { style ->
                    ClockGalleryCard(
                        style = style,
                        thumbnailState = galleryThumbnailState,
                        isSaved = style == savedClockStyle,
                        isPreviewing = style == previewedStyle,
                        onPreview = {
                            haptics?.triggerStepTick()
                            previewedStyle = style
                            coroutineScope.launch {
                                if (reducedMotion) {
                                    gridState.scrollToItem(0)
                                } else {
                                    gridState.animateScrollToItem(0)
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = {
                Text(
                    text = "Discard Unsaved Clock?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MavlyDeepSlate
                )
            },
            text = {
                Text(
                    text = "You are currently previewing ${previewedStyle.displayName}. Returning now will keep ${savedClockStyle.displayName} as your active countdown clock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MavlyCoolGray
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics?.triggerClick()
                        showDiscardDialog = false
                        onBack()
                    },
                    modifier = Modifier.testTag("discard_dialog_confirm_button")
                ) {
                    Text(
                        text = "Discard & Exit",
                        color = MavlySignatureRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics?.triggerClick()
                        showDiscardDialog = false
                    },
                    modifier = Modifier.testTag("discard_dialog_cancel_button")
                ) {
                    Text(
                        text = "Keep Editing",
                        color = MavlyDeepSlate,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            shape = RoundedCornerShape(24.dp),
            containerColor = MavlyPureWhite,
            modifier = Modifier.testTag("clock_studio_discard_dialog")
        )
    }
}

@Composable
private fun ClockStudioTopBar(
    savedClockStyle: ClockStyleId,
    onBack: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MavlyGhostWhite
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MavlyPureWhite,
                    border = BorderStroke(1.dp, MavlySoftBorder),
                    shadowElevation = 4.dp
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("clock_studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Home",
                            tint = MavlyDeepSlate
                        )
                    }
                }

                Column {
                    Text(
                        text = stringResource(R.string.clock_studio_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MavlyDeepSlate,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.clock_studio_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MavlyPureWhite,
                border = BorderStroke(1.dp, MavlySoftBorder),
                shadowElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MavlySignatureRed,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = savedClockStyle.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MavlyDeepSlate,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveClockPreviewPanel(
    previewedStyle: ClockStyleId,
    isSavedClock: Boolean,
    simulatedActive: Boolean,
    timerState: ClockTimerState,
    onToggleSimulatedState: (Boolean) -> Unit
) {
    ClayCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("clock_studio_live_preview"),
        cornerRadius = 30.dp,
        elevation = 10.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${previewedStyle.number} • ${previewedStyle.category.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = previewedStyle.displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MavlyDeepSlate,
                    fontWeight = FontWeight.Bold
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSavedClock) MavlySignatureRedTint else MavlyGhostWhite,
                border = BorderStroke(
                    1.dp,
                    if (isSavedClock) MavlySignatureRedBorder else MavlySoftBorder
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (isSavedClock) Icons.Rounded.CheckCircle else Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = if (isSavedClock) MavlySignatureRed else MavlyDeepSlate,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isSavedClock) "My Clock" else "Previewing",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSavedClock) MavlySignatureRed else MavlyDeepSlate
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = previewedStyle.description,
            style = MaterialTheme.typography.bodySmall,
            color = MavlyCoolGray
        )

        Spacer(modifier = Modifier.height(18.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            OxamClockDisplay(
                style = previewedStyle,
                timerState = timerState,
                renderMode = ClockRenderMode.LIVE_PREVIEW
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Simulated ON / OFF toggle (strictly visual inside Clock Studio)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WatchLater,
                    contentDescription = null,
                    tint = MavlyCoolGray,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Simulated Preview",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MavlyGhostWhite,
                border = BorderStroke(1.dp, MavlySoftBorder)
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    PreviewStateChip(
                        label = "ON",
                        selected = simulatedActive,
                        onClick = { onToggleSimulatedState(true) },
                        modifier = Modifier.testTag("preview_state_on")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    PreviewStateChip(
                        label = "OFF",
                        selected = !simulatedActive,
                        onClick = { onToggleSimulatedState(false) },
                        modifier = Modifier.testTag("preview_state_off")
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewStateChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MavlyPianoBlack else MavlyGhostWhite
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MavlyPureWhite else MavlyCoolGray,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ClockGalleryCard(
    style: ClockStyleId,
    thumbnailState: ClockTimerState,
    isSaved: Boolean,
    isPreviewing: Boolean,
    onPreview: () -> Unit
) {
    val borderColor = when {
        isPreviewing -> MavlyPianoBlack
        isSaved -> MavlySignatureRedBorder
        else -> MavlySoftBorder
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("clock_card_${style.id}")
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onPreview)
            .semantics { selected = isPreviewing || isSaved },
        shape = RoundedCornerShape(24.dp),
        color = MavlyPureWhite,
        border = BorderStroke(if (isPreviewing) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (isPreviewing) 8.dp else 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = style.number,
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )

                when {
                    isSaved -> {
                        GalleryStatusTag(
                            text = "Saved",
                            isAccent = true,
                            icon = Icons.Rounded.CheckCircle
                        )
                    }
                    isPreviewing -> {
                        GalleryStatusTag(
                            text = "Viewing",
                            isAccent = false,
                            icon = Icons.Rounded.Visibility
                        )
                    }
                    else -> {
                        Text(
                            text = style.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MavlyCoolGray
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                contentAlignment = Alignment.Center
            ) {
                OxamClockDisplay(
                    style = style,
                    timerState = thumbnailState,
                    renderMode = ClockRenderMode.GALLERY_THUMBNAIL
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = style.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MavlyDeepSlate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = style.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("preview_clock_${style.id}"),
                shape = RoundedCornerShape(14.dp),
                color = if (isPreviewing) MavlyPianoBlack else MavlyGhostWhite,
                border = BorderStroke(1.dp, if (isPreviewing) MavlyPianoBlack else MavlySoftBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = if (isPreviewing) MavlyPureWhite else MavlyDeepSlate,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPreviewing) "Previewing" else stringResource(R.string.clock_studio_preview),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isPreviewing) MavlyPureWhite else MavlyDeepSlate
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryStatusTag(
    text: String,
    isAccent: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isAccent) MavlySignatureRedTint else MavlyGhostWhite,
        border = BorderStroke(1.dp, if (isAccent) MavlySignatureRedBorder else MavlySoftBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isAccent) MavlySignatureRed else MavlyDeepSlate,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = if (isAccent) MavlySignatureRed else MavlyDeepSlate
            )
        }
    }
}

@Composable
private fun ClockStudioBottomSaveBar(
    previewedStyle: ClockStyleId,
    isAlreadySaved: Boolean,
    onSaveClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MavlyPureWhite,
        border = BorderStroke(1.dp, MavlySoftBorder),
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isAlreadySaved) "CURRENTLY ACTIVE" else "SELECTED DESIGN",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isAlreadySaved) MavlySignatureRed else MavlyCoolGray
                )
                Text(
                    text = "${previewedStyle.number} • ${previewedStyle.displayName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MavlyDeepSlate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OxamPrimaryButton(
                text = stringResource(R.string.clock_studio_save),
                onClick = onSaveClick,
                modifier = Modifier
                    .weight(1.25f)
                    .testTag("save_clock_button")
            )
        }
    }
}
