package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.clock.ClockStyleId
import com.example.model.ActivityLoadState
import com.example.model.AppDiscoveryState
import com.example.model.AppProtectionStatus
import com.example.model.InstalledAppCandidate
import com.example.model.OxamUiState
import com.example.model.ProtectedApp
import com.example.ui.screens.ClockStudioScreen
import com.example.ui.screens.InstalledAppsScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MyAppsScreen
import com.example.ui.theme.OxamTheme
import com.example.viewmodel.OxamViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OxamUiAndNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loginScreenDisplaysHeadlineAndBothAuthOptions() {
        composeRule.setContent {
            OxamTheme {
                LoginScreen(
                    authNotice = null,
                    onGoogleSignIn = {},
                    onContinueGuest = {},
                    onDismissNotice = {}
                )
            }
        }

        composeRule.onNodeWithText("Take control of your time.").assertIsDisplayed()
        composeRule.onNodeWithText("Continue with Google").assertIsDisplayed()
        composeRule.onNodeWithText("Continue without Account").assertIsDisplayed()
    }

    @Test
    fun installedAppsPickerDisablesAndEnablesAddButtonBasedOnSelection() {
        val emptyState = OxamUiState(
            appDiscoveryState = AppDiscoveryState.READY,
            installedApps = listOf(
                InstalledAppCandidate(
                    packageName = "com.demo.video",
                    appName = "Demo Video",
                    categoryLabel = "Video"
                )
            ),
            selectedDiscoveryPackages = emptySet(),
            activityLoadState = ActivityLoadState.READY
        )

        composeRule.setContent {
            OxamTheme {
                InstalledAppsScreen(
                    uiState = emptyState,
                    onRefreshApps = {},
                    onTogglePackage = {},
                    onClearSelection = {},
                    onConfirmAdd = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithText("Demo Video").assertIsDisplayed()
        composeRule.onNodeWithText("Add Selected Apps").assertIsNotEnabled()
    }

    @Test
    fun installedAppsPickerEnablesAddButtonWithSelectedCount() {
        val selectedState = OxamUiState(
            appDiscoveryState = AppDiscoveryState.READY,
            installedApps = listOf(
                InstalledAppCandidate("com.demo.one", "Demo One", "Social"),
                InstalledAppCandidate("com.demo.two", "Demo Two", "Video")
            ),
            selectedDiscoveryPackages = setOf("com.demo.one", "com.demo.two")
        )

        composeRule.setContent {
            OxamTheme {
                InstalledAppsScreen(
                    uiState = selectedState,
                    onRefreshApps = {},
                    onTogglePackage = {},
                    onClearSelection = {},
                    onConfirmAdd = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithText("2 selected").assertIsDisplayed()
        composeRule.onNodeWithText("Add Selected Apps (2)").assertIsEnabled()
    }

    @Test
    fun clockStudioExitsImmediatelyOnBackWhenUnchanged() {
        var backCalled = false
        composeRule.setContent {
            OxamTheme {
                ClockStudioScreen(
                    savedClockStyle = ClockStyleId.MINIMAL,
                    onSaveClock = {},
                    onBack = { backCalled = true }
                )
            }
        }

        // Tapping back when preview matches saved clock exits immediately
        composeRule.onNodeWithTag("clock_studio_back_button").performClick()
        assertTrue(backCalled)
    }

    @Test
    fun clockStudioShowsDiscardConfirmationOnBackWhenUnsaved() {
        var backCalled = false
        composeRule.setContent {
            OxamTheme {
                ClockStudioScreen(
                    savedClockStyle = ClockStyleId.MINIMAL,
                    onSaveClock = {},
                    onBack = { backCalled = true }
                )
            }
        }

        // Scroll to and tap a different clock card (e.g. Pulse)
        composeRule.onNodeWithTag("clock_studio_grid")
            .performScrollToNode(hasTestTag("clock_card_${ClockStyleId.PULSE.id}"))
        composeRule.onNodeWithTag("clock_card_${ClockStyleId.PULSE.id}").performClick()
        composeRule.waitForIdle()

        // Tap back arrow
        composeRule.onNodeWithTag("clock_studio_back_button").performClick()

        // Discard dialog must be displayed, back callback should NOT have been invoked yet
        assertFalse(backCalled)
        composeRule.onNodeWithTag("clock_studio_discard_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Discard Unsaved Clock?").assertIsDisplayed()

        // Tap Keep Editing
        composeRule.onNodeWithTag("discard_dialog_cancel_button").performClick()
        assertFalse(backCalled)

        // Tap back arrow again and choose Discard & Exit
        composeRule.onNodeWithTag("clock_studio_back_button").performClick()
        composeRule.onNodeWithTag("discard_dialog_confirm_button").performClick()
        assertTrue(backCalled)
    }

    @Test
    fun myAppsScreenShowsRemoveConfirmationDialog() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = OxamViewModel(app)

        val testState = OxamUiState(
            protectedApps = listOf(
                ProtectedApp(
                    packageName = "com.demo.chat",
                    appName = "Demo Chat",
                    category = "Messaging",
                    addedAt = 1000L,
                    selectedStatus = true,
                    protectionStatus = AppProtectionStatus.PAUSED,
                    isInstalledOnDevice = true
                )
            )
        )

        composeRule.setContent {
            OxamTheme {
                MyAppsScreen(
                    uiState = testState,
                    viewModel = vm,
                    onOpenInstalledApps = {}
                )
            }
        }

        composeRule.onNodeWithText("Demo Chat").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Remove Demo Chat").performClick()

        // Verify confirmation dialog appears
        composeRule.onNodeWithTag("remove_app_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Remove Demo Chat?").assertIsDisplayed()

        // Tap Cancel
        composeRule.onNodeWithTag("cancel_remove_app_button").performClick()
    }
}
