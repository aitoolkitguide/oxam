package com.example.ui.haptics

import android.content.Context
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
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
    private val context: Context,
    private val view: View?,
    private val composeHaptics: HapticFeedback?,
    var isUserHapticsEnabled: Boolean = true
) {

    private fun isHapticsAllowed(): Boolean {
        if (!isUserHapticsEnabled) return false
        val systemHapticsEnabled = runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1
            ) != 0
        }.getOrDefault(true)
        if (!systemHapticsEnabled) return false

        val hasVibrator = runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.hasVibrator() ?: true
        }.getOrDefault(true)

        return hasVibrator
    }

    private fun performNativeFeedback(constant: Int, fallbackType: HapticFeedbackType? = null) {
        if (!isHapticsAllowed()) return
        val performed = runCatching {
            view?.performHapticFeedback(constant) ?: false
        }.getOrDefault(false)

        if (!performed && fallbackType != null && composeHaptics != null) {
            runCatching {
                composeHaptics?.performHapticFeedback(fallbackType)
            }
        }
    }

    /**
     * Light selection feedback for bottom navigation tabs, clock card previews, and list items.
     */
    fun triggerSelection() {
        performNativeFeedback(
            HapticFeedbackConstants.CLOCK_TICK,
            HapticFeedbackType.TextHandleMove
        )
    }

    /**
     * Standard button press feedback.
     */
    fun triggerClick() {
        performNativeFeedback(
            HapticFeedbackConstants.KEYBOARD_TAP,
            HapticFeedbackType.TextHandleMove
        )
    }

    /**
     * Standard button press feedback alias.
     */
    fun triggerStandardButton() {
        triggerClick()
    }

    /**
     * Tactile feedback for on/off switch and toggle controls.
     */
    fun triggerToggle(enabled: Boolean) {
        val constant = if (enabled) {
            HapticFeedbackConstants.CONTEXT_CLICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        performNativeFeedback(constant, HapticFeedbackType.TextHandleMove)
    }

    /**
     * Discrete mechanical step tick for duration presets, slider steps, and gallery browsing.
     */
    fun triggerStepTick() {
        performNativeFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /**
     * Checkbox selection / deselection feedback for apps in discovery or My Apps.
     */
    fun triggerAppSelection(selected: Boolean) {
        val constant = if (selected) {
            HapticFeedbackConstants.CONTEXT_CLICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        performNativeFeedback(constant, HapticFeedbackType.TextHandleMove)
    }

    /**
     * Confirmation feedback for primary actions (Save My Clock, custom duration apply, add apps).
     */
    fun triggerConfirm() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        performNativeFeedback(constant, HapticFeedbackType.LongPress)
    }

    /**
     * Success feedback alias for completing significant actions.
     */
    fun triggerSuccess() {
        triggerConfirm()
    }

    /**
     * Subtle tactile feedback when an app is removed from the protected list.
     */
    fun triggerRemoveApp() {
        performNativeFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackType.TextHandleMove)
    }

    /**
     * Distinct tactile pattern for starting or stopping a protection session.
     */
    fun triggerProtectionToggle(starting: Boolean) {
        if (starting) {
            triggerConfirm()
        } else {
            performNativeFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackType.TextHandleMove)
        }
    }

    /**
     * Emergency unlock and strict mode challenge feedback.
     */
    fun triggerEmergencyUnlock(success: Boolean) {
        if (success) triggerConfirm() else triggerAlert()
    }

    /**
     * Warning, error, or reject feedback for invalid duration or incorrect challenge phrases.
     */
    fun triggerAlert() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        performNativeFeedback(constant, HapticFeedbackType.LongPress)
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
fun rememberHapticFeedbackManager(hapticsEnabled: Boolean = true): HapticFeedbackManager {
    val context = LocalContext.current
    val view = LocalView.current
    val composeHaptics = LocalHapticFeedback.current
    return remember(context, view, composeHaptics, hapticsEnabled) {
        HapticFeedbackManager(
            context = context.applicationContext,
            view = view,
            composeHaptics = composeHaptics,
            isUserHapticsEnabled = hapticsEnabled
        )
    }
}

@Composable
fun ProvideOxamHaptics(
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val manager = rememberHapticFeedbackManager(hapticsEnabled = hapticsEnabled)
    val reducedMotion = rememberReducedMotionPreference()
    CompositionLocalProvider(
        LocalHapticFeedbackManager provides manager,
        LocalReducedMotion provides reducedMotion
    ) {
        content()
    }
}
