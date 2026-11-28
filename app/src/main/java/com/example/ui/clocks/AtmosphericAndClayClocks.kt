package com.example.ui.clocks

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.ui.theme.MavlyGlassSurface
import com.example.ui.theme.MavlyInsetHighlight
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlyShadowAmbient
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedSoft
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySlateMist
import com.example.ui.theme.MavlySlateTint
import com.example.ui.theme.MavlySoftBorder
import com.example.ui.theme.QuicksandFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 09. Glass Dial — Subtle translucent circular dial with specular rim depth.
 */
@Composable
fun GlassDialClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val progress = rememberAnimatedProgress(timerState.progressFraction, renderMode)
    val dialSize = if (isThumb) 90.dp else 200.dp

    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = CircleShape,
            color = MavlyGlassSurface,
            border = BorderStroke(1.5.dp, MavlyInsetHighlight),
            shadowElevation = if (isThumb) 2.dp else 8.dp
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(MavlyPureWhite, MavlyGhostWhite.copy(alpha = 0.85f), MavlySlateTint),
                        center = Offset(center.x * 0.72f, center.y * 0.68f),
                        radius = size.minDimension * 0.75f
                    )
                )
                val strokeW = if (isThumb) 3.dp.toPx() else 6.dp.toPx()
                val inset = strokeW / 2f + (if (isThumb) 5.dp.toPx() else 12.dp.toPx())
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(
                    color = MavlySoftBorder,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeW)
                )
                drawArc(
                    color = if (timerState.isProtectionActive) MavlySignatureRed else MavlyDeepSlate,
                    startAngle = -90f,
                    sweepAngle = if (timerState.isProtectionActive) (progress * 360f).coerceAtLeast(14f) else 65f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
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
                    text = "GLASS DIAL",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        letterSpacing = 1.5.sp
                    ),
                    color = MavlyCoolGray
                )
            }
        }
    }
}

/**
 * 10. Clay Clock — Sculpted 3D Claymorphism timer with tactile recessed numeral well.
 */
@Composable
fun ClayClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val progress = rememberAnimatedProgress(timerState.progressFraction, renderMode)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isThumb) 18.dp else 30.dp),
        color = MavlyGhostWhite,
        border = BorderStroke(
            width = if (isThumb) 1.dp else 1.5.dp,
            brush = Brush.verticalGradient(listOf(MavlyPureWhite, MavlySoftBorder))
        ),
        shadowElevation = if (isThumb) 3.dp else 10.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isThumb) 6.dp else 14.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(if (isThumb) 14.dp else 22.dp),
                color = MavlyPureWhite,
                border = BorderStroke(1.dp, MavlySoftBorder),
                shadowElevation = if (isThumb) 1.dp else 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isThumb) 6.dp else 18.dp, vertical = if (isThumb) 8.dp else 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = timerState.formattedHms,
                        style = TextStyle(
                            fontFamily = QuicksandFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isThumb) 17.sp else 40.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MavlyDeepSlate,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(if (isThumb) 5.dp else 10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(if (isThumb) 4.dp else 8.dp)
                            .clip(CircleShape)
                            .background(MavlyGhostWhite)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(
                                    if (timerState.isProtectionActive) progress.coerceAtLeast(0.06f) else 0.18f
                                )
                                .height(if (isThumb) 4.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (timerState.isProtectionActive) MavlySignatureRed else MavlyPianoBlack)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 14. Pulse — Gentle breathing concentric aura around the timer core.
 */
@Composable
fun PulseClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val motionEnabled = rememberClockMotionEnabled(renderMode, timerState)
    val pulseFraction = if (motionEnabled) {
        val infinite = rememberInfiniteTransition(label = "pulseTransition")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseWave"
        )
        p
    } else {
        0.35f
    }

    val dialSize = if (isThumb) 90.dp else 204.dp
    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.48f
            val baseR = size.minDimension * 0.34f
            val outerR = baseR + (maxR - baseR) * pulseFraction

            val auraColor = if (timerState.isProtectionActive) MavlySignatureRedTint else MavlySlateTint
            val ringColor = if (timerState.isProtectionActive) MavlySignatureRedSoft else MavlySlateMist

            drawCircle(
                color = auraColor,
                radius = outerR,
                center = center
            )
            drawCircle(
                color = ringColor,
                radius = baseR + (maxR - baseR) * (pulseFraction * 0.55f),
                center = center,
                style = Stroke(width = if (isThumb) 1.5.dp.toPx() else 2.5.dp.toPx())
            )
            drawCircle(
                color = MavlyPureWhite,
                radius = baseR,
                center = center
            )
            drawCircle(
                color = MavlySoftBorder,
                radius = baseR,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = timerState.formattedHms,
                style = TextStyle(
                    fontFamily = QuicksandFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 11.sp else 23.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MavlyDeepSlate,
                maxLines = 1
            )
            if (!isThumb) {
                Text(
                    text = if (timerState.isProtectionActive) "BREATHE & FOCUS" else "PULSE READY",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 8.sp,
                        letterSpacing = 1.2.sp
                    ),
                    color = MavlyCoolGray
                )
            }
        }
    }
}

/**
 * 16. Aurora — Subtle luminous motion with restrained Mavly atmosphere.
 */
@Composable
fun AuroraClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val motionEnabled = rememberClockMotionEnabled(renderMode, timerState)
    val phase = if (motionEnabled) {
        val infinite = rememberInfiniteTransition(label = "auroraTransition")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "auroraPhase"
        )
        p
    } else {
        0.7f
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isThumb) 16.dp else 26.dp),
        color = MavlyPureWhite,
        border = BorderStroke(1.dp, MavlySoftBorder),
        shadowElevation = if (isThumb) 2.dp else 7.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isThumb) 54.dp else 128.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val shiftX = cos(phase) * size.width * 0.14f
                val shiftY = sin(phase) * size.height * 0.16f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            if (timerState.isProtectionActive) MavlySignatureRedSoft else MavlySlateMist,
                            MavlyPureWhite.copy(alpha = 0f)
                        ),
                        center = Offset(size.width * 0.30f + shiftX, size.height * 0.42f + shiftY),
                        radius = size.maxDimension * 0.55f
                    ),
                    center = Offset(size.width * 0.30f + shiftX, size.height * 0.42f + shiftY),
                    radius = size.maxDimension * 0.55f
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MavlyShadowAmbient,
                            MavlyPureWhite.copy(alpha = 0f)
                        ),
                        center = Offset(size.width * 0.72f - shiftX, size.height * 0.58f - shiftY),
                        radius = size.maxDimension * 0.5f
                    ),
                    center = Offset(size.width * 0.72f - shiftX, size.height * 0.58f - shiftY),
                    radius = size.maxDimension * 0.5f
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = timerState.formattedHms,
                    style = TextStyle(
                        fontFamily = QuicksandFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isThumb) 19.sp else 42.sp,
                        letterSpacing = 0.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MavlyDeepSlate,
                    maxLines = 1
                )
                if (!isThumb) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "AURORA • ${timerState.statusLabel}",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            letterSpacing = 1.5.sp
                        ),
                        color = if (timerState.isProtectionActive) MavlySignatureRed else MavlyCoolGray
                    )
                }
            }
        }
    }
}
