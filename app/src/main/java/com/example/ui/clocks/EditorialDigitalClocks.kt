package com.example.ui.clocks

import androidx.compose.foundation.BorderStroke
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
import com.example.ui.theme.MavlyPianoGlow
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.QuicksandFontFamily

/**
 * 01. Signature — Large luxury editorial typography with precision second accent.
 */
@Composable
fun SignatureClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val (hh, mm, ss) = timerState.unitStrings()
    val progress = rememberAnimatedProgress(timerState.progressFraction, renderMode)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!isThumb) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (timerState.isProtectionActive) MavlySignatureRed else MavlyCoolGray)
                )
                Text(
                    text = "OXAM SIGNATURE",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 1.6.sp
                    ),
                    color = MavlyCoolGray
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "$hh:$mm",
                style = TextStyle(
                    fontFamily = QuicksandFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 25.sp else 54.sp,
                    letterSpacing = (-1.5).sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MavlyDeepSlate,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(if (isThumb) 3.dp else 6.dp))
            Text(
                text = ss,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 13.sp else 24.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = if (timerState.isProtectionActive) MavlySignatureRed else MavlyCoolGray,
                modifier = Modifier.padding(bottom = if (isThumb) 2.dp else 7.dp),
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.height(if (isThumb) 6.dp else 12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth(if (isThumb) 0.78f else 0.72f)
                .height(if (isThumb) 3.dp else 4.dp)
                .clip(CircleShape)
                .background(MavlySoftBorder)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (timerState.isProtectionActive) progress.coerceAtLeast(0.03f) else 0f)
                    .height(if (isThumb) 3.dp else 4.dp)
                    .clip(CircleShape)
                    .background(if (timerState.isDegraded) MavlySignatureRed else MavlyPianoBlack)
            )
        }
    }
}

/**
 * 02. Minimal — Clean, understated digital countdown with calm architectural restraint.
 */
@Composable
fun MinimalClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val progress = rememberAnimatedProgress(timerState.progressFraction, renderMode)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (isThumb) 4.dp else 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = timerState.formattedHms,
            style = TextStyle(
                fontFamily = NunitoFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = if (isThumb) 22.sp else 46.sp,
                letterSpacing = if (isThumb) 1.sp else 2.5.sp,
                fontFeatureSettings = "tnum"
            ),
            color = MavlyDeepSlate,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(if (isThumb) 4.dp else 10.dp))
        HorizontalDivider(
            modifier = Modifier.fillMaxWidth(if (isThumb) 0.5f else 0.4f),
            thickness = 1.dp,
            color = MavlySoftBorder
        )
        Spacer(modifier = Modifier.height(if (isThumb) 4.dp else 8.dp))
        Text(
            text = if (timerState.isProtectionActive) {
                "${timerState.progressPercentInt}% ELAPSED"
            } else {
                "STILLNESS READY"
            },
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = if (isThumb) 8.sp else 10.sp,
                letterSpacing = 1.4.sp
            ),
            color = if (timerState.isProtectionActive && progress > 0f) MavlyDeepSlate else MavlyCoolGray,
            maxLines = 1
        )
    }
}

/**
 * 04. Dark Luxe — Deep piano black monolith with crisp white numerals and red accent.
 */
@Composable
fun DarkLuxeClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val progress = rememberAnimatedProgress(timerState.progressFraction, renderMode)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isThumb) 16.dp else 24.dp),
        color = MavlyPianoBlack,
        border = BorderStroke(1.dp, MavlyPianoGlow),
        shadowElevation = if (isThumb) 2.dp else 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isThumb) 10.dp else 20.dp, vertical = if (isThumb) 10.dp else 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isThumb) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NOIR EDITION",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            letterSpacing = 1.6.sp
                        ),
                        color = MavlyCoolGray
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (timerState.isProtectionActive) MavlySignatureRed else MavlyCoolGray)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            Text(
                text = timerState.formattedHms,
                style = TextStyle(
                    fontFamily = QuicksandFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 20.sp else 44.sp,
                    letterSpacing = 1.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MavlyPureWhite,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(if (isThumb) 6.dp else 12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isThumb) 2.dp else 3.dp)
                    .clip(CircleShape)
                    .background(MavlyDeepSlate)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (timerState.isProtectionActive) progress.coerceAtLeast(0.05f) else 0.14f)
                        .height(if (isThumb) 2.dp else 3.dp)
                        .clip(CircleShape)
                        .background(MavlySignatureRed)
                )
            }
        }
    }
}

/**
 * 13. Swiss Minimal — Watch-inspired precision typography with railway index marks.
 */
@Composable
fun SwissMinimalClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL
    val (hh, mm, ss) = timerState.unitStrings()
    val secondFraction = (timerState.seconds.toFloat() / 60f).coerceIn(0f, 1f)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Upper Swiss railway tick bar
        Row(
            modifier = Modifier.fillMaxWidth(if (isThumb) 0.88f else 0.78f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tickCount = if (isThumb) 9 else 15
            for (i in 0 until tickCount) {
                val isMajor = i % 3 == 0
                Box(
                    modifier = Modifier
                        .width(if (isMajor) 2.dp else 1.dp)
                        .height(if (isThumb) (if (isMajor) 6.dp else 3.dp) else (if (isMajor) 9.dp else 5.dp))
                        .background(if (isMajor) MavlyDeepSlate else MavlySoftBorder)
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isThumb) 5.dp else 10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            SwissUnitBlock(value = hh, unit = "HR", isThumb = isThumb, accent = false)
            Text(
                text = ":",
                style = TextStyle(
                    fontFamily = QuicksandFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 16.sp else 30.sp
                ),
                color = MavlyCoolGray,
                modifier = Modifier.padding(horizontal = if (isThumb) 2.dp else 6.dp)
            )
            SwissUnitBlock(value = mm, unit = "MIN", isThumb = isThumb, accent = false)
            Text(
                text = ":",
                style = TextStyle(
                    fontFamily = QuicksandFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 16.sp else 30.sp
                ),
                color = MavlyCoolGray,
                modifier = Modifier.padding(horizontal = if (isThumb) 2.dp else 6.dp)
            )
            SwissUnitBlock(value = ss, unit = "SEC", isThumb = isThumb, accent = timerState.isProtectionActive)
        }

        Spacer(modifier = Modifier.height(if (isThumb) 5.dp else 10.dp))

        // Swiss second sweep indicator bar
        Box(
            modifier = Modifier
                .fillMaxWidth(if (isThumb) 0.88f else 0.78f)
                .height(2.dp)
                .background(MavlySoftBorder)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (timerState.isProtectionActive) secondFraction.coerceAtLeast(0.04f) else 0.04f)
                    .height(2.dp)
                    .background(MavlySignatureRed)
            )
        }
    }
}

@Composable
private fun SwissUnitBlock(
    value: String,
    unit: String,
    isThumb: Boolean,
    accent: Boolean
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = TextStyle(
                fontFamily = QuicksandFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (isThumb) 19.sp else 38.sp,
                fontFeatureSettings = "tnum"
            ),
            color = if (accent) MavlySignatureRed else MavlyDeepSlate,
            maxLines = 1
        )
        if (!isThumb) {
            Text(
                text = unit,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp
                ),
                color = MavlyCoolGray
            )
        }
    }
}

/**
 * 18. Mono — Monospaced engineering typography with precision alignment frame.
 */
@Composable
fun MonoClock(
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val isThumb = renderMode == ClockRenderMode.GALLERY_THUMBNAIL

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isThumb) 14.dp else 20.dp),
        color = MavlyGhostWhite,
        border = BorderStroke(1.dp, MavlySoftBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isThumb) 8.dp else 18.dp, vertical = if (isThumb) 10.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isThumb) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "T-MINUS",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            letterSpacing = 1.2.sp
                        ),
                        color = MavlyCoolGray
                    )
                    Text(
                        text = if (timerState.isProtectionActive) "[LOCKED]" else "[STANDBY]",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = if (timerState.isProtectionActive) MavlySignatureRed else MavlyDeepSlate
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Text(
                text = timerState.formattedHms,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isThumb) 19.sp else 38.sp,
                    letterSpacing = if (isThumb) 0.5.sp else 2.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MavlyDeepSlate,
                maxLines = 1
            )

            if (!isThumb) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (timerState.isProtectionActive) MavlySignatureRedTint else MavlyPureWhite,
                    border = BorderStroke(
                        1.dp,
                        if (timerState.isProtectionActive) MavlySignatureRedBorder else MavlySoftBorder
                    )
                ) {
                    Text(
                        text = "${timerState.progressPercentInt}% COMPLETE • ${timerState.safeRemainingSeconds}S REMAINING",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp
                        ),
                        color = if (timerState.isProtectionActive) MavlySignatureRed else MavlyCoolGray,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
