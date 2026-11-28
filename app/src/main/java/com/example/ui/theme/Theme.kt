package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OxamLightColorScheme = lightColorScheme(
    primary = MavlySignatureRed,
    onPrimary = MavlyPureWhite,
    primaryContainer = MavlySignatureRedTint,
    onPrimaryContainer = MavlySignatureRed,
    secondary = MavlyPianoBlack,
    onSecondary = MavlyPureWhite,
    secondaryContainer = MavlyGhostWhite,
    onSecondaryContainer = MavlyDeepSlate,
    tertiary = MavlyDeepSlate,
    onTertiary = MavlyPureWhite,
    tertiaryContainer = MavlySlateTint,
    onTertiaryContainer = MavlyDeepSlate,
    background = MavlyGhostWhite,
    onBackground = MavlyDeepSlate,
    surface = MavlyPureWhite,
    onSurface = MavlyDeepSlate,
    surfaceVariant = MavlyGhostWhite,
    onSurfaceVariant = MavlyCoolGray,
    outline = MavlySoftBorder,
    outlineVariant = MavlyCoolGray,
    error = MavlySignatureRed,
    onError = MavlyPureWhite,
    errorContainer = MavlySignatureRedTint,
    onErrorContainer = MavlySignatureRed
)

val OxamShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun OxamTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OxamLightColorScheme,
        typography = OxamTypography,
        shapes = OxamShapes,
        content = content
    )
}
