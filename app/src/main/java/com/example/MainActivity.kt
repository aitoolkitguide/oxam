package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.example.ui.navigation.OxamNavHost
import com.example.ui.theme.OxamTheme

class MainActivity : ComponentActivity() {

    private var returnToDashboardSignal by mutableIntStateOf(0)
    private var openEmergencySignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            OxamTheme {
                OxamNavHost(
                    returnToDashboardSignal = returnToDashboardSignal,
                    openEmergencySignal = openEmergencySignal
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val openEmergency = intent.getBooleanExtra(StrictLockBlockActivity.EXTRA_OPEN_EMERGENCY, false)
        val returnDash = intent.getBooleanExtra(StrictLockBlockActivity.EXTRA_RETURN_TO_DASHBOARD, false)
        if (openEmergency) {
            openEmergencySignal += 1
        } else if (returnDash) {
            returnToDashboardSignal += 1
        }
    }
}
