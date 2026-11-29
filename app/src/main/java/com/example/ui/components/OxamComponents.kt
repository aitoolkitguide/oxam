package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.platform.app_discovery.InstalledAppDiscoveryManager
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.haptics.LocalReducedMotion
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyInsetHighlight
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySlateTint
import com.example.ui.theme.MavlySoftBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun OxamOfficialLogo(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.oxam),
        contentDescription = stringResource(R.string.cd_oxam_logo),
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size)
    )
}

@Composable
fun ClayCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    containerColor: Color = MavlyPureWhite,
    borderColor: Color = MavlySoftBorder,
    elevation: Dp = 8.dp,
    contentPadding: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    val clickableModifier = if (onClick != null) {
        modifier
            .clip(RoundedCornerShape(cornerRadius))
            .clickable {
                haptics?.triggerClick()
                onClick()
            }
    } else {
        modifier
    }

    val insetHighlightBrush = Brush.verticalGradient(
        colors = listOf(MavlyInsetHighlight, borderColor)
    )

    Surface(
        modifier = clickableModifier,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(
            width = 1.dp,
            brush = if (containerColor == MavlyPureWhite) {
                insetHighlightBrush
            } else {
                Brush.linearGradient(listOf(borderColor, borderColor))
            }
        ),
        shadowElevation = elevation,
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = if (containerColor == MavlyPureWhite) {
                        Brush.verticalGradient(
                            colors = listOf(
                                MavlyPureWhite,
                                MavlyPureWhite,
                                MavlyGhostWhite
                            )
                        )
                    } else {
                        Brush.linearGradient(listOf(containerColor, containerColor))
                    }
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

@Composable
fun OxamPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val haptics = LocalHapticFeedbackManager.current
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 120),
        label = "primaryBtnScale"
    )

    Button(
        onClick = {
            haptics?.triggerClick()
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MavlyPianoBlack,
            contentColor = MavlyPureWhite,
            disabledContainerColor = MavlySoftBorder,
            disabledContentColor = MavlyCoolGray
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 5.dp,
            pressedElevation = 1.dp,
            disabledElevation = 0.dp
        )
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun OxamSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val haptics = LocalHapticFeedbackManager.current
    OutlinedButton(
        onClick = {
            haptics?.triggerClick()
            onClick()
        },
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, MavlySoftBorder)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MavlyDeepSlate,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MavlyDeepSlate
        )
    }
}

@Composable
fun OxamStatusBadge(
    text: String,
    isAccent: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isAccent) MavlySignatureRedTint else MavlySlateTint,
        border = BorderStroke(1.dp, if (isAccent) MavlySignatureRedBorder else MavlySoftBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isAccent) MavlySignatureRed else MavlyCoolGray)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = if (isAccent) MavlySignatureRed else MavlyDeepSlate,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun RealAppIcon(
    packageName: String,
    appName: String,
    size: Dp = 44.dp
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            InstalledAppDiscoveryManager.loadAppIconBitmap(context, packageName)
        }
    }

    val loaded = bitmap
    if (loaded != null) {
        Surface(
            modifier = Modifier.size(size),
            shape = RoundedCornerShape(14.dp),
            color = MavlyGhostWhite,
            border = BorderStroke(1.dp, MavlySoftBorder)
        ) {
            Image(
                bitmap = loaded,
                contentDescription = "$appName icon",
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(4.dp)
            )
        }
    } else {
        Surface(
            modifier = Modifier.size(size),
            shape = RoundedCornerShape(14.dp),
            color = MavlyGhostWhite,
            border = BorderStroke(1.dp, MavlySoftBorder)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = appName.firstOrNull()?.uppercase() ?: "A",
                    style = MaterialTheme.typography.titleMedium,
                    color = MavlyDeepSlate,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun MetricMiniTile(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MavlyPureWhite,
        border = BorderStroke(1.dp, if (highlight) MavlySignatureRedBorder else MavlySoftBorder),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (highlight) MavlySignatureRed else MavlyCoolGray
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MavlyDeepSlate,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PermissionChecklistChip(
    label: String,
    granted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (granted) MavlyGhostWhite else MavlySignatureRedTint,
        border = BorderStroke(1.dp, if (granted) MavlySoftBorder else MavlySignatureRedBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (granted) MavlyDeepSlate else MavlySignatureRed
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) MavlyDeepSlate else MavlySignatureRed
            )
        }
    }
}

fun formatCountdownSeconds(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hrs = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return String.format(java.util.Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
}
