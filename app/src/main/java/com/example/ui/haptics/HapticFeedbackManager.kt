package com.example.ui.haptics

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

enum class OxamHapticType {
    TOGGLE,
    BUTTON_CLICK,
    STEP_TICK,
    CONFIRM,
    ALERT
}

/**
 * Centralized tactile feedback controller for Oxam's minimalist UI.
 * Uses Android's system [View.performHapticFeedback] (and Compose [HapticFeedback] fallback)
 * so toggle switches and primary buttons feel crisp without requiring extra OS permissions.
 */
@Stable
class HapticFeedbackManager(
    private val view: View? = null,
    private val composeHaptic: HapticFeedback? = null,
    var isEnabled: Boolean = true
) {
    var lastEvent: OxamHapticType? = null
        private set
    var dispatchCount: Int = 0
        private set

    fun triggerToggle() = dispatch(OxamHapticType.TOGGLE)

    fun triggerClick() = dispatch(OxamHapticType.BUTTON_CLICK)

    fun triggerStepTick() = dispatch(OxamHapticType.STEP_TICK)

    fun triggerConfirm() = dispatch(OxamHapticType.CONFIRM)

    fun triggerAlert() = dispatch(OxamHapticType.ALERT)

    fun dispatch(type: OxamHapticType) {
        if (!isEnabled) return
        lastEvent = type
        dispatchCount += 1

        val performedOnView = view?.let { targetView ->
            val constant = resolveAndroidConstant(type)
            runCatching {
                targetView.performHapticFeedback(constant)
            }.getOrDefault(false)
        } ?: false

        if (!performedOnView) {
            composeHaptic?.let { haptic ->
                val composeType = when (type) {
                    OxamHapticType.ALERT, OxamHapticType.CONFIRM -> HapticFeedbackType.LongPress
                    OxamHapticType.TOGGLE, OxamHapticType.BUTTON_CLICK, OxamHapticType.STEP_TICK ->
                        HapticFeedbackType.TextHandleMove
                }
                runCatching { haptic.performHapticFeedback(composeType) }
            }
        }
    }

    internal fun resolveAndroidConstant(type: OxamHapticType): Int {
        return when (type) {
            OxamHapticType.TOGGLE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    HapticFeedbackConstants.TOGGLE_ON
                } else {
                    HapticFeedbackConstants.CLOCK_TICK
                }
            }
            OxamHapticType.BUTTON_CLICK -> {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
            OxamHapticType.STEP_TICK -> {
                HapticFeedbackConstants.CLOCK_TICK
            }
            OxamHapticType.CONFIRM -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CONFIRM
                } else {
                    HapticFeedbackConstants.VIRTUAL_KEY
                }
            }
            OxamHapticType.ALERT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.REJECT
                } else {
                    HapticFeedbackConstants.LONG_PRESS
                }
            }
        }
    }
}

val LocalHapticFeedbackManager = staticCompositionLocalOf<HapticFeedbackManager> {
    HapticFeedbackManager()
}

@Composable
fun rememberHapticFeedbackManager(enabled: Boolean = true): HapticFeedbackManager {
    val view = LocalView.current
    val composeHaptic = LocalHapticFeedback.current
    return remember(view, composeHaptic, enabled) {
        HapticFeedbackManager(
            view = view,
            composeHaptic = composeHaptic,
            isEnabled = enabled
        )
    }
}
