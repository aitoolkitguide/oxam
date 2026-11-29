package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.permission.AccessibilityStateMachine
import com.example.permission.OemGuidance
import com.example.permission.PermissionDiagnostic
import com.example.permission.PermissionFlowState
import com.example.permission.PermissionId
import com.example.permission.PermissionStatus
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamPrimaryButton
import com.example.ui.components.OxamSecondaryButton
import com.example.ui.components.PermissionStatusBadge
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionDetailScreen(
    diag: PermissionDiagnostic,
    icon: ImageVector,
    oemGuidance: OemGuidance,
    accessibilityState: AccessibilityStateMachine,
    onOpenSettings: () -> Unit,
    onOpenRestrictedAppInfo: () -> Unit,
    onConfirmRestrictedBlocked: () -> Unit,
    onVerifyPermission: () -> Unit,
    onBack: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    BackHandler(onBack = onBack)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPadding = if (maxWidth < 360.dp) 14.dp else 20.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = 16.dp)
                .testTag("permission_detail_screen_${diag.id.name.lowercase()}"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Back Button + Permission Name + Current Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MavlyPureWhite,
                    border = BorderStroke(1.dp, MavlySoftBorder),
                    shadowElevation = 3.dp
                ) {
                    IconButton(
                        onClick = {
                            haptics?.triggerClick()
                            onBack()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("permission_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Permissions",
                            tint = MavlyDeepSlate
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = diag.id.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MavlyDeepSlate,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    PermissionStatusBadge(
                        flowState = diag.flowState,
                        customLabel = if (diag.id == PermissionId.NOTIFICATIONS && !diag.isApplicableOnDevice) {
                            "Included (Android ${Build.VERSION.RELEASE})"
                        } else {
                            null
                        },
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }

            // Main Content Card
            ClayCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MavlyGhostWhite,
                    border = BorderStroke(1.dp, MavlySoftBorder),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = diag.id.title,
                            tint = MavlyDeepSlate,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = diag.id.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MavlyDeepSlate
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = diag.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MavlyCoolGray
                )

                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MavlyGhostWhite,
                    border = BorderStroke(1.dp, MavlySoftBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "WHY OXAM NEEDS THIS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MavlyCoolGray
                        )
                        Text(
                            text = diag.whyNeeded,
                            style = MaterialTheme.typography.bodySmall,
                            color = MavlyDeepSlate
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "SETUP INSTRUCTIONS (${oemGuidance.family.displayName} • ANDROID ${Build.VERSION.RELEASE})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )
                Spacer(modifier = Modifier.height(8.dp))
                diag.stepInstructions.forEachIndexed { idx, step ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MavlyGhostWhite,
                            border = BorderStroke(1.dp, MavlySoftBorder),
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MavlyDeepSlate,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MavlyDeepSlate,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (diag.id == PermissionId.ACCESSIBILITY &&
                    accessibilityState == AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED
                ) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MavlySignatureRedTint,
                        border = BorderStroke(1.dp, MavlySignatureRedBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "SERVICE DISCONNECTED RECOVERY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MavlySignatureRed
                            )
                            Text(
                                text = "Permission is already enabled. Android just needs to finish rebinding OxamAccessibilityService. Tap Verify Permission below, or toggle Oxam OFF and ON once in Settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyDeepSlate
                            )
                        }
                    }
                }

                if (diag.id == PermissionId.ACCESSIBILITY &&
                    accessibilityState == AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED
                ) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_restricted_recovery_box"),
                        shape = RoundedCornerShape(16.dp),
                        color = MavlySignatureRedTint,
                        border = BorderStroke(1.dp, MavlySignatureRedBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "RESTRICTED SETTINGS RECOVERY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MavlySignatureRed
                            )
                            Text(
                                text = "Open App Info -> tap the 3-dot menu (⋮) -> Allow restricted settings -> return and enable Accessibility.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MavlyDeepSlate
                            )
                            OxamSecondaryButton(
                                text = "Open App Info",
                                onClick = onOpenRestrictedAppInfo,
                                modifier = Modifier.testTag("detail_open_app_info_button")
                            )
                        }
                    }
                }

                val showPrimaryCta = diag.isApplicableOnDevice && (
                    diag.status != PermissionStatus.GRANTED ||
                        (diag.id == PermissionId.ACCESSIBILITY &&
                            accessibilityState == AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED)
                    )
                if (showPrimaryCta) {
                    Spacer(modifier = Modifier.height(16.dp))
                    val primaryLabel = when (diag.id) {
                        PermissionId.ACCESSIBILITY -> when (accessibilityState) {
                            AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED -> "Open App Info"
                            AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED -> "Open Accessibility Settings"
                            else -> "Open Accessibility Settings"
                        }
                        PermissionId.USAGE_ACCESS -> "Open Usage Access Settings"
                        PermissionId.NOTIFICATIONS ->
                            if (diag.status == PermissionStatus.DENIED) "Open Notification Settings" else "Allow Notifications"
                        PermissionId.BATTERY_OPTIMIZATION -> "Open Battery Settings"
                        PermissionId.DEVICE_ADMIN -> "Open Device Admin"
                        PermissionId.OVERLAY -> "Open Settings"
                    }
                    OxamPrimaryButton(
                        text = primaryLabel,
                        onClick = {
                            if (diag.id == PermissionId.ACCESSIBILITY &&
                                accessibilityState == AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED
                            ) {
                                onOpenRestrictedAppInfo()
                            } else {
                                onOpenSettings()
                            }
                        },
                        modifier = Modifier.testTag("detail_primary_settings_button")
                    )
                }
            }

            // Footer: Verify Permission + Help / Troubleshooting
            ClayCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HelpOutline,
                        contentDescription = null,
                        tint = MavlyDeepSlate,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "HELP & TROUBLESHOOTING",
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlyCoolGray
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                val tips = if (diag.troubleshootingSteps.isEmpty()) {
                    listOf(diag.remediationHint)
                } else {
                    diag.troubleshootingSteps
                }
                tips.forEach { tip ->
                    Text(
                        text = "• $tip",
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyDeepSlate,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                OxamSecondaryButton(
                    text = "Verify Permission",
                    icon = Icons.Rounded.Refresh,
                    onClick = {
                        haptics?.triggerClick()
                        onVerifyPermission()
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("detail_verify_permission_button")
                )

                if (diag.id == PermissionId.ACCESSIBILITY &&
                    diag.status != PermissionStatus.GRANTED &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    accessibilityState != AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED
                ) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OxamSecondaryButton(
                        text = "Android Blocked Switch? (Restricted Settings)",
                        onClick = {
                            haptics?.triggerClick()
                            onConfirmRestrictedBlocked()
                        },
                        modifier = Modifier.testTag("detail_confirm_restricted_button")
                    )
                }
            }
        }
    }
}
