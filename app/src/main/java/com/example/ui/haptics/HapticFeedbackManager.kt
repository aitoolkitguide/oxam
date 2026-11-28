package com.example.ui.haptics

import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

class HapticFeedbackManager(
    private val view: View,
    private val composeHaptics: HapticFeedback
) {
    fun triggerClick() {
        runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }.onFailure {
            composeHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun triggerToggle(enabled: Boolean) {
        val constant = if (enabled) {
            HapticFeedbackConstants.CONTEXT_CLICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        runCatching {
            view.performHapticFeedback(constant)
        }.onFailure {
            composeHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun triggerStepTick() {
        runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun triggerConfirm() {
        runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }.onFailure {
            composeHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun triggerAlert() {
        runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        }.onFailure {
            composeHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}

val LocalHapticFeedbackManager = staticCompositionLocalOf<HapticFeedbackManager?> { null }
val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
fun rememberReducedMotionPreference(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
        scale == 0f
    }
}

@Composable
fun rememberHapticFeedbackManager(): HapticFeedbackManager {
    val view = LocalView.current
    val composeHaptics = LocalHapticFeedback.current
    return remember(view, composeHaptics) {
        HapticFeedbackManager(view = view, composeHaptics = composeHaptics)
    }
}

@Composable
fun ProvideOxamHaptics(content: @Composable () -> Unit) {
    val manager = rememberHapticFeedbackManager()
    val reducedMotion = rememberReducedMotionPreference()
    CompositionLocalProvider(
        LocalHapticFeedbackManager provides manager,
        LocalReducedMotion provides reducedMotion
    ) {
        content()
    }
}
