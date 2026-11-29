package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.permission.PermissionFlowState
import com.example.ui.haptics.LocalReducedMotion
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder

// Restrained semantic colors harmonized with Mavly Ghost White / Pure White / Deep Slate
private val StatusGrantedBg = Color(0xFFECFDF5)
private val StatusGrantedBorder = Color(0xFFA7F3D0)
private val StatusGrantedContent = Color(0xFF065F46)

private val StatusRestrictedBg = Color(0xFFFFFBEB)
private val StatusRestrictedBorder = Color(0xFFFCD34D)
private val StatusRestrictedContent = Color(0xFF92400E)

private val StatusUnsupportedBg = Color(0xFFF3F4F6)

@Composable
fun PermissionStatusBadge(
    flowState: PermissionFlowState,
    customLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val label = customLabel ?: flowState.label
    val (bg, border, fg, icon) = when (flowState) {
        PermissionFlowState.GRANTED -> Quad(
            StatusGrantedBg,
            StatusGrantedBorder,
            StatusGrantedContent,
            Icons.Rounded.CheckCircle
        )
        PermissionFlowState.RESTRICTED -> Quad(
            StatusRestrictedBg,
            StatusRestrictedBorder,
            StatusRestrictedContent,
            Icons.Rounded.WarningAmber
        )
        PermissionFlowState.REVOKED,
        PermissionFlowState.ERROR -> Quad(
            MavlySignatureRedTint,
            MavlySignatureRedBorder,
            MavlySignatureRed,
            Icons.Rounded.ErrorOutline
        )
        PermissionFlowState.REQUIRED -> Quad(
            MavlySignatureRedTint,
            MavlySignatureRedBorder,
            MavlySignatureRed,
            Icons.Rounded.Lock
        )
        PermissionFlowState.OPENING_SETTINGS,
        PermissionFlowState.WAITING_FOR_USER -> Quad(
            MavlyGhostWhite,
            MavlySoftBorder,
            MavlyDeepSlate,
            Icons.Rounded.Schedule
        )
        PermissionFlowState.VERIFYING -> Quad(
            MavlyGhostWhite,
            MavlySoftBorder,
            MavlyDeepSlate,
            Icons.Rounded.Refresh
        )
        PermissionFlowState.UNSUPPORTED -> Quad(
            StatusUnsupportedBg,
            MavlySoftBorder,
            MavlyCoolGray,
            Icons.Rounded.Info
        )
        PermissionFlowState.NOT_STARTED -> Quad(
            MavlyGhostWhite,
            MavlySoftBorder,
            MavlyCoolGray,
            Icons.Rounded.Info
        )
    }

    Surface(
        modifier = modifier.semantics {
            contentDescription = "Status: $label"
        },
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (flowState == PermissionFlowState.VERIFYING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.8.dp,
                    color = fg
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private data class Quad(
    val bg: Color,
    val border: Color,
    val fg: Color,
    val icon: ImageVector
)

/**
 * Universal, adaptive PermissionCard component shared across all Oxam permission experiences.
 * Never forces title, badge, and action buttons onto one cramped row; scales cleanly from 320dp
 * narrow devices and large font sizes up to wide tablets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionCard(
    title: String,
    shortDescription: String,
    whyNeeded: String,
    icon: ImageVector,
    flowState: PermissionFlowState,
    modifier: Modifier = Modifier,
    badgeLabel: String? = null,
    instructions: List<String> = emptyList(),
    instructionsDefaultExpanded: Boolean = false,
    verificationFeedback: String? = null,
    recoveryGuidance: String? = null,
    errorText: String? = null,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    primaryActionTestTag: String? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    secondaryActionTestTag: String? = null,
    detailsActionLabel: String? = "View Setup Guide",
    onOpenDetails: (() -> Unit)? = null,
    detailsActionTestTag: String? = null,
    highlightedBorder: Boolean = false
) {
    val reducedMotion = LocalReducedMotion.current
    val fontScale = LocalDensity.current.fontScale
    var instructionsExpanded by rememberSaveable(title, instructionsDefaultExpanded) {
        mutableStateOf(instructionsDefaultExpanded)
    }

    val cardBorderColor = when {
        flowState == PermissionFlowState.ERROR || flowState == PermissionFlowState.REVOKED -> MavlySignatureRedBorder
        flowState == PermissionFlowState.RESTRICTED -> StatusRestrictedBorder
        highlightedBorder -> MavlySignatureRedBorder
        else -> MavlySoftBorder
    }

    val iconTint = when (flowState) {
        PermissionFlowState.GRANTED -> StatusGrantedContent
        PermissionFlowState.RESTRICTED -> StatusRestrictedContent
        PermissionFlowState.REVOKED,
        PermissionFlowState.ERROR,
        PermissionFlowState.REQUIRED -> MavlySignatureRed
        else -> MavlyDeepSlate
    }

    val iconBg = when (flowState) {
        PermissionFlowState.GRANTED -> StatusGrantedBg
        PermissionFlowState.RESTRICTED -> StatusRestrictedBg
        PermissionFlowState.REVOKED,
        PermissionFlowState.ERROR -> MavlySignatureRedTint
        else -> MavlyGhostWhite
    }

    ClayCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        containerColor = MavlyPureWhite,
        borderColor = cardBorderColor,
        elevation = 6.dp,
        contentPadding = 18.dp
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackHeaderVertically = maxWidth < 310.dp || fontScale >= 1.3f

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Section: Icon + Title + Adaptive Status Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = iconBg,
                        border = BorderStroke(1.dp, cardBorderColor),
                        modifier = Modifier.size(44.dp)
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = iconTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (stackHeaderVertically) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MavlyDeepSlate
                            )
                            PermissionStatusBadge(
                                flowState = flowState,
                                customLabel = badgeLabel
                            )
                        } else {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MavlyDeepSlate,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                PermissionStatusBadge(
                                    flowState = flowState,
                                    customLabel = badgeLabel,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                            }
                        }
                    }
                }

                // Middle Section: Full-width description, Why Needed, Feedback, Recovery, Error, Instructions
                Text(
                    text = shortDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MavlyDeepSlate
                )

                if (whyNeeded.isNotBlank() && whyNeeded != shortDescription) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MavlyGhostWhite,
                        border = BorderStroke(1.dp, MavlySoftBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "WHY OXAM NEEDS THIS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MavlyCoolGray
                            )
                            Text(
                                text = whyNeeded,
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyCoolGray
                            )
                        }
                    }
                }

                if (!verificationFeedback.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MavlyGhostWhite,
                        border = BorderStroke(1.dp, MavlySoftBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MavlyDeepSlate,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = verificationFeedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyDeepSlate
                            )
                        }
                    }
                }

                if (!recoveryGuidance.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = if (flowState == PermissionFlowState.RESTRICTED) StatusRestrictedBg else MavlySignatureRedTint,
                        border = BorderStroke(
                            1.dp,
                            if (flowState == PermissionFlowState.RESTRICTED) StatusRestrictedBorder else MavlySignatureRedBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (flowState == PermissionFlowState.RESTRICTED) StatusRestrictedContent else MavlySignatureRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = recoveryGuidance,
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyDeepSlate
                            )
                        }
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MavlySignatureRedTint,
                        border = BorderStroke(1.dp, MavlySignatureRedBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Error",
                                tint = MavlySignatureRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = errorText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyDeepSlate
                            )
                        }
                    }
                }

                if (instructions.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { instructionsExpanded = !instructionsExpanded },
                            shape = RoundedCornerShape(14.dp),
                            color = MavlyGhostWhite,
                            border = BorderStroke(1.dp, MavlySoftBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (instructionsExpanded) "Hide step-by-step instructions" else "Show step-by-step instructions",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MavlyDeepSlate
                                )
                                Icon(
                                    imageVector = if (instructionsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (instructionsExpanded) "Collapse instructions" else "Expand instructions",
                                    tint = MavlyDeepSlate
                                )
                            }
                        }

                        if (reducedMotion) {
                            if (instructionsExpanded) {
                                InstructionStepsBlock(instructions)
                            }
                        } else {
                            AnimatedVisibility(
                                visible = instructionsExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                InstructionStepsBlock(instructions)
                            }
                        }
                    }
                }

                // Bottom Section: Full-width primary action + optional secondary actions
                val hasAnyButton = (primaryActionLabel != null && onPrimaryAction != null) ||
                    (secondaryActionLabel != null && onSecondaryAction != null) ||
                    (detailsActionLabel != null && onOpenDetails != null)

                if (hasAnyButton) {
                    HorizontalDivider(thickness = 1.dp, color = MavlySoftBorder)
                }

                if (primaryActionLabel != null && onPrimaryAction != null) {
                    OxamPrimaryButton(
                        text = primaryActionLabel,
                        onClick = onPrimaryAction,
                        modifier = if (primaryActionTestTag != null) Modifier.testTag(primaryActionTestTag) else Modifier
                    )
                }

                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    OxamSecondaryButton(
                        text = secondaryActionLabel,
                        onClick = onSecondaryAction,
                        modifier = if (secondaryActionTestTag != null) Modifier.testTag(secondaryActionTestTag) else Modifier
                    )
                }

                if (detailsActionLabel != null && onOpenDetails != null) {
                    TextButton(
                        onClick = onOpenDetails,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .let { m -> if (detailsActionTestTag != null) m.testTag(detailsActionTestTag) else m }
                    ) {
                        Text(
                            text = detailsActionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MavlyDeepSlate,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstructionStepsBlock(instructions: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, start = 4.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        instructions.forEachIndexed { idx, line ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MavlyGhostWhite,
                    border = BorderStroke(1.dp, MavlySoftBorder),
                    modifier = Modifier.size(22.dp)
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MavlyDeepSlate,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyDeepSlate,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
