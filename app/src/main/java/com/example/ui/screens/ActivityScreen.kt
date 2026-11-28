package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.OxamUiState
import com.example.model.ProtectionSessionRecord
import com.example.session.ProtectionSessionState
import com.example.ui.components.ClayCard
import com.example.ui.components.formatDurationHumanReadable
import com.example.ui.components.formatSecondsToHhMmSs
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ActivityScreen(
    uiState: OxamUiState
) {
    val history = uiState.sessionHistory
    val totalProtectedSeconds = remember(history) {
        history.sumOf { it.actualDurationSeconds.coerceAtLeast(0) }
    }
    val completedCount = remember(history) {
        history.count { it.sessionStatus == ProtectionSessionState.COMPLETED }
    }
    val interruptedCount = remember(history) {
        history.count {
            it.sessionStatus == ProtectionSessionState.CANCELLED ||
                it.sessionStatus == ProtectionSessionState.DEGRADED
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Activity",
                    style = MaterialTheme.typography.displayMedium,
                    color = MavlyDeepSlate
                )
                Text(
                    text = "Verified focus protection history.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MavlyCoolGray
                )
            }
        }

        // Verified Totals Overview Card
        item {
            ClayCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("activity_summary_card"),
                cornerRadius = 28.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MavlyGhostWhite)
                                .border(1.dp, MavlySoftBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = MavlyPianoBlack,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "TOTAL PROTECTION TIME",
                                style = MaterialTheme.typography.labelSmall,
                                color = MavlyCoolGray
                            )
                            Text(
                                text = formatDurationHumanReadable(totalProtectedSeconds),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MavlyDeepSlate,
                                modifier = Modifier.testTag("activity_total_time_text")
                            )
                        }
                    }

                    HorizontalDivider(color = MavlySoftBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MavlyGhostWhite)
                                .border(1.dp, MavlySoftBorder, RoundedCornerShape(18.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = completedCount.toString(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MavlyDeepSlate,
                                modifier = Modifier.testTag("activity_completed_count")
                            )
                            Text(
                                text = "Completed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyCoolGray
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MavlyGhostWhite)
                                .border(1.dp, MavlySoftBorder, RoundedCornerShape(18.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = interruptedCount.toString(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (interruptedCount > 0) MavlySignatureRed else MavlyDeepSlate,
                                modifier = Modifier.testTag("activity_interrupted_count")
                            )
                            Text(
                                text = "Interrupted",
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyCoolGray
                            )
                        }
                    }
                }
            }
        }

        if (history.isEmpty()) {
            item {
                ClayCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("activity_empty_state"),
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
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MavlyDeepSlate,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = "No verified sessions yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MavlyDeepSlate
                        )
                        Text(
                            text = "Start a focus protection session on Home. Completed and ended sessions will appear here automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MavlyCoolGray
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    text = "SESSION HISTORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )
            }
            items(history, key = { it.sessionId }) { record ->
                SessionHistoryCard(record = record)
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SessionHistoryCard(record: ProtectionSessionRecord) {
    val dateFormat = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val startDateText = remember(record.startTimeMillis) {
        if (record.startTimeMillis > 0L) dateFormat.format(Date(record.startTimeMillis)) else "Recent"
    }
    val startTimeText = remember(record.startTimeMillis) {
        if (record.startTimeMillis > 0L) timeFormat.format(Date(record.startTimeMillis)) else "--:--"
    }
    val endTimeText = remember(record.endTimeMillis) {
        if (record.endTimeMillis > 0L) timeFormat.format(Date(record.endTimeMillis)) else "--:--"
    }
    val isCompleted = record.sessionStatus == ProtectionSessionState.COMPLETED

    ClayCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("session_history_card_${record.sessionId}"),
        cornerRadius = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = startDateText,
                    style = MaterialTheme.typography.titleSmall,
                    color = MavlyDeepSlate
                )
                Surface(
                    shape = CircleShape,
                    color = if (isCompleted) MavlyGhostWhite else MavlySignatureRedTint,
                    border = BorderStroke(
                        1.dp,
                        if (isCompleted) MavlySoftBorder else MavlySignatureRedBorder
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isCompleted) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MavlyPianoBlack,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = if (isCompleted) "Completed" else "Interrupted",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCompleted) MavlyPianoBlack else MavlySignatureRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$startTimeText → $endTimeText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MavlyCoolGray
                )
                Text(
                    text = formatSecondsToHhMmSs(record.actualDurationSeconds),
                    style = MaterialTheme.typography.titleMedium,
                    color = MavlyDeepSlate,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MavlyCoolGray,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${record.selectedPackages.size} protected apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
        }
    }
}
