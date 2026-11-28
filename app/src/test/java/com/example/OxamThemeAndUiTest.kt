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
import androidx.compose.ui.test.performTextInput
import com.example.model.OxamUiState
import com.example.permission.AccessibilityHealthState
import com.example.permission.InstallOrigin
import com.example.permission.OemCompatibilityManager
import com.example.permission.OemFamily
import com.example.permission.PermissionDiagnostic
import com.example.permission.PermissionId
import com.example.permission.PermissionSnapshot
import com.example.permission.PermissionState
import com.example.service.DeviceManagementMode
import com.example.session.ProtectionSessionSnapshot
import com.example.session.ProtectionSessionState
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
    fun `LoginScreen renders UI-only Piano Black Google Auth button with oxam drawable and continues cleanly`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val logoDrawable = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.oxam)
        assertTrue(logoDrawable != null)
        assertEquals(1312, logoDrawable!!.intrinsicWidth)
        assertEquals(1199, logoDrawable.intrinsicHeight)

        var signInClicked = false
        var dismissed = false
        var continued = false
        composeTestRule.setContent {
            OxamTheme {
                LoginScreen(
                    isLoading = false,
                    noticeMessage = "Google Sign-In integration will be available soon.",
                    onGoogleSignInClick = { signInClicked = true },
                    onDismissNotice = { dismissed = true },
                    onContinueToPermissions = { continued = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("OXAM").assertIsDisplayed()
        composeTestRule.onNodeWithText("Take Back Your Focus.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your digital bodyguard against endless distractions.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Continue with Google").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_login_button").assertIsDisplayed().performClick()
        assertTrue(signInClicked)

        composeTestRule.onNodeWithTag("auth_notice_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dismiss_auth_notice_button").performClick()
        assertTrue(dismissed)

        composeTestRule.onNodeWithTag("continue_to_permissions_button").performScrollTo().performClick()
        assertTrue(continued)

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

        composeTestRule.onNodeWithTag("usage_permission_toggle").performClick()
        composeTestRule.waitForIdle()
        assertTrue(autoNavigated)
    }

    @Test
    fun `PermissionsScreen renders Restricted Settings recovery flow card and App Info action`() {
        var openedAppInfo = false
        val restrictedSnapshot = PermissionSnapshot(
            androidApiLevel = 34,
            androidVersionLabel = "Android 14 (API 34)",
            oemFamily = OemFamily.SAMSUNG,
            oemGuidance = OemCompatibilityManager.getGuidance(OemFamily.SAMSUNG, 34, isSideloaded = true),
            installOrigin = InstallOrigin.SIDELOADED_OR_UNKNOWN,
            isAdvancedProtectionEnabled = false,
            isBackgroundRestricted = false,
            devicePolicyBlocksAccessibility = false,
            accessibilityHealth = AccessibilityHealthState(),
            deviceAdminActive = false,
            isDeviceOwner = false,
            isProfileOwner = false,
            diagnostics = mapOf(
                PermissionId.ACCESSIBILITY_SERVICE to PermissionDiagnostic(
                    id = PermissionId.ACCESSIBILITY_SERVICE,
                    title = "Accessibility Service",
                    isRequired = true,
                    state = PermissionState.RESTRICTED,
                    supportedApiRange = 28..37,
                    settingsActionDescription = "Settings → Accessibility → Oxam",
                    verificationMethod = "AccessibilityManager + Settings.Secure",
                    failureReason = "Android Restricted Settings blocked Accessibility.",
                    recoverySteps = listOf(
                        "Tap Open App Info → ⋮ → Allow restricted settings."
                    ),
                    restrictedSettingsLikely = true
                )
            )
        )

        composeTestRule.setContent {
            OxamTheme {
                PermissionsScreen(
                    uiState = OxamUiState(
                        accessibilityGranted = false,
                        usageAccessGranted = false,
                        permissionSnapshot = restrictedSnapshot,
                        showRestrictedSettingsGuide = true
                    ),
                    onRefreshPermissions = {},
                    onOpenAccessibilitySettings = {},
                    onOpenUsageAccessSettings = {},
                    onOpenBatteryOptimizationSettings = {},
                    buildDeviceAdminIntent = { Intent() },
                    onAllRequiredPermissionsVerified = {},
                    onOpenAppInfoForRestrictedSettings = { openedAppInfo = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("restricted_settings_recovery_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_app_info_restricted_button").performScrollTo().performClick()
        assertTrue(openedAppInfo)
    }

    @Test
    fun `HomeDashboardScreen displays Phase 4 copy countdown presets custom validation and ON OFF toggle`() {
        var settingsClicked = false
        var timerReset = false
        var selectedMinutesCaptured = 30

        composeTestRule.setContent {
            OxamTheme {
                var state by remember {
                    mutableStateOf(
                        OxamUiState(
                            isAuthenticated = true,
                            accessibilityGranted = true,
                            usageAccessGranted = true,
                            isProtectionActive = false,
                            selectedDurationMinutes = 30,
                            elapsedProtectionSeconds = 120,
                            sessionSnapshot = ProtectionSessionSnapshot(
                                state = ProtectionSessionState.IDLE,
                                elapsedProtectionSeconds = 120
                            ),
                            deviceManagementMode = DeviceManagementMode.CONSUMER_PROTECTION
                        )
                    )
                }
                HomeDashboardScreen(
                    uiState = state,
                    onRefreshPermissions = {},
                    onToggleProtection = {
                        val nextActive = !state.isProtectionActive
                        state = state.copy(
                            isProtectionActive = nextActive,
                            sessionSnapshot = state.sessionSnapshot.copy(
                                state = if (nextActive) ProtectionSessionState.ACTIVE else ProtectionSessionState.CANCELLED,
                                targetDurationSeconds = state.selectedDurationMinutes * 60
                            )
                        )
                    },
                    onResetTimer = {
                        timerReset = true
                        state = state.copy(
                            elapsedProtectionSeconds = 0,
                            sessionSnapshot = ProtectionSessionSnapshot(state = ProtectionSessionState.IDLE)
                        )
                    },
                    onSelectDurationMinutes = { mins ->
                        selectedMinutesCaptured = mins
                        state = state.copy(selectedDurationMinutes = mins)
                        null
                    },
                    onNavigateToSettings = { settingsClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        assertEquals("00:30:00", formatSecondsToHhMmSs(30 * 60))

        composeTestRule.onNodeWithText("Take control of your time.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your digital bodyguard is ready.").assertIsDisplayed()
        composeTestRule.onNodeWithText("PROTECTION OFF").assertIsDisplayed()
        composeTestRule.onNodeWithText("00:30:00").assertIsDisplayed()

        // Select 1h preset
        composeTestRule.onNodeWithTag("duration_chip_60").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(60, selectedMinutesCaptured)
        composeTestRule.onNodeWithText("01:00:00").assertIsDisplayed()

        // Open Custom Duration dialog & validate 0h 0m rejection
        composeTestRule.onNodeWithTag("duration_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("custom_hours_input").performTextInput("")
        composeTestRule.onNodeWithTag("custom_duration_confirm_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("custom_duration_error").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()

        // Toggle Protection ON
        composeTestRule.onNodeWithTag("protection_toggle_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Oxam is protecting your attention.").assertIsDisplayed()
        composeTestRule.onNodeWithText("PROTECTION ON").assertIsDisplayed()

        // Toggle Protection OFF and Reset
        composeTestRule.onNodeWithTag("protection_toggle_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reset_timer_button").performScrollTo().performClick()
        assertTrue(timerReset)

        // Settings shortcut navigates to Settings tab
        composeTestRule.onNodeWithTag("settings_nav_button").performClick()
        assertTrue(settingsClicked)
    }
}
