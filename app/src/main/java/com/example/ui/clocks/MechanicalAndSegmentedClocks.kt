package com.example.ui.clocks

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.clock.ClockRenderMode
import com.example.clock.ClockTimerState
import com.example.ui.haptics.LocalReducedMotion
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyInsetHighlight
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPianoGlow
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.QuicksandFontFamily

/**
 * 05. Flip Clock — Animated mechanical split-flap digits; animates ONLY changing units.
 */
@Composable
fun FlipClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val reducedMotion = LocalReducedMotion.current
    val animateFlaps = renderMode != ClockRenderMode.GALLERY_THUMBNAIL && !reducedMotion
    val (hh, mm, ss) = timerState.unitStrings()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (isThumb) 4.dp else 10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FlipUnitCard(value = hh, label = "HRS", isThumb = isThumb, animateFlap = animateFlaps, accent = false)
        FlipColon(isThumb = isThumb, active = timerState.isProtectionActive)
        FlipUnitCard(value = mm, label = "MIN", isThumb = isThumb, animateFlap = animateFlaps, accent = false)
        FlipColon(isThumb = isThumb, active = timerState.isProtectionActive)
        FlipUnitCard(
            value = ss,
            label = "SEC",
            isThumb = isThumb,
            animateFlap = animateFlaps,
            accent = timerState.isProtectionActive
        )
    }
}

@Composable
private fun FlipUnitCard(
    value: String,
    label: String,
    isThumb: Boolean,
    animateFlap: Boolean,
    accent: Boolean
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = RoundedCornerShape(if (isThumb) 10.dp else 18.dp),
            color = MavlyPianoBlack,
            border = BorderStroke(1.dp, MavlyPianoGlow),
            shadowElevation = if (isThumb) 2.dp else 6.dp
        ) {
            Box(
                modifier = Modifier
                    .width(if (isThumb) 34.dp else 72.dp)
                    .height(if (isThumb) 36.dp else 74.dp),
                contentAlignment = Alignment.Center
            ) {
                if (animateFlap) {
                    AnimatedContent(
                        targetState = value,
                        transitionSpec = {
                            (slideInVertically(tween(220)) { -it / 2 } + fadeIn(tween(180)))
                                .togetherWith(slideOutVertically(tween(220)) { it / 2 } + fadeOut(tween(140)))
                                .using(SizeTransform(clip = false))
                        },
                        label = "flip_$label"
                    ) { digit ->
                        Text(
                            text = digit,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isThumb) 15.sp else 32.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (accent) MavlySignatureRed else MavlyPureWhite
                        )
                    }
                } else {
                    Text(
                        text = value,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isThumb) 15.sp else 32.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (accent) MavlySignatureRed else MavlyPureWhite
                    )
                }

                // Mechanical center hinge groove
                HorizontalDivider(
                    modifier = Modifier.fillMaxWidth(),
                    thickness = if (isThumb) 1.dp else 1.5.dp,
                    color = MavlyDeepSlate
                )
            }
        }
        if (!isThumb) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp
                ),
                color = MavlyCoolGray
            )
        }
    }
}

@Composable
private fun FlipColon(isThumb: Boolean, active: Boolean) {
    Column(
        verticalArrangement = Arrangement.spacedBy(if (isThumb) 4.dp else 8.dp),
        modifier = Modifier.padding(bottom = if (isThumb) 0.dp else 16.dp)
    ) {
        repeat(2) {
            Box(
                modifier = Modifier
                    .size(if (isThumb) 3.dp else 5.dp)
                    .clip(CircleShape)
                    .background(if (active) MavlySignatureRed else MavlyCoolGray)
            )
        }
    }
}

/**
 * 08. Digital LED — Authentic 7-segment geometric display drawn via Canvas.
 */
@Composable
fun DigitalLedClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val chars = timerState.formattedHms.toList() // HH:MM:SS (8 chars)
    val litColor = MavlyDeepSlate
    val ghostColor = MavlySoftBorder
    val colonColor = if (timerState.isProtectionActive && timerState.seconds % 2L == 0L) {
        MavlySignatureRed
    } else if (timerState.isProtectionActive) {
        MavlyDeepSlate
    } else {
        MavlyCoolGray
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isThumb) 14.dp else 22.dp),
        color = MavlyGhostWhite,
        border = BorderStroke(1.dp, MavlySoftBorder)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isThumb) 44.dp else 94.dp)
                .padding(horizontal = if (isThumb) 10.dp else 22.dp, vertical = if (isThumb) 10.dp else 20.dp)
        ) {
            val totalSlots = 6f + 2f * 0.45f // 6 digits + 2 colons
            val unitW = size.width / (totalSlots * 1.25f)
            val gap = unitW * 0.28f
            val digitH = size.height
            var x = (size.width - (6f * unitW + 2f * (unitW * 0.4f) + 7f * gap)) / 2f

            chars.forEach { ch ->
                if (ch == ':') {
                    val colonW = unitW * 0.4f
                    val dotR = (unitW * 0.13f).coerceAtLeast(1.8f)
                    val cx = x + colonW / 2f
                    drawCircle(color = colonColor, radius = dotR, center = Offset(cx, digitH * 0.34f))
                    drawCircle(color = colonColor, radius = dotR, center = Offset(cx, digitH * 0.66f))
                    x += colonW + gap
                } else {
                    drawSevenSegmentDigit(
                        digit = ch.digitToIntOrNull() ?: 0,
                        topLeft = Offset(x, 0f),
                        digitSize = Size(unitW, digitH),
                        litColor = litColor,
                        ghostColor = ghostColor
                    )
                    x += unitW + gap
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSevenSegmentDigit(
    digit: Int,
    topLeft: Offset,
    digitSize: Size,
    litColor: Color,
    ghostColor: Color
) {
    // Bitmask order: a(top), b(top-right), c(bottom-right), d(bottom), e(bottom-left), f(top-left), g(middle)
    val masks = intArrayOf(
        0b1111110, // 0
        0b0110000, // 1
        0b1101101, // 2
        0b1111001, // 3
        0b0110011, // 4
        0b1011011, // 5
        0b1011111, // 6
        0b1110000, // 7
        0b1111111, // 8
        0b1111011  // 9
    )
    val mask = masks[digit.coerceIn(0, 9)]
    val t = (digitSize.width * 0.18f).coerceAtLeast(2.2f)
    val pad = t * 0.4f
    val halfH = digitSize.height / 2f
    val r = CornerRadius(t / 2f, t / 2f)

    fun segColor(bit: Int): Color = if ((mask and (1 shl bit)) != 0) litColor else ghostColor

    // a (top)
    drawRoundRect(
        color = segColor(6),
        topLeft = Offset(topLeft.x + t * 0.6f, topLeft.y),
        size = Size(digitSize.width - t * 1.2f, t),
        cornerRadius = r
    )
    // g (middle)
    drawRoundRect(
        color = segColor(0),
        topLeft = Offset(topLeft.x + t * 0.6f, topLeft.y + halfH - t / 2f),
        size = Size(digitSize.width - t * 1.2f, t),
        cornerRadius = r
    )
    // d (bottom)
    drawRoundRect(
        color = segColor(3),
        topLeft = Offset(topLeft.x + t * 0.6f, topLeft.y + digitSize.height - t),
        size = Size(digitSize.width - t * 1.2f, t),
        cornerRadius = r
    )
    val vertH = halfH - t - pad
    // f (top-left)
    drawRoundRect(
        color = segColor(1),
        topLeft = Offset(topLeft.x, topLeft.y + t * 0.7f),
        size = Size(t, vertH),
        cornerRadius = r
    )
    // b (top-right)
    drawRoundRect(
        color = segColor(5),
        topLeft = Offset(topLeft.x + digitSize.width - t, topLeft.y + t * 0.7f),
        size = Size(t, vertH),
        cornerRadius = r
    )
    // e (bottom-left)
    drawRoundRect(
        color = segColor(2),
        topLeft = Offset(topLeft.x, topLeft.y + halfH + pad * 0.6f),
        size = Size(t, vertH),
        cornerRadius = r
    )
    // c (bottom-right)
    drawRoundRect(
        color = segColor(4),
        topLeft = Offset(topLeft.x + digitSize.width - t, topLeft.y + halfH + pad * 0.6f),
        size = Size(t, vertH),
        cornerRadius = r
    )
}

/**
 * 11. Split Timer — Hours, minutes, and seconds in elevated tactile clay pedestals.
 */
@Composable
fun SplitTimerClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val (hh, mm, ss) = timerState.unitStrings()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (isThumb) 5.dp else 12.dp)
    ) {
        SplitPedestal(
            value = hh,
            label = "HOURS",
            isThumb = isThumb,
            highlight = false,
            modifier = Modifier.weight(1f)
        )
        SplitPedestal(
            value = mm,
            label = "MINUTES",
            isThumb = isThumb,
            highlight = false,
            modifier = Modifier.weight(1f)
        )
        SplitPedestal(
            value = ss,
            label = "SECONDS",
            isThumb = isThumb,
            highlight = timerState.isProtectionActive,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SplitPedestal(
    value: String,
    label: String,
    isThumb: Boolean,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(if (isThumb) 12.dp else 22.dp),
        color = if (highlight) MavlySignatureRedTint else MavlyPureWhite,
        border = BorderStroke(1.dp, if (highlight) MavlySignatureRedBorder else MavlySoftBorder),
        shadowElevation = if (isThumb) 2.dp else 6.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = if (isThumb) 8.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = TextStyle(
                    fontFamily = QuicksandFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 16.sp else 32.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = if (highlight) MavlySignatureRed else MavlyDeepSlate
            )
            if (!isThumb) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = label,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        letterSpacing = 1.1.sp
                    ),
                    color = MavlyCoolGray
                )
            }
        }
    }
}

/**
 * 15. Matrix — Structured 5x7 dot-matrix digital grid drawn cleanly on Canvas.
 */
@Composable
fun MatrixClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val chars = timerState.formattedHms.toList()
    val litColor = MavlyPianoBlack
    val offColor = MavlySoftBorder
    val accentColor = if (timerState.isProtectionActive) MavlySignatureRed else MavlyDeepSlate

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isThumb) 14.dp else 22.dp),
        color = MavlyPureWhite,
        border = BorderStroke(1.dp, MavlyInsetHighlight),
        shadowElevation = if (isThumb) 2.dp else 5.dp
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isThumb) 44.dp else 88.dp)
                .padding(horizontal = if (isThumb) 8.dp else 18.dp, vertical = if (isThumb) 8.dp else 18.dp)
        ) {
            val colsPerDigit = 5
            val rows = 7
            val totalCols = 6 * colsPerDigit + 2 * 2 + 7 // 6 digits + 2 colons (2 cols) + 7 spacer cols
            val cellSize = minOf(size.width / totalCols, size.height / rows)
            val totalW = totalCols * cellSize
            val startX = (size.width - totalW) / 2f
            val startY = (size.height - rows * cellSize) / 2f
            val dotRadius = cellSize * 0.34f

            var colOffset = 0
            chars.forEachIndexed { index, ch ->
                val isSecondsSection = index >= 6
                val activeDot = if (isSecondsSection) accentColor else litColor
                if (ch == ':') {
                    for (r in 0 until rows) {
                        val lit = r == 2 || r == 4
                        drawCircle(
                            color = if (lit) accentColor else offColor.copy(alpha = 0.45f),
                            radius = dotRadius,
                            center = Offset(
                                startX + (colOffset + 0.5f) * cellSize,
                                startY + (r + 0.5f) * cellSize
                            )
                        )
                    }
                    colOffset += 2
                } else {
                    val pattern = MATRIX_DIGITS[ch.digitToIntOrNull() ?: 0]
                    for (r in 0 until rows) {
                        val rowMask = pattern[r]
                        for (c in 0 until colsPerDigit) {
                            val isOn = (rowMask and (1 shl (colsPerDigit - 1 - c))) != 0
                            drawCircle(
                                color = if (isOn) activeDot else offColor.copy(alpha = 0.5f),
                                radius = dotRadius,
                                center = Offset(
                                    startX + (colOffset + c + 0.5f) * cellSize,
                                    startY + (r + 0.5f) * cellSize
                                )
                            )
                        }
                    }
                    colOffset += colsPerDigit + 1
                }
            }
        }
    }
}

private val MATRIX_DIGITS = arrayOf(
    intArrayOf(0b01110, 0b10001, 0b10011, 0b10101, 0b11001, 0b10001, 0b01110), // 0
    intArrayOf(0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110), // 1
    intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b01000, 0b10000, 0b11111), // 2
    intArrayOf(0b11110, 0b00001, 0b00001, 0b01110, 0b00001, 0b00001, 0b11110), // 3
    intArrayOf(0b00010, 0b00110, 0b01010, 0b10010, 0b11111, 0b00010, 0b00010), // 4
    intArrayOf(0b11111, 0b10000, 0b11110, 0b00001, 0b00001, 0b10001, 0b01110), // 5
    intArrayOf(0b00110, 0b01000, 0b10000, 0b11110, 0b10001, 0b10001, 0b01110), // 6
    intArrayOf(0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000), // 7
    intArrayOf(0b01110, 0b10001, 0b10001, 0b01110, 0b10001, 0b10001, 0b01110), // 8
    intArrayOf(0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b00010, 0b01100)  // 9
)

/**
 * 20. Executive — Refined luxury dashboard-style countdown with telemetry bezel.
 */
@Composable
fun ExecutiveClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val progress = rememberAnimatedProgress(timerState.progressFraction, renderMode)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isThumb) 14.dp else 24.dp),
        color = MavlyPureWhite,
        border = BorderStroke(1.dp, MavlySoftBorder),
        shadowElevation = if (isThumb) 2.dp else 6.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Piano Black Executive Telemetry Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MavlyPianoBlack)
                    .padding(horizontal = if (isThumb) 8.dp else 16.dp, vertical = if (isThumb) 4.dp else 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isThumb) "EXEC" else "OXAM EXECUTIVE",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = if (isThumb) 8.sp else 10.sp,
                        letterSpacing = 1.4.sp
                    ),
                    color = MavlyPureWhite
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (timerState.isProtectionActive) MavlySignatureRed else MavlyCoolGray)
                    )
                    Text(
                        text = timerState.statusLabel,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isThumb) 7.sp else 9.sp
                        ),
                        color = MavlyPureWhite
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isThumb) 8.dp else 18.dp, vertical = if (isThumb) 8.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = timerState.formattedHms,
                    style = TextStyle(
                        fontFamily = QuicksandFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isThumb) 19.sp else 40.sp,
                        letterSpacing = 1.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MavlyDeepSlate,
                    maxLines = 1
                )

                if (!isThumb) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PROGRESS ${timerState.progressPercentInt}%",
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp
                            ),
                            color = MavlyCoolGray
                        )
                        Text(
                            text = if (timerState.isStrictMode) "STRICT LOCK" else "STANDARD",
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = if (timerState.isStrictMode) MavlySignatureRed else MavlyDeepSlate
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                } else {
                    Spacer(modifier = Modifier.height(5.dp))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isThumb) 3.dp else 5.dp)
                        .clip(CircleShape)
                        .background(MavlyGhostWhite)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (timerState.isProtectionActive) progress.coerceAtLeast(0.04f) else 0.12f)
                            .height(if (isThumb) 3.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (timerState.isProtectionActive) MavlySignatureRed else MavlyDeepSlate)
                    )
                }
            }
        }
    }
}
