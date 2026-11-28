package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.GoogleGIcon
import com.example.ui.components.OxamLogoBadge
import com.example.ui.components.OxamScreenFrame
import com.example.ui.components.OxamStatusPill
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySoftBorder

@Composable
fun LoginScreen(
    isLoading: Boolean = false,
    noticeMessage: String? = null,
    errorMessage: String? = null,
    onGoogleSignInClick: () -> Unit,
    onDismissNotice: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onContinueToPermissions: () -> Unit = {}
) {
    val haptics = LocalHapticFeedbackManager.current
    val effectiveMessage = noticeMessage ?: errorMessage

    OxamScreenFrame {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Centered Brand Intro & Auth Card
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OxamLogoBadge(size = 88.dp)

                Spacer(modifier = Modifier.height(18.dp))

                OxamStatusPill(
                    label = "OXAM",
                    accentColor = MavlySignatureRed,
                    showDot = true
                )

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = stringResource(id = R.string.auth_headline),
                    style = MaterialTheme.typography.displayMedium,
                    color = MavlyDeepSlate,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(id = R.string.auth_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MavlyCoolGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(36.dp))

                ClayCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 30.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Official Google Sign-In button with Piano Black (#000000) Claymorphism styling
                        ClayButton(
                            onClick = {
                                haptics.triggerClick()
                                onGoogleSignInClick()
                            },
                            loading = isLoading,
                            enabled = !isLoading,
                            isPrimary = false,
                            containerColor = MavlyPianoBlack,
                            contentColor = MavlyPureWhite,
                            borderColor = MavlyPianoBlack,
                            shadowColor = MavlyPianoBlack.copy(alpha = 0.22f),
                            cornerRadius = 22.dp,
                            minHeight = 60.dp,
                            modifier = Modifier.testTag("google_login_button")
                        ) {
                            if (isLoading) {
                                Text(
                                    text = "Connecting Google...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MavlyPureWhite,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(MavlyPureWhite)
                                        .border(1.dp, MavlySoftBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    GoogleGIcon(size = 18.dp)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(id = R.string.btn_continue_google),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MavlyPureWhite,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Secondary action to explore Screen 2 (Permissions) & Screen 3 (Main Timer)
                        // without pretending that login succeeded
                        ClayButton(
                            onClick = {
                                haptics.triggerClick()
                                onContinueToPermissions()
                            },
                            isPrimary = false,
                            cornerRadius = 24.dp,
                            minHeight = 54.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("continue_to_permissions_button")
                        ) {
                            Text(
                                text = stringResource(id = R.string.btn_continue_to_permissions),
                                style = MaterialTheme.typography.labelLarge,
                                color = MavlyDeepSlate,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Clearly temporary notice banner when Google button is clicked
                        AnimatedVisibility(visible = !effectiveMessage.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MavlyGhostWhite)
                                    .border(1.dp, MavlySoftBorder, MaterialTheme.shapes.medium)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("auth_notice_banner"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MavlySignatureRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = effectiveMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MavlyDeepSlate,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        onDismissNotice()
                                        onDismissError()
                                    },
                                    modifier = Modifier.testTag("dismiss_auth_notice_button")
                                ) {
                                    Text(
                                        text = "OK",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MavlySignatureRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(id = R.string.auth_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MavlyCoolGray,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("auth_privacy_statement")
            )
        }
    }
}
