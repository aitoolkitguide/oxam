package com.example

import android.content.Intent
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.model.OxamUiState
import com.example.ui.components.formatSecondsToHhMmSs
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.theme.OxamTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OxamThemeAndUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `OxamTheme enforces exact Mavly color tokens`() {
        var scheme: ColorScheme? = null
        composeTestRule.setContent {
            OxamTheme {
                scheme = MaterialTheme.colorScheme
            }
        }
        composeTestRule.waitForIdle()

        val s = scheme!!
        assertEquals(Color(0xFFF9FAFB), s.background)      // Ghost White
        assertEquals(Color(0xFFFFFFFF), s.surface)         // Pure White
        assertEquals(Color(0xFF0F172A), s.onBackground)    // Deep Slate
        assertEquals(Color(0xFF4B5563), s.onSurfaceVariant)// Cool Gray
        assertEquals(Color(0xFFE5E7EB), s.outline)         // Soft Border
        assertEquals(Color(0xFF000000), s.secondary)       // Piano Black
        assertEquals(Color(0xFFFF2D00), s.primary)         // Signature Red
        assertEquals(Color(0xFFFFFFFF), s.onPrimary)
        assertEquals(Color(0xFFFF2D00), s.error)
    }

    @Test
    fun `LoginScreen renders Google Auth UI with loading and error handling and zero Phone OTP`() {
        var signInClicked = false
        var dismissed = false
        composeTestRule.setContent {
            OxamTheme {
                LoginScreen(
                    isLoading = false,
                    errorMessage = "Sign-in was cancelled. Tap Continue with Google to try again.",
                    onGoogleSignInClick = { signInClicked = true },
                    onDismissError = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Take Back Your Focus.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your digital bodyguard against endless distractions.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_login_button").assertIsDisplayed().performClick()
        assertTrue(signInClicked)

        composeTestRule.onNodeWithTag("auth_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dismiss_auth_error_button").performClick()
        assertTrue(dismissed)

        composeTestRule.onNodeWithTag("auth_privacy_statement").assertIsDisplayed()
        composeTestRule.onNodeWithTag("phone_otp_button").assertDoesNotExist()
    }

    @Test
    fun `PermissionsScreen distinguishes Required vs Optional and auto-navigates when required permissions verified`() {
        var autoNavigated = false
        composeTestRule.setContent {
            OxamTheme {
                var state by remember {
                    mutableStateOf(
                        OxamUiState(
                            accessibilityGranted = true,
                            usageAccessGranted = false,
                            deviceAdminActive = false,
                            batteryOptimizationIgnored = false
                        )
                    )
                }
                PermissionsScreen(
                    uiState = state,
                    onRefreshPermissions = {},
                    onOpenAccessibilitySettings = {},
                    onOpenUsageAccessSettings = {
                        // Simulate user returning from settings with Usage Access granted
                        state = state.copy(usageAccessGranted = true)
                    },
                    onOpenBatteryOptimizationSettings = {},
                    buildDeviceAdminIntent = { Intent() },
                    onAllRequiredPermissionsVerified = { autoNavigated = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Let Oxam Protect Your Focus.").assertIsDisplayed()
        composeTestRule.onNodeWithText("REQUIRED").assertIsDisplayed()
        composeTestRule.onNodeWithText("OPTIONAL HARDENING").assertIsDisplayed()
        assertFalse(autoNavigated)

        // Granting Usage Access (the remaining required permission) auto-navigates even though optional ones are off
        composeTestRule.onNodeWithTag("usage_permission_toggle").performClick()
        composeTestRule.waitForIdle()
        assertTrue(autoNavigated)
    }

    @Test
    fun `Main Timer Screen displays OFF and ON protection states HHMMSS timer and Settings sheet`() {
        var signedOut = false
        var timerReset = false
        composeTestRule.setContent {
            OxamTheme {
                var state by remember {
                    mutableStateOf(
                        OxamUiState(
                            isAuthenticated = true,
                            accessibilityGranted = true,
                            usageAccessGranted = true,
                            isProtectionActive = false,
                            elapsedProtectionSeconds = 2732 // 00:45:32
                        )
                    )
                }
                HomeDashboardScreen(
                    uiState = state,
                    onRefreshPermissions = {},
                    onToggleProtection = {
                        state = state.copy(isProtectionActive = !state.isProtectionActive)
                    },
                    onResetTimer = {
                        timerReset = true
                        state = state.copy(elapsedProtectionSeconds = 0)
                    },
                    onToggleAppBlock = {},
                    onOpenPermissionsSetup = {},
                    onOpenAccessibilitySettings = {},
                    onOpenUsageAccessSettings = {},
                    onOpenBatteryOptimizationSettings = {},
                    buildDeviceAdminIntent = { Intent() },
                    onSignOut = { signedOut = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        assertEquals("00:45:32", formatSecondsToHhMmSs(2732))

        composeTestRule.onNodeWithText("Your Focus.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your digital bodyguard is taking a break.").assertIsDisplayed()
        composeTestRule.onNodeWithText("PROTECTION OFF").assertIsDisplayed()
        composeTestRule.onNodeWithText("00:45:32").assertIsDisplayed()
        composeTestRule.onNodeWithTag("protection_summary_card").performScrollTo().assertIsDisplayed()

        // Toggle Protection ON
        composeTestRule.onNodeWithTag("protection_toggle_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Oxam is protecting your attention.").assertIsDisplayed()
        composeTestRule.onNodeWithText("PROTECTION ON").assertIsDisplayed()

        // Toggle Protection OFF and test Reset
        composeTestRule.onNodeWithTag("protection_toggle_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reset_timer_button").performScrollTo().performClick()
        assertTrue(timerReset)
        composeTestRule.onNodeWithText("00:00:00").assertIsDisplayed()

        // Open Minimal Settings Sheet and Sign Out
        composeTestRule.onNodeWithTag("settings_nav_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Account & Authentication").assertIsDisplayed()
        composeTestRule.onNodeWithTag("logout_button").performClick()
        assertTrue(signedOut)
    }
}
