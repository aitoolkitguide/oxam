package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val OxamClayColorScheme = lightColorScheme(
    primary = MavlyPianoBlack,
    onPrimary = MavlyPureWhite,
    primaryContainer = MavlyGhostWhite,
    onPrimaryContainer = MavlyDeepSlate,
    secondary = MavlyDeepSlate,
    onSecondary = MavlyPureWhite,
    secondaryContainer = MavlySlateTint,
    onSecondaryContainer = MavlyDeepSlate,
    tertiary = MavlySignatureRed,
    onTertiary = MavlyPureWhite,
    tertiaryContainer = MavlySignatureRedTint,
    onTertiaryContainer = MavlySignatureRed,
    background = MavlyGhostWhite,
    onBackground = MavlyDeepSlate,
    surface = MavlyPureWhite,
    onSurface = MavlyDeepSlate,
    surfaceVariant = MavlyGhostWhite,
    onSurfaceVariant = MavlyCoolGray,
    outline = MavlySoftBorder,
    outlineVariant = MavlySoftBorder,
    error = MavlySignatureRed,
    onError = MavlyPureWhite
)

@Composable
fun OxamTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = Color.Transparent.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = Color.Transparent.toArgb()
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = true
                    isAppearanceLightNavigationBars = true
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = OxamClayColorScheme,
        typography = OxamTypography,
        content = content
    )
}
