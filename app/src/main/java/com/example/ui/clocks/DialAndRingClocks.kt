package com.example.ui.clocks

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.clock.ClockRenderMode
import com.example.clock.ClockTimerState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder
import com.example.ui.theme.QuicksandFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 03. Radial — Circular progress ring surrounding the active countdown.
 */
@Composable
fun RadialClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val progress = rememberAnimatedProgress(timerState.progressFraction, renderMode)
    val sweep = if (timerState.isProtectionActive || timerState.isDegraded) {
        (progress * 360f).coerceAtLeast(10f)
    } else {
        48f
    }
    val dialSize = if (isThumb) 88.dp else 196.dp

    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = if (isThumb) 6.dp.toPx() else 12.dp.toPx()
            val inset = strokeW / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = MavlySoftBorder,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW)
            )
            drawArc(
                color = if (timerState.isProtectionActive) MavlySignatureRed else MavlyPianoBlack,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = timerState.formattedHms,
                style = TextStyle(
                    fontFamily = QuicksandFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 12.sp else 28.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MavlyDeepSlate,
                maxLines = 1
            )
            if (!isThumb) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (timerState.isProtectionActive) "${timerState.progressPercentInt}% COMPLETE" else "RADIAL DIAL",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp
                    ),
                    color = MavlyCoolGray
                )
            }
        }
    }
}

/**
 * 06. Orbit — Multiple softly animated orbital rings around the timer core.
 */
@Composable
fun OrbitClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val motionEnabled = rememberClockMotionEnabled(renderMode, timerState)
    val orbitAngle = if (motionEnabled) {
        val infinite = rememberInfiniteTransition(label = "orbitTransition")
        val angle by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbitAngle"
        )
        angle
    } else {
        35f
    }

    val dialSize = if (isThumb) 90.dp else 204.dp
    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val rOuter = size.minDimension * 0.45f
            val rMid = size.minDimension * 0.36f

            drawCircle(
                color = MavlySoftBorder,
                radius = rOuter,
                center = center,
                style = Stroke(width = if (isThumb) 1.dp.toPx() else 1.5.dp.toPx())
            )
            drawCircle(
                color = MavlySoftBorder.copy(alpha = 0.85f),
                radius = rMid,
                center = center,
                style = Stroke(width = if (isThumb) 1.dp.toPx() else 1.5.dp.toPx())
            )

            val outerRad = (orbitAngle - 90f) * (PI / 180.0)
            val outerNode = Offset(
                center.x + (rOuter * cos(outerRad)).toFloat(),
                center.y + (rOuter * sin(outerRad)).toFloat()
            )
            drawCircle(
                color = if (timerState.isProtectionActive) MavlySignatureRed else MavlyPianoBlack,
                radius = if (isThumb) 3.dp.toPx() else 5.dp.toPx(),
                center = outerNode
            )

            val innerRad = (-orbitAngle * 1.4f + 45f) * (PI / 180.0)
            val innerNode = Offset(
                center.x + (rMid * cos(innerRad)).toFloat(),
                center.y + (rMid * sin(innerRad)).toFloat()
            )
            drawCircle(
                color = MavlyDeepSlate,
                radius = if (isThumb) 2.2.dp.toPx() else 3.5.dp.toPx(),
                center = innerNode
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = timerState.formattedHms,
                style = TextStyle(
                    fontFamily = QuicksandFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 12.sp else 26.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MavlyDeepSlate,
                maxLines = 1
            )
            if (!isThumb) {
                Text(
                    text = "ORBIT",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        letterSpacing = 1.6.sp
                    ),
                    color = MavlyCoolGray
                )
            }
        }
    }
}

/**
 * 07. Chronograph — Precision instrument-inspired timer with 60-tick calibration ring.
 */
@Composable
fun ChronographClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val dialSize = if (isThumb) 90.dp else 206.dp
    val secFraction = timerState.seconds / 60f

    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension * 0.47f
            drawCircle(
                color = MavlyPureWhite,
                radius = outerR,
                center = center
            )
            drawCircle(
                color = MavlySoftBorder,
                radius = outerR,
                center = center,
                style = Stroke(width = if (isThumb) 1.5.dp.toPx() else 2.dp.toPx())
            )

            val tickCount = if (isThumb) 24 else 60
            for (i in 0 until tickCount) {
                val angle = (i / tickCount.toFloat()) * 360f - 90f
                val rad = angle * (PI / 180.0)
                val isMajor = if (isThumb) i % 6 == 0 else i % 5 == 0
                val innerR = outerR * (if (isMajor) 0.84f else 0.90f)
                val p1 = Offset(
                    center.x + (innerR * cos(rad)).toFloat(),
                    center.y + (innerR * sin(rad)).toFloat()
                )
                val p2 = Offset(
                    center.x + (outerR * 0.96f * cos(rad)).toFloat(),
                    center.y + (outerR * 0.96f * sin(rad)).toFloat()
                )
                drawLine(
                    color = if (isMajor) MavlyDeepSlate else MavlyCoolGray.copy(alpha = 0.45f),
                    start = p1,
                    end = p2,
                    strokeWidth = if (isMajor) (if (isThumb) 1.5.dp.toPx() else 2.dp.toPx()) else 1.dp.toPx()
                )
            }

            // Red chronograph second marker on bezel
            val markerRad = (secFraction * 360f - 90f) * (PI / 180.0)
            val markerPos = Offset(
                center.x + (outerR * 0.80f * cos(markerRad)).toFloat(),
                center.y + (outerR * 0.80f * sin(markerRad)).toFloat()
            )
            drawCircle(
                color = if (timerState.isProtectionActive) MavlySignatureRed else MavlyPianoBlack,
                radius = if (isThumb) 2.5.dp.toPx() else 4.dp.toPx(),
                center = markerPos
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (!isThumb) {
                Text(
                    text = "CHRONO",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        letterSpacing = 1.4.sp
                    ),
                    color = MavlyCoolGray
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = timerState.formattedHms,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 11.sp else 23.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MavlyDeepSlate,
                maxLines = 1
            )
            if (!isThumb) {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (timerState.isProtectionActive) MavlySignatureRedTint else MavlyGhostWhite,
                    border = BorderStroke(
                        1.dp,
                        if (timerState.isProtectionActive) MavlySignatureRedBorder else MavlySoftBorder
                    )
                ) {
                    Text(
                        text = "${timerState.progressPercentInt}%",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp
                        ),
                        color = if (timerState.isProtectionActive) MavlySignatureRed else MavlyDeepSlate,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

/**
 * 12. Gradient Arc — Sweeping open horseshoe arc with subtle Mavly gradient progression.
 */
@Composable
fun GradientArcClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val progress = rememberAnimatedProgress(timerState.progressFraction, renderMode)
    val activeSweep = if (timerState.isProtectionActive || timerState.isDegraded) {
        (progress * 260f).coerceAtLeast(16f)
    } else {
        80f
    }
    val dialSize = if (isThumb) 90.dp else 200.dp

    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = if (isThumb) 7.dp.toPx() else 14.dp.toPx()
            val inset = strokeW / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = MavlySoftBorder,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(MavlyPianoBlack, MavlyDeepSlate, MavlySignatureRed, MavlyPianoBlack)
                ),
                startAngle = 140f,
                sweepAngle = activeSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = timerState.formattedHms,
                style = TextStyle(
                    fontFamily = QuicksandFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 12.sp else 27.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MavlyDeepSlate,
                maxLines = 1
            )
            if (!isThumb) {
                Text(
                    text = if (timerState.isProtectionActive) "IN PROGRESS" else "READY",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        letterSpacing = 1.4.sp
                    ),
                    color = MavlyCoolGray
                )
            }
        }
    }
}

/**
 * 17. Analog — Luxury watch dial with hands synchronized directly to actual remaining time.
 */
@Composable
fun AnalogClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val dialSize = if (isThumb) 90.dp else 206.dp

    val secAngle = (timerState.seconds / 60f) * 360f
    val minAngle = ((timerState.minutes + timerState.seconds / 60f) / 60f) * 360f
    val hourAngle = (((timerState.hours % 12L) + timerState.minutes / 60f) / 12f) * 360f

    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.47f

            drawCircle(color = MavlyPureWhite, radius = radius, center = center)
            drawCircle(
                color = MavlySoftBorder,
                radius = radius,
                center = center,
                style = Stroke(width = if (isThumb) 1.5.dp.toPx() else 2.5.dp.toPx())
            )

            for (h in 0 until 12) {
                val rad = (h * 30f - 90f) * (PI / 180.0)
                val inner = radius * if (h % 3 == 0) 0.78f else 0.85f
                val outer = radius * 0.93f
                drawLine(
                    color = if (h % 3 == 0) MavlyPianoBlack else MavlyCoolGray,
                    start = Offset(center.x + (inner * cos(rad)).toFloat(), center.y + (inner * sin(rad)).toFloat()),
                    end = Offset(center.x + (outer * cos(rad)).toFloat(), center.y + (outer * sin(rad)).toFloat()),
                    strokeWidth = if (h % 3 == 0) (if (isThumb) 2.dp.toPx() else 3.dp.toPx()) else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Hour hand
            rotate(degrees = hourAngle, pivot = center) {
                drawLine(
                    color = MavlyPianoBlack,
                    start = center,
                    end = Offset(center.x, center.y - radius * 0.46f),
                    strokeWidth = if (isThumb) 2.5.dp.toPx() else 4.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            // Minute hand
            rotate(degrees = minAngle, pivot = center) {
                drawLine(
                    color = MavlyDeepSlate,
                    start = center,
                    end = Offset(center.x, center.y - radius * 0.68f),
                    strokeWidth = if (isThumb) 2.dp.toPx() else 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            // Second hand
            rotate(degrees = secAngle, pivot = center) {
                drawLine(
                    color = MavlySignatureRed,
                    start = Offset(center.x, center.y + radius * 0.14f),
                    end = Offset(center.x, center.y - radius * 0.78f),
                    strokeWidth = if (isThumb) 1.2.dp.toPx() else 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            drawCircle(
                color = MavlyPianoBlack,
                radius = if (isThumb) 3.dp.toPx() else 5.dp.toPx(),
                center = center
            )
            drawCircle(
                color = MavlySignatureRed,
                radius = if (isThumb) 1.5.dp.toPx() else 2.2.dp.toPx(),
                center = center
            )
        }

        if (!isThumb) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp),
                shape = RoundedCornerShape(10.dp),
                color = MavlyGhostWhite,
                border = BorderStroke(1.dp, MavlySoftBorder)
            ) {
                Text(
                    text = timerState.formattedHms,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MavlyDeepSlate,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/**
 * 19. Orbit Pro — Three concentric progress rings for session, minute, and second tracks.
 */
@Composable
fun OrbitProClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val progress = rememberAnimatedProgress(timerState.progressFraction, renderMode)
    val minuteProgress = (timerState.seconds / 60f).coerceIn(0f, 1f)
    val hourProgress = ((timerState.minutes % 60L) / 60f).coerceIn(0f, 1f)
    val dialSize = if (isThumb) 90.dp else 208.dp

    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = if (isThumb) 3.5.dp.toPx() else 7.dp.toPx()
            val gap = if (isThumb) 5.5.dp.toPx() else 11.dp.toPx()

            val rings = listOf(
                Triple(0f, if (timerState.isProtectionActive) progress.coerceAtLeast(0.05f) else 0.72f, MavlyPianoBlack),
                Triple(gap, if (timerState.isProtectionActive) hourProgress.coerceAtLeast(0.06f) else 0.50f, MavlyDeepSlate),
                Triple(gap * 2f, if (timerState.isProtectionActive) minuteProgress.coerceAtLeast(0.06f) else 0.32f, MavlySignatureRed)
            )

            rings.forEach { (offset, frac, color) ->
                val inset = strokeW / 2f + 2.dp.toPx() + offset
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                if (arcSize.width > 0f && arcSize.height > 0f) {
                    val tl = Offset(inset, inset)
                    drawArc(
                        color = MavlySoftBorder.copy(alpha = 0.7f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = tl,
                        size = arcSize,
                        style = Stroke(width = strokeW)
                    )
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = frac * 360f,
                        useCenter = false,
                        topLeft = tl,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
            }
        }

        Text(
            text = timerState.formattedHms,
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (isThumb) 10.sp else 20.sp,
                fontFeatureSettings = "tnum"
            ),
            color = MavlyDeepSlate,
            maxLines = 1
        )
    }
}
