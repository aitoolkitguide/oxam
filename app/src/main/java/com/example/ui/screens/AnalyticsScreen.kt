package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AnalyticsRange
import com.example.model.AppKind
import com.example.model.DailyAnalyticsPoint
import com.example.model.OxamUiState
import com.example.ui.components.OxamScreenFrame
import com.example.ui.components.OxamStatusPill
import com.example.ui.components.OxamSurfaceCard
import com.example.ui.components.OxamTopBar
import com.example.ui.theme.BrandInstagram
import com.example.ui.theme.BrandSnapchat
import com.example.ui.theme.BrandTikTok
import com.example.ui.theme.BrandYouTube
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AnalyticsScreen(
    uiState: OxamUiState,
    onSelectRange: (AnalyticsRange) -> Unit,
    onBack: () -> Unit
) {
    val points = uiState.analyticsPoints
    var selectedIndex by remember(points.size, uiState.analyticsRange) {
        mutableIntStateOf((points.size - 1).coerceAtLeast(0))
    }
    val selectedPoint = points.getOrNull(selectedIndex) ?: points.last()

    val avgUsage = if (points.isNotEmpty()) points.sumOf { it.screenTimeMinutes } / points.size else 0
    val totalSaved = points.sumOf { it.savedMinutes }
    val avgEffectiveness = if (points.isNotEmpty()) {
        points.sumOf { it.effectivenessPercent } / points.size
    } else {
        0
    }

    OxamScreenFrame(glowColor = MaterialTheme.colorScheme.primary) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            OxamTopBar(
                title = "Screen Time Analytics",
                navigationIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                navigationContentDescription = stringResource(id = R.string.cd_back),
                onNavigationClick = onBack,
                trailing = {
                    OxamStatusPill(
                        label = "${avgEffectiveness}% SHIELDED",
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Timeframe Range Selector Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnalyticsRange.entries.forEach { range ->
                        val active = uiState.analyticsRange == range
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectRange(range) }
                                .testTag("analytics_range_${range.label}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = range.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // KPI Summary Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnalyticsKpiCard(
                        value = "${avgUsage}m",
                        label = "AVG DAILY",
                        accent = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsKpiCard(
                        value = "${totalSaved / 60}h ${totalSaved % 60}m",
                        label = "RECLAIMED",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsKpiCard(
                        value = "${avgEffectiveness}%",
                        label = "BLOCK RATE",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Chart 1: Interactive Daily Screen Time vs. Reclaimed Time Bar Chart
                OxamSurfaceCard(
                    borderColor = MaterialTheme.colorScheme.outline
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "DAILY USAGE VS RECLAIMED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Tap any bar to inspect day",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text(
                                    text = "LIMIT ${uiState.dailyLimitMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Selected Point Interactive Readout
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("analytics_selected_tooltip")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selectedPoint.dayLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${selectedPoint.screenTimeMinutes}m used",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selectedPoint.screenTimeMinutes > uiState.dailyLimitMinutes) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Text(
                                    text = "+${selectedPoint.savedMinutes}m saved",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${selectedPoint.reelsBlocked} blk",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }

                        DailyUsageBarChart(
                            points = points,
                            dailyLimitMinutes = uiState.dailyLimitMinutes,
                            selectedIndex = selectedIndex,
                            onSelectIndex = { selectedIndex = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .testTag("daily_usage_bar_chart")
                        )

                        // X-Axis Labels
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            points.forEachIndexed { idx, pt ->
                                Text(
                                    text = pt.dayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (idx == selectedIndex) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = if (idx == selectedIndex) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }

                        // Legend
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendDot(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                label = "Screen Time"
                            )
                            LegendDot(
                                color = MaterialTheme.colorScheme.primary,
                                label = "Time Reclaimed"
                            )
                            LegendDot(
                                color = MaterialTheme.colorScheme.error,
                                label = "Over Limit / Threshold"
                            )
                        }
                    }
                }

                // Chart 2: Reel-Blocking Effectiveness Trend Curve
                OxamSurfaceCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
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
                                    imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Reel-Blocking Effectiveness",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Text(
                                text = "${selectedPoint.effectivenessPercent}%",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        EffectivenessTrendChart(
                            points = points,
                            selectedIndex = selectedIndex,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .testTag("effectiveness_trend_chart")
                        )

                        Text(
                            text = "Ratio of intercepted short-form video sessions vs emergency overrides across ${uiState.analyticsRange.label}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Per-App Breakdown
                OxamSurfaceCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Reels Blocked by App (Today)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        val maxBlocks = (uiState.apps.maxOfOrNull { it.blockedCountToday } ?: 1).coerceAtLeast(1)
                        uiState.apps.forEach { app ->
                            val brandColor = when (app.kind) {
                                AppKind.INSTAGRAM -> BrandInstagram
                                AppKind.YOUTUBE -> BrandYouTube
                                AppKind.TIKTOK -> BrandTikTok
                                AppKind.SNAPCHAT -> BrandSnapchat
                            }
                            val ratio = (app.blockedCountToday.toFloat() / maxBlocks.toFloat()).coerceIn(0.08f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = app.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${app.blockedCountToday} blocked • +${app.minutesSavedToday}m saved",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
                                            .height(8.dp)
                                            .clip(CircleShape)
                                            .background(brandColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsKpiCard(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    OxamSurfaceCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily
                ),
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegendDot(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DailyUsageBarChart(
    points: List<DailyAnalyticsPoint>,
    dailyLimitMinutes: Int,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val emerald = MaterialTheme.colorScheme.primary
    val crimson = MaterialTheme.colorScheme.error
    val mutedBar = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val gridColor = MaterialTheme.colorScheme.outline
    val highlightBg = MaterialTheme.colorScheme.secondaryContainer

    val maxMinutes = remember(points, dailyLimitMinutes) {
        val dataMax = points.maxOfOrNull { maxOf(it.screenTimeMinutes, it.savedMinutes) } ?: 60
        maxOf(dataMax, dailyLimitMinutes, 60).toFloat() * 1.15f
    }

    Canvas(
        modifier = modifier.pointerInput(points.size) {
            detectTapGestures { offset ->
                if (points.isNotEmpty() && size.width > 0) {
                    val slotWidth = size.width.toFloat() / points.size
                    val tapped = (offset.x / slotWidth).toInt().coerceIn(0, points.lastIndex)
                    onSelectIndex(tapped)
                }
            }
        }
    ) {
        if (points.isEmpty()) return@Canvas

        // Subtle horizontal gridlines
        listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
            val y = size.height * (1f - frac)
            drawLine(
                color = gridColor.copy(alpha = 0.55f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val slotWidth = size.width / points.size
        val barWidth = (slotWidth * 0.28f).coerceAtMost(20.dp.toPx())
        val gap = 4.dp.toPx()

        points.forEachIndexed { index, pt ->
            val centerX = slotWidth * index + slotWidth / 2f

            if (index == selectedIndex) {
                drawRoundRect(
                    color = highlightBg.copy(alpha = 0.65f),
                    topLeft = Offset(slotWidth * index + 3.dp.toPx(), 0f),
                    size = Size(slotWidth - 6.dp.toPx(), size.height),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }

            // Screen Time Bar
            val usageHeight = (pt.screenTimeMinutes / maxMinutes) * size.height
            val usageColor = if (pt.screenTimeMinutes > dailyLimitMinutes) crimson else mutedBar
            drawRoundRect(
                color = usageColor,
                topLeft = Offset(centerX - barWidth - gap / 2f, size.height - usageHeight),
                size = Size(barWidth, usageHeight),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )

            // Reclaimed Time Bar
            val savedHeight = (pt.savedMinutes / maxMinutes) * size.height
            drawRoundRect(
                color = if (index == selectedIndex) emerald else emerald.copy(alpha = 0.78f),
                topLeft = Offset(centerX + gap / 2f, size.height - savedHeight),
                size = Size(barWidth, savedHeight),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
        }

        // Daily Limit Dashed Reference Line
        val limitY = size.height - (dailyLimitMinutes / maxMinutes) * size.height
        drawLine(
            color = crimson.copy(alpha = 0.85f),
            start = Offset(0f, limitY),
            end = Offset(size.width, limitY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        )
    }
}

@Composable
private fun EffectivenessTrendChart(
    points: List<DailyAnalyticsPoint>,
    selectedIndex: Int,
    modifier: Modifier = Modifier
) {
    val emerald = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline
    val dotCenter = MaterialTheme.colorScheme.background

    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas

        // Baseline & mid gridlines
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val y = size.height * frac
            drawLine(
                color = gridColor.copy(alpha = 0.45f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val minPct = 50f
        val maxPct = 100f
        val horizontalPadding = 14.dp.toPx()
        val usableWidth = (size.width - horizontalPadding * 2f).coerceAtLeast(1f)
        val stepX = usableWidth / (points.size - 1)

        val coords = points.mapIndexed { idx, pt ->
            val x = horizontalPadding + idx * stepX
            val normalized = ((pt.effectivenessPercent - minPct) / (maxPct - minPct)).coerceIn(0f, 1f)
            val y = size.height - 10.dp.toPx() - normalized * (size.height - 20.dp.toPx())
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                val prev = coords[i - 1]
                val curr = coords[i]
                val midX = (prev.x + curr.x) / 2f
                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, size.height)
            lineTo(coords.first().x, size.height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(emerald.copy(alpha = 0.28f), Color.Transparent)
            )
        )

        drawPath(
            path = linePath,
            color = emerald,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )

        coords.forEachIndexed { idx, pt ->
            val radius = if (idx == selectedIndex) 6.dp.toPx() else 4.dp.toPx()
            drawCircle(color = emerald, radius = radius, center = pt)
            drawCircle(color = dotCenter, radius = radius * 0.45f, center = pt)
        }
    }
}
