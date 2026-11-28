package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.OxamUiState
import com.example.permission.PermissionId
import com.example.permission.PermissionStatus
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamOfficialLogo
import com.example.ui.components.OxamPrimaryButton
import com.example.ui.components.OxamSecondaryButton
import com.example.ui.components.OxamStatusBadge
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder

@Composable
fun PermissionsScreen(
    uiState: OxamUiState,
    onRefreshPermissions: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenRestrictedSettings: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenBatteryOptimization: () -> Unit,
    onMarkNotificationsRequested: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenOverlay: () -> Unit = {},
    onLaunchDeviceAdmin: () -> Unit,
    onContinueToApp: () -> Unit
) {
    val haptics = LocalHapticFeedbackManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OxamOfficialLogo(size = 38.dp)
                Column {
                    Text(
                        text = stringResource(R.string.permissions_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MavlyDeepSlate
                    )
                    Text(
                        text = stringResource(R.string.permissions_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                }
            }
            IconButton(onClick = onRefreshPermissions) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Verify permissions",
                    tint = MavlyDeepSlate
                )
            }
        }

        if (uiState.permissionSnapshot.restrictedSettingsLikely) {
            ClayCard(
                containerColor = MavlySignatureRedTint,
                borderColor = MavlySignatureRedBorder
            ) {
                Text(
                    text = "RESTRICTED SETTINGS RECOVERY (ANDROID 13+)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlySignatureRed
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Because Oxam was installed outside Google Play, Android blocks Accessibility until authorized:\n" +
                        "1. Open App Info below.\n" +
                        "2. Tap the 3-dot menu (top right).\n" +
                        "3. Select \"Allow restricted settings\".\n" +
                        "4. Return here and enable Accessibility.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyDeepSlate
                )
                Spacer(modifier = Modifier.height(10.dp))
                OxamSecondaryButton(
                    text = "Open App Info",
                    onClick = onOpenRestrictedSettings
                )
            }
        }

        uiState.permissionSnapshot.diagnostics.forEach { diag ->
            val icon = when (diag.id) {
                PermissionId.ACCESSIBILITY -> Icons.Rounded.AccessibilityNew
                PermissionId.USAGE_ACCESS -> Icons.Rounded.QueryStats
                PermissionId.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
                PermissionId.BATTERY_OPTIMIZATION -> Icons.Rounded.BatteryChargingFull
                PermissionId.OVERLAY -> Icons.Rounded.Layers
                PermissionId.DEVICE_ADMIN -> Icons.Rounded.AdminPanelSettings
            }
            val onAction: () -> Unit = {
                haptics?.triggerClick()
                when (diag.id) {
                    PermissionId.ACCESSIBILITY -> onOpenAccessibility()
                    PermissionId.USAGE_ACCESS -> onOpenUsageAccess()
                    PermissionId.BATTERY_OPTIMIZATION -> onOpenBatteryOptimization()
                    PermissionId.NOTIFICATIONS -> {
                        onMarkNotificationsRequested()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onOpenNotificationSettings()
                        }
                    }
                    PermissionId.OVERLAY -> onOpenOverlay()
                    PermissionId.DEVICE_ADMIN -> onLaunchDeviceAdmin()
                }
            }

            PermissionDiagnosticCard(
                title = diag.id.title,
                detail = diag.detail,
                remediationHint = diag.remediationHint,
                status = diag.status,
                isRequired = diag.isRequired,
                icon = icon,
                onAction = onAction
            )
        }

        ClayCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "OEM BACKGROUND COMPATIBILITY (${uiState.permissionSnapshot.oemGuidance.family.displayName})",
                style = MaterialTheme.typography.labelSmall,
                color = MavlyCoolGray
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = uiState.permissionSnapshot.oemGuidance.securityAppRestrictionNote,
                style = MaterialTheme.typography.bodySmall,
                color = MavlyDeepSlate
            )
            if (uiState.permissionSnapshot.oemGuidance.manualSteps.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                uiState.permissionSnapshot.oemGuidance.manualSteps.forEach { step ->
                    Text(
                        text = "• $step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyCoolGray
                    )
                }
            }
        }

        OxamPrimaryButton(
            text = if (uiState.isAccessibilityGranted && uiState.isUsageAccessGranted) {
                "Continue to Oxam"
            } else {
                "Verify & Enter Dashboard"
            },
            onClick = {
                onRefreshPermissions()
                onContinueToApp()
            }
        )

        if (!uiState.isAccessibilityGranted || !uiState.isUsageAccessGranted) {
            TextButton(
                onClick = onContinueToApp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = "Configure later in Settings (protection stays inactive)",
                    color = MavlyCoolGray,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun PermissionDiagnosticCard(
    title: String,
    detail: String,
    remediationHint: String,
    status: PermissionStatus,
    isRequired: Boolean,
    icon: ImageVector,
    onAction: () -> Unit
) {
    val granted = status == PermissionStatus.GRANTED
    ClayCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MavlyGhostWhite,
                border = BorderStroke(1.dp, if (granted) MavlySoftBorder else MavlySignatureRedBorder)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) MavlyDeepSlate else MavlySignatureRed,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MavlyDeepSlate
                    )
                    OxamStatusBadge(
                        text = status.label,
                        isAccent = !granted && isRequired
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MavlyCoolGray
                )
                if (!granted) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = remediationHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MavlyDeepSlate
                    )
                }
            }
            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = stringResource(R.string.btn_enabled),
                    tint = MavlyDeepSlate,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (status == PermissionStatus.REVOKED) MavlySignatureRed else MavlyPianoBlack,
                        contentColor = MavlyPureWhite
                    )
                ) {
                    Text(
                        text = if (status == PermissionStatus.REVOKED) "Re-enable" else stringResource(R.string.btn_enable),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
