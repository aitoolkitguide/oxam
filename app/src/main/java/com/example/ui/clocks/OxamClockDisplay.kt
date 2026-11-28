package com.example.ui.clocks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.clock.ClockRenderMode
import com.example.clock.ClockStyleId
import com.example.clock.ClockTimerState

@Composable
fun OxamClockDisplay(
    style: ClockStyleId,
    timerState: ClockTimerState,
    renderMode: ClockRenderMode,
    modifier: Modifier = Modifier
) {
    val accessibleSummary = "${style.displayName} clock, ${timerState.statusLabel}, ${timerState.formattedHms} remaining"
    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("clock_display_${style.id}")
            .semantics(mergeDescendants = true) {
                contentDescription = accessibleSummary
            },
        contentAlignment = Alignment.Center
    ) {
        when (style) {
            ClockStyleId.SIGNATURE -> SignatureClock(timerState, renderMode)
            ClockStyleId.MINIMAL -> MinimalClock(timerState, renderMode)
            ClockStyleId.RADIAL -> RadialClock(timerState, renderMode)
            ClockStyleId.DARK_LUXE -> DarkLuxeClock(timerState, renderMode)
            ClockStyleId.FLIP_CLOCK -> FlipClock(timerState, renderMode)
            ClockStyleId.ORBIT -> OrbitClock(timerState, renderMode)
            ClockStyleId.CHRONOGRAPH -> ChronographClock(timerState, renderMode)
            ClockStyleId.DIGITAL_LED -> DigitalLedClock(timerState, renderMode)
            ClockStyleId.GLASS_DIAL -> GlassDialClock(timerState, renderMode)
            ClockStyleId.CLAY_CLOCK -> ClayClock(timerState, renderMode)
            ClockStyleId.SPLIT_TIMER -> SplitTimerClock(timerState, renderMode)
            ClockStyleId.GRADIENT_ARC -> GradientArcClock(timerState, renderMode)
            ClockStyleId.SWISS_MINIMAL -> SwissMinimalClock(timerState, renderMode)
            ClockStyleId.PULSE -> PulseClock(timerState, renderMode)
            ClockStyleId.MATRIX -> MatrixClock(timerState, renderMode)
            ClockStyleId.AURORA -> AuroraClock(timerState, renderMode)
            ClockStyleId.ANALOG -> AnalogClock(timerState, renderMode)
            ClockStyleId.MONO -> MonoClock(timerState, renderMode)
            ClockStyleId.ORBIT_PRO -> OrbitProClock(timerState, renderMode)
            ClockStyleId.EXECUTIVE -> ExecutiveClock(timerState, renderMode)
        }
    }
}
