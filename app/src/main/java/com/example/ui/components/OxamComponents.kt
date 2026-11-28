package com.example.ui.components

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.OxamMainTab
import com.example.platform.app_discovery.InstalledAppDiscoveryManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySlateTint
import com.example.ui.theme.MavlySoftBorder

@Composable
fun rememberReducedMotion(): Boolean {
    return remember {
        runCatching { !ValueAnimator.areAnimatorsEnabled() }.getOrDefault(false)
    }
}

/**
 * Centered responsive canvas on Ghost White (#F9FAFB) for Mavly Claymorphism UI.
 */
@Composable
fun OxamScreenFrame(
    modifier: Modifier = Modifier,
    glowColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    @Suppress("UNUSED_VARIABLE")
    val ignored = glowColor
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MavlyGhostWhite),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp),
            content = content
        )
    }
}

/**
 * Softly inflated 3D Claymorphism surface with layered soft outer shadows,
 * subtle top-left inner highlight, and soft bottom-right inner contour.
 */
@Composable
fun ClayCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    containerColor: Color = MavlyPureWhite,
    borderColor: Color = MavlySoftBorder,
    shadowColor: Color = MavlyDeepSlate.copy(alpha = 0.09f),
    innerHighlightAlpha: Float = 0.85f,
    innerShadeAlpha: Float = 0.04f,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed && enabled && !reducedMotion) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.7f),
        label = "clay_card_scale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clayOuterShadow(
                cornerRadius = cornerRadius,
                shadowColor = shadowColor,
                ambientBlur = 22.dp,
                ambientOffsetY = 10.dp,
                contactBlur = 8.dp,
                contactOffsetY = 3.dp
            )
            .clip(shape)
            .background(containerColor, shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .drawWithContent {
                drawContent()
                val cr = cornerRadius.toPx()
                val strokePx = 1.6.dp.toPx()
                val inset = strokePx / 2f
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = innerHighlightAlpha),
                            Color.Transparent
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width * 0.65f, size.height * 0.65f)
                    ),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(cr, cr),
                    style = Stroke(width = strokePx)
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            MavlyDeepSlate.copy(alpha = innerShadeAlpha)
                        ),
                        start = Offset(size.width * 0.35f, size.height * 0.35f),
                        end = Offset(size.width, size.height)
                    ),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(cr, cr),
                    style = Stroke(width = strokePx)
                )
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        content = content
    )
}

fun Modifier.clayOuterShadow(
    cornerRadius: Dp = 28.dp,
    shadowColor: Color = MavlyDeepSlate.copy(alpha = 0.08f),
    ambientBlur: Dp = 22.dp,
    ambientOffsetY: Dp = 10.dp,
    contactBlur: Dp = 8.dp,
    contactOffsetY: Dp = 3.dp
): Modifier = drawBehind {
    val radiusPx = cornerRadius.toPx()
    drawIntoCanvas { canvas ->
        val ambientPaint = Paint().also { p ->
            val fw = p.asFrameworkPaint()
            fw.isAntiAlias = true
            fw.color = shadowColor.toArgb()
            val blurPx = ambientBlur.toPx().coerceAtLeast(1f)
            fw.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(
            left = 0f,
            top = ambientOffsetY.toPx(),
            right = size.width,
            bottom = size.height + ambientOffsetY.toPx(),
            radiusX = radiusPx,
            radiusY = radiusPx,
            paint = ambientPaint
        )

        val contactPaint = Paint().also { p ->
            val fw = p.asFrameworkPaint()
            fw.isAntiAlias = true
            fw.color = shadowColor.copy(alpha = (shadowColor.alpha * 0.7f).coerceIn(0f, 1f)).toArgb()
            val blurPx = contactBlur.toPx().coerceAtLeast(1f)
            fw.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(
            left = 0f,
            top = contactOffsetY.toPx(),
            right = size.width,
            bottom = size.height + contactOffsetY.toPx(),
            radiusX = radiusPx,
            radiusY = radiusPx,
            paint = contactPaint
        )
    }
}

/**
 * Tactile 3D Claymorphism CTA Button with press depth animation and optional loading state.
 */
@Composable
fun ClayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    isPrimary: Boolean = true,
    cornerRadius: Dp = 26.dp,
    minHeight: Dp = 58.dp,
    containerColor: Color? = null,
    contentColor: Color? = null,
    borderColor: Color? = null,
    shadowColor: Color? = null,
    content: @Composable RowScope.() -> Unit
) {
    val resolvedContainerColor = when {
        !enabled && !loading -> MavlySoftBorder
        containerColor != null -> containerColor
        isPrimary -> MavlyPianoBlack
        else -> MavlyPureWhite
    }
    val resolvedContentColor = when {
        !enabled && !loading -> MavlyCoolGray
        contentColor != null -> contentColor
        isPrimary -> MavlyPureWhite
        else -> MavlyDeepSlate
    }
    val resolvedBorderColor = when {
        !enabled && !loading -> MavlySoftBorder
        borderColor != null -> borderColor
        isPrimary -> MavlyPianoBlack
        else -> MavlySoftBorder
    }
    val resolvedShadowColor = when {
        !enabled && !loading -> MavlyDeepSlate.copy(alpha = 0.04f)
        shadowColor != null -> shadowColor
        isPrimary -> MavlyPianoBlack.copy(alpha = 0.22f)
        else -> MavlyDeepSlate.copy(alpha = 0.09f)
    }
    val isDarkButton = resolvedContainerColor == MavlyPianoBlack
    val highlightAlpha = if (isDarkButton) 0.22f else if (isPrimary) 0.34f else 0.9f

    ClayCard(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minHeight),
        cornerRadius = cornerRadius,
        containerColor = resolvedContainerColor,
        borderColor = resolvedBorderColor,
        shadowColor = resolvedShadowColor,
        innerHighlightAlpha = highlightAlpha,
        innerShadeAlpha = if (isDarkButton || isPrimary) 0.14f else 0.05f,
        onClick = onClick,
        enabled = enabled && !loading
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minHeight)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.5.dp,
                    color = resolvedContentColor
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            content()
        }
    }
}

/**
 * Hero ON/OFF Claymorphism Protection Control for Home Screen.
 * Uses Pure White clay when OFF and Piano Black (#000000) clay with Signature Red (#FF2D00)
 * active indicators when ON — respecting Mavly's rule against full red primary buttons.
 */
@Composable
fun ClayProtectionToggle(
    isActive: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val containerColor by animateColorAsState(
        targetValue = if (isActive) MavlyPianoBlack else MavlyPureWhite,
        animationSpec = if (reducedMotion) tween(0) else tween(260),
        label = "protection_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isActive) MavlyPureWhite else MavlyDeepSlate,
        animationSpec = if (reducedMotion) tween(0) else tween(260),
        label = "protection_fg"
    )
    val subtitleColor by animateColorAsState(
        targetValue = if (isActive) MavlyPureWhite.copy(alpha = 0.78f) else MavlyCoolGray,
        animationSpec = if (reducedMotion) tween(0) else tween(260),
        label = "protection_sub"
    )
    val borderColor = if (isActive) MavlyPianoBlack else MavlySoftBorder
    val shadowColor = if (isActive) {
        MavlyPianoBlack.copy(alpha = 0.24f)
    } else {
        MavlyDeepSlate.copy(alpha = 0.10f)
    }

    ClayCard(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 86.dp),
        cornerRadius = 30.dp,
        containerColor = containerColor,
        borderColor = borderColor,
        shadowColor = shadowColor,
        innerHighlightAlpha = if (isActive) 0.24f else 0.95f,
        innerShadeAlpha = if (isActive) 0.18f else 0.05f,
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) MavlySignatureRedTint else MavlyGhostWhite
                        )
                        .border(
                            1.dp,
                            if (isActive) MavlySignatureRed else MavlySoftBorder,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Rounded.VerifiedUser else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (isActive) MavlySignatureRed else MavlyPianoBlack,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MavlySignatureRed)
                            )
                        }
                        Text(
                            text = if (isActive) "PROTECTION ON" else "PROTECTION OFF",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = contentColor
                        )
                    }
                    Text(
                        text = if (isActive) {
                            "Tap to manage or end session"
                        } else {
                            "Tap to activate protection"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = subtitleColor
                    )
                }
            }

            // Physical clay pill switch indicator with Signature Red active accent
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (isActive) MavlySignatureRed else MavlyGhostWhite
                    )
                    .border(
                        1.dp,
                        if (isActive) MavlySignatureRed else MavlySoftBorder,
                        CircleShape
                    )
                    .padding(4.dp),
                contentAlignment = if (isActive) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isActive) MavlyPureWhite else MavlyPianoBlack)
                )
            }
        }
    }
}

@Composable
fun OxamLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
    borderColor: Color = MavlySoftBorder,
    showRing: Boolean = true
) {
    ClayCard(
        modifier = modifier.size(size),
        cornerRadius = size / 2,
        containerColor = MavlyPureWhite,
        borderColor = if (showRing) borderColor else Color.Transparent,
        shadowColor = MavlyDeepSlate.copy(alpha = 0.10f)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.oxam),
                contentDescription = stringResource(id = R.string.cd_oxam_logo),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size * 0.66f)
            )
        }
    }
}

@Composable
fun OxamStatusPill(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    showDot: Boolean = true
) {
    val isRed = accentColor == MavlySignatureRed
    val pillBackground = if (isRed) MavlySignatureRedTint else MavlyGhostWhite
    val pillBorder = if (isRed) MavlySignatureRedBorder else MavlySoftBorder

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = pillBackground,
        border = BorderStroke(1.dp, pillBorder),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun GoogleGIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val strokeWidth = this.size.minDimension * 0.22f
        val inset = strokeWidth / 2f
        val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
        val topLeft = Offset(inset, inset)

        // Red top-left arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -145f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Yellow left arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 140f,
            sweepAngle = 75f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Green bottom arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 95f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Blue right arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -5f,
            sweepAngle = 55f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Blue horizontal crossbar
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(this.size.width * 0.52f, this.size.height * 0.5f),
            end = Offset(this.size.width - inset * 0.6f, this.size.height * 0.5f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}

@Composable
fun OxamSurfaceCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MavlySoftBorder,
    containerColor: Color = MavlyPureWhite,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    ClayCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
        containerColor = containerColor,
        borderColor = borderColor,
        onClick = onClick
    ) {
        content()
    }
}

@Composable
fun OxamTopBar(
    title: String,
    navigationIcon: ImageVector,
    navigationContentDescription: String,
    onNavigationClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ClayCard(
            modifier = Modifier.size(48.dp),
            cornerRadius = 16.dp,
            onClick = onNavigationClick
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = navigationIcon,
                    contentDescription = navigationContentDescription,
                    tint = MavlyDeepSlate,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MavlyDeepSlate,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            trailing()
        }
    }
}

fun formatSecondsToMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}

fun formatSecondsToHhMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return "%02d:%02d:%02d".format(hours, mins, secs)
}

fun formatDurationHumanReadable(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h 00m"
        mins > 0 -> "${mins}m"
        else -> "${secs}s"
    }
}

@Composable
fun AppPackageIcon(
    packageName: String,
    appName: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val context = LocalContext.current
    val bitmap: ImageBitmap? = remember(packageName) {
        if (packageName.isBlank()) {
            null
        } else {
            InstalledAppDiscoveryManager.loadAppIconSafely(context, packageName)
                ?.let { drawableToImageBitmap(it) }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(MavlyGhostWhite)
            .border(1.dp, MavlySoftBorder, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = appName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else {
            val initial = appName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                color = MavlyDeepSlate,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun drawableToImageBitmap(drawable: Drawable): ImageBitmap? {
    return runCatching {
        val width = drawable.intrinsicWidth.coerceIn(48, 128)
        val height = drawable.intrinsicHeight.coerceIn(48, 128)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bmp.asImageBitmap()
    }.getOrNull()
}

private fun tabIcons(tab: OxamMainTab): Pair<ImageVector, ImageVector> = when (tab) {
    OxamMainTab.HOME -> Icons.Rounded.Home to Icons.Outlined.Home
    OxamMainTab.MY_APPS -> Icons.Rounded.Apps to Icons.Outlined.Apps
    OxamMainTab.ACTIVITY -> Icons.Rounded.History to Icons.Outlined.History
    OxamMainTab.SETTINGS -> Icons.Rounded.Settings to Icons.Outlined.Settings
}

@Composable
fun OxamBottomNavBar(
    selectedTab: OxamMainTab,
    onSelectTab: (OxamMainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MavlyPureWhite,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MavlySoftBorder, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OxamMainTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val (selectedIcon, unselectedIcon) = tabIcons(tab)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (isSelected) MavlyGhostWhite else Color.Transparent)
                            .clickable(role = Role.Tab) { onSelectTab(tab) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag("nav_tab_${tab.route}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = if (isSelected) selectedIcon else unselectedIcon,
                                contentDescription = tab.label,
                                tint = if (isSelected) MavlyPianoBlack else MavlyCoolGray,
                                modifier = Modifier.size(22.dp)
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MavlySignatureRed)
                                )
                            }
                        }
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) MavlyPianoBlack else MavlyCoolGray,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OxamNavigationRail(
    selectedTab: OxamMainTab,
    onSelectTab: (OxamMainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationRail(
        modifier = modifier,
        containerColor = MavlyPureWhite,
        contentColor = MavlyDeepSlate
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        OxamLogoBadge(size = 44.dp)
        Spacer(modifier = Modifier.height(20.dp))
        OxamMainTab.entries.forEach { tab ->
            val isSelected = tab == selectedTab
            val (selectedIcon, unselectedIcon) = tabIcons(tab)
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = if (isSelected) selectedIcon else unselectedIcon,
                        contentDescription = tab.label
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MavlyPianoBlack,
                    selectedTextColor = MavlyPianoBlack,
                    indicatorColor = MavlySignatureRedTint,
                    unselectedIconColor = MavlyCoolGray,
                    unselectedTextColor = MavlyCoolGray
                ),
                modifier = Modifier.testTag("rail_tab_${tab.route}")
            )
        }
    }
}
