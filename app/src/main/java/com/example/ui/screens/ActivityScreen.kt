package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.model.ActivityLoadState
import com.example.model.OxamUiState
import com.example.model.ProtectionSessionRecord
import com.example.model.formatDurationLabel
import com.example.session.SessionLifecycleState
import com.example.ui.components.ClayCard
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.OxamSecondaryButton
import com.example.ui.components.OxamStatusBadge
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.viewmodel.OxamViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ActivityScreen(
    uiState: OxamUiState,
    viewModel: OxamViewModel
) {
    val metrics = uiState.activityMetrics

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Activity",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MavlyDeepSlate
                )
                Text(
                    text = "Verified focus session history",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
            IconButton(onClick = { viewModel.refreshActivityHistory() }) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh history",
                    tint = MavlyDeepSlate
                )
            }
        }

        // Verified Metrics Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricMiniTile(
                label = "Total Protected",
                value = formatDurationLabel(metrics.totalProtectionMinutes),
                icon = Icons.Rounded.Timer,
                modifier = Modifier.weight(1f),
                highlight = metrics.totalProtectionMinutes > 0
            )
            MetricMiniTile(
                label = "Total Sessions",
                value = "${metrics.totalSessions}",
                icon = Icons.Rounded.Schedule,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricMiniTile(
                label = "Completed",
                value = "${metrics.completedSessions}",
                icon = Icons.Rounded.CheckCircle,
                modifier = Modifier.weight(1f)
            )
            MetricMiniTile(
                label = "Interrupted",
                value = "${metrics.interruptedSessions}",
                icon = Icons.Rounded.Cancel,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricMiniTile(
                label = "Apps Protected",
                value = "${metrics.appsProtectedCount}",
                icon = Icons.Rounded.Apps,
                modifier = Modifier.weight(1f)
            )
            MetricMiniTile(
                label = "Avg Session",
                value = metrics.averageSessionMinutes?.let { formatDurationLabel(it) } ?: "—",
                icon = Icons.Rounded.Timer,
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = "SESSION HISTORY",
            style = MaterialTheme.typography.labelSmall,
            color = MavlyCoolGray
        )

        when (uiState.activityLoadState) {
            ActivityLoadState.LOADING -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MavlyPianoBlack)
                }
            }
            ActivityLoadState.ERROR -> {
                ClayCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Unable to load history",
                        style = MaterialTheme.typography.titleMedium,
                        color = MavlyDeepSlate
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = uiState.activityError ?: "Local storage read failed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OxamSecondaryButton(text = "Retry", onClick = { viewModel.refreshActivityHistory() })
                }
            }
            ActivityLoadState.READY -> {
                if (uiState.sessionHistory.isEmpty()) {
                    ClayCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No sessions recorded yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MavlyDeepSlate
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Start and complete a protection session from Home to see real timestamps and metrics here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyCoolGray
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.sessionHistory, key = { it.sessionId }) { record ->
                            SessionHistoryCard(record)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(record: ProtectionSessionRecord) {
    val dateFmt = SimpleDateFormat("EEE, MMM d", Locale.US)
    val timeFmt = SimpleDateFormat("h:mm a", Locale.US)
    val dateStr = dateFmt.format(Date(record.startTime))
    val startStr = timeFmt.format(Date(record.startTime))
    val endStr = timeFmt.format(Date(record.actualEndTime))

    ClayCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "$dateStr • ${formatDurationLabel(record.durationMinutes)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MavlyDeepSlate
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$startStr – $endStr • ${record.selectedPackagesCount} app${if (record.selectedPackagesCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
            OxamStatusBadge(
                text = record.sessionStatus.label,
                isAccent = record.sessionStatus == SessionLifecycleState.DEGRADED ||
                    record.sessionStatus == SessionLifecycleState.CANCELLED
            )
        }
    }
}
