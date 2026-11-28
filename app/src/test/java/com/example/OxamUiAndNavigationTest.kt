package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.model.ActivityLoadState
import com.example.model.AppDiscoveryState
import com.example.model.InstalledAppCandidate
import com.example.model.OxamUiState
import com.example.ui.screens.InstalledAppsScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.theme.OxamTheme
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
}
