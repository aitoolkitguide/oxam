package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamOfficialLogo
import com.example.ui.components.OxamPrimaryButton
import com.example.ui.components.OxamSecondaryButton
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder

@Composable
fun LoginScreen(
    authNotice: String?,
    onGoogleSignIn: () -> Unit,
    onContinueGuest: () -> Unit,
    onDismissNotice: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MavlyPureWhite,
                border = BorderStroke(1.dp, MavlySoftBorder),
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier.padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OxamOfficialLogo(size = 58.dp)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displayMedium,
                color = MavlyDeepSlate,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MavlySignatureRedTint,
                border = BorderStroke(1.dp, MavlySignatureRedBorder)
            ) {
                Text(
                    text = stringResource(R.string.app_tagline).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlySignatureRed,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.auth_welcome_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MavlyDeepSlate,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.auth_welcome_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MavlyCoolGray,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            ClayCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "DIGITAL BODYGUARD",
                    style = MaterialTheme.typography.labelSmall,
                    color = MavlyCoolGray
                )
                Spacer(modifier = Modifier.height(10.dp))
                LoginFeatureRow(
                    icon = Icons.Rounded.Shield,
                    title = "Choose Any Installed App",
                    detail = "Pick distracting apps directly from your device."
                )
                Spacer(modifier = Modifier.height(10.dp))
                LoginFeatureRow(
                    icon = Icons.Rounded.Timer,
                    title = "Verified Focus Timer",
                    detail = "Runs reliably in the background with persistent session state."
                )
                Spacer(modifier = Modifier.height(10.dp))
                LoginFeatureRow(
                    icon = Icons.Rounded.Lock,
                    title = "Strict Mode Commitment",
                    detail = "Requires cooldown or commitment confirmation to exit early."
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OxamPrimaryButton(
                text = stringResource(R.string.auth_continue_google),
                onClick = onGoogleSignIn
            )

            OxamSecondaryButton(
                text = stringResource(R.string.auth_guest_continue),
                onClick = onContinueGuest
            )
        }
    }

    if (!authNotice.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = onDismissNotice,
            containerColor = MavlyPureWhite,
            title = {
                Text(
                    text = "Account Sign-In",
                    style = MaterialTheme.typography.titleLarge,
                    color = MavlyDeepSlate
                )
            },
            text = {
                Text(
                    text = authNotice,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MavlyCoolGray
                )
            },
            confirmButton = {
                OxamPrimaryButton(
                    text = "Continue without Account",
                    onClick = {
                        onDismissNotice()
                        onContinueGuest()
                    }
                )
            },
            dismissButton = {
                OxamSecondaryButton(
                    text = "Close",
                    onClick = onDismissNotice
                )
            }
        )
    }
}

@Composable
private fun LoginFeatureRow(
    icon: ImageVector,
    title: String,
    detail: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MavlyGhostWhite,
            border = BorderStroke(1.dp, MavlySoftBorder)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MavlySignatureRed,
                modifier = Modifier
                    .padding(8.dp)
                    .size(18.dp)
            )
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MavlyDeepSlate
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MavlyCoolGray
            )
        }
    }
}
