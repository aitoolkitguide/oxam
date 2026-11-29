package com.example.ui.clocks

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.clock.ClockRenderMode
import com.example.clock.ClockTimerState
import com.example.ui.haptics.LocalReducedMotion

@Composable
fun rememberIsLifecycleResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isResumed
}

@Composable
fun rememberClockMotionEnabled(
    renderMode: ClockRenderMode,
    timerState: ClockTimerState
): Boolean {
    if (renderMode == ClockRenderMode.GALLERY_THUMBNAIL) return false
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion) return false
    val isResumed = rememberIsLifecycleResumed()
    if (!isResumed) return false
    return timerState.isProtectionActive || renderMode == ClockRenderMode.LIVE_PREVIEW
}

@Composable
fun rememberAnimatedProgress(
    targetProgress: Float,
    renderMode: ClockRenderMode
): Float {
    val reducedMotion = LocalReducedMotion.current
    val animate = renderMode != ClockRenderMode.GALLERY_THUMBNAIL && !reducedMotion
    val value by animateFloatAsState(
        targetValue = targetProgress.coerceIn(0f, 1f),
        animationSpec = if (animate) tween(durationMillis = 450) else snap(),
        label = "clockProgress"
    )
    return value
}

fun ClockTimerState.unitStrings(): Triple<String, String, String> {
    return Triple(
        String.format(java.util.Locale.US, "%02d", hours.coerceIn(0L, 99L)),
        String.format(java.util.Locale.US, "%02d", minutes.coerceIn(0L, 59L)),
        String.format(java.util.Locale.US, "%02d", seconds.coerceIn(0L, 59L))
    )
}
