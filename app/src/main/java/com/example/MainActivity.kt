package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.haptics.ProvideOxamHaptics
import com.example.ui.navigation.OxamNavHost
import com.example.ui.theme.OxamTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    OxamNavHost()
                }
            }
        }
    }
}
