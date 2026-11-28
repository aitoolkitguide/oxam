package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.OxamShieldRepository
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.OxamLogoBadge
import com.example.ui.components.OxamScreenFrame
import com.example.ui.components.OxamStatusPill
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.haptics.rememberHapticFeedbackManager
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.OxamTheme

/**
 * Full-screen anti-bypass intercept shield launched when a user attempts to tamper with
 * Accessibility Services, App Info, or Uninstall pages while Oxam protection is active.
 */
class StrictLockBlockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        val focusModeExtra = intent?.getBooleanExtra(EXTRA_FOCUS_MODE_LOCKED, false) ?: false
        val blockReason = intent?.getStringExtra(EXTRA_REASON)
            ?: "System tamper and uninstall paths are guarded while Oxam protection is active."

        setContent {
            OxamTheme {
                val haptics = rememberHapticFeedbackManager()
                CompositionLocalProvider(LocalHapticFeedbackManager provides haptics) {
                    val config by OxamShieldRepository.config.collectAsStateWithLifecycle()
                    val isFocusModeLocked = focusModeExtra || (config.isFocusModeActive && config.focusModeSecondsRemaining > 0)

                    BackHandler {
                        returnToOxamDashboard()
                    }

                    OxamScreenFrame {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            OxamStatusPill(
                                label = if (isFocusModeLocked) "FOCUS MODE LOCKED" else "PROTECTION GUARD",
                                accentColor = MavlySignatureRed
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                OxamLogoBadge(
                                    size = 84.dp,
                                    borderColor = MavlySignatureRedBorder
                                )

                                Text(
                                    text = "Protection Active",
                                    style = MaterialTheme.typography.displayMedium,
                                    color = MavlyDeepSlate,
                                    textAlign = TextAlign.Center
                                )

                                ClayCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    cornerRadius = 26.dp
                                ) {
                                    Text(
                                        text = blockReason,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MavlyCoolGray,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp)
                                    )
                                }
                            }

                            ClayButton(
                                onClick = {
                                    haptics.triggerClick()
                                    returnToOxamDashboard()
                                },
                                isPrimary = true,
                                modifier = Modifier.testTag("antibypass_return_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GppGood,
                                    contentDescription = null,
                                    tint = MavlyPureWhite,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Return to Oxam",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MavlyPureWhite,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun returnToOxamDashboard(openEmergency: Boolean = false) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_RETURN_TO_DASHBOARD, true)
            putExtra(EXTRA_OPEN_EMERGENCY, openEmergency)
        }
        startActivity(intent)
        finish()
    }

    companion object {
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_FOCUS_MODE_LOCKED = "extra_focus_mode_locked"
        const val EXTRA_RETURN_TO_DASHBOARD = "extra_return_to_dashboard"
        const val EXTRA_OPEN_EMERGENCY = "extra_open_emergency"
    }
}
