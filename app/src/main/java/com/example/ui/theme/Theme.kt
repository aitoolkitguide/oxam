package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OxamDarkColorScheme = darkColorScheme(
    primary = OxamEmerald,
    onPrimary = OxamOnEmerald,
    primaryContainer = OxamEmeraldDim,
    onPrimaryContainer = OxamEmerald,
    secondary = OxamWhite,
    onSecondary = OxamObsidian,
    secondaryContainer = OxamCharcoalElevated,
    onSecondaryContainer = OxamWhite,
    tertiary = OxamCrimson,
    onTertiary = OxamOnCrimson,
    tertiaryContainer = OxamCrimsonDim,
    onTertiaryContainer = OxamCrimson,
    background = OxamObsidian,
    onBackground = OxamWhite,
    surface = OxamCharcoal,
    onSurface = OxamWhite,
    surfaceVariant = OxamSurfaceSubtle,
    onSurfaceVariant = OxamMutedGrey,
    outline = OxamHairline,
    outlineVariant = OxamSubtleGrey,
    error = OxamCrimson,
    onError = OxamOnCrimson,
    errorContainer = OxamCrimsonDim,
    onErrorContainer = OxamCrimson
)

val OxamShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun OxamTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OxamDarkColorScheme,
        typography = OxamTypography,
        shapes = OxamShapes,
        content = content
    )
}
