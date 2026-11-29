package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MavlyCoolGray
import com.example.ui.theme.MavlyDeepSlate
import com.example.ui.theme.MavlyGhostWhite
import com.example.ui.theme.MavlyPianoBlack
import com.example.ui.theme.MavlyPureWhite
import com.example.ui.theme.MavlySignatureRed
import com.example.ui.theme.MavlySignatureRedBorder
import com.example.ui.theme.MavlySignatureRedTint
import com.example.ui.theme.MavlySoftBorder
import com.example.ui.theme.OxamTheme

class StrictLockBlockActivity : ComponentActivity() {

    private var blockedPackageState by mutableStateOf("")
    private var blockReasonState by mutableStateOf(DEFAULT_BLOCK_REASON)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyIntentExtras(intent)

        setContent {
            OxamTheme {
                StrictLockOverlayScreen(
                    blockedPackage = blockedPackageState,
                    reason = blockReasonState,
                    onGoHome = {
                        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        runCatching { startActivity(homeIntent) }
                        finish()
                    },
                    onOpenOxam = {
                        val mainIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        runCatching { startActivity(mainIntent) }
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntentExtras(intent)
    }

    private fun applyIntentExtras(sourceIntent: Intent?) {
        blockedPackageState = sourceIntent?.getStringExtra(EXTRA_BLOCKED_PACKAGE).orEmpty()
        blockReasonState = sourceIntent?.getStringExtra(EXTRA_BLOCK_REASON)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_BLOCK_REASON
    }

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_BLOCK_REASON = "extra_block_reason"
        private const val DEFAULT_BLOCK_REASON =
            "This application is currently protected by your active Oxam focus session."
    }
}

@Composable
private fun StrictLockOverlayScreen(
    blockedPackage: String,
    reason: String,
    onGoHome: () -> Unit,
    onOpenOxam: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MavlyGhostWhite)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            color = MavlyPureWhite,
            border = BorderStroke(1.2.dp, MavlySoftBorder),
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MavlyGhostWhite,
                    border = BorderStroke(1.dp, MavlySoftBorder)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.oxam),
                        contentDescription = stringResource(R.string.cd_oxam_logo),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .padding(14.dp)
                            .size(56.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MavlySignatureRedTint,
                    border = BorderStroke(1.dp, MavlySignatureRedBorder)
                ) {
                    Text(
                        text = "PROTECTED BY OXAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlySignatureRed,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Stay with your commitment.",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MavlyDeepSlate,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MavlyCoolGray,
                    textAlign = TextAlign.Center
                )

                if (blockedPackage.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = blockedPackage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MavlyCoolGray
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onGoHome,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MavlyPianoBlack,
                            contentColor = MavlyPureWhite
                        )
                    ) {
                        Text(
                            text = "Return to Home Screen",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenOxam,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.2.dp, MavlySoftBorder)
                    ) {
                        Text(
                            text = "Open Oxam",
                            color = MavlyDeepSlate,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}
