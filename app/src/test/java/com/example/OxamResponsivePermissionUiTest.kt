package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.model.OxamUiState
import com.example.permission.AccessibilityStateMachine
import com.example.permission.OnboardingStep
import com.example.permission.PermissionFlowState
import com.example.permission.PermissionId
import com.example.permission.SmartPermissionManager
import com.example.security.OxamSecureStore
import com.example.service.OxamAccessibilityService
import com.example.service.OxamShieldRepository
import com.example.ui.components.PermissionStatusBadge
import com.example.ui.haptics.ProvideOxamHaptics
import com.example.ui.screens.PermissionsScreen
import com.example.ui.theme.OxamTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class OxamResponsivePermissionUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var store: OxamSecureStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("oxam_fallback_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("oxam_secure_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        OxamShieldRepository.setServiceConnected(false)
        store = OxamSecureStore(app)
    }

    @Test
    fun initialAndroid13LaunchNeverShowsRestrictedSettingsRecoveryCard() {
        val snapshot = SmartPermissionManager.inspect(app, store)
        val state = OxamUiState(
            permissionSnapshot = snapshot,
            onboardingStep = OnboardingStep.ACCESSIBILITY,
            isPermissionOnboardingCompleted = false
        )

        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    PermissionsScreen(
                        uiState = state,
                        onRefreshPermissions = {},
                        onOpenAccessibility = {},
                        onOpenRestrictedSettings = {},
                        onOpenUsageAccess = {},
                        onOpenBatteryOptimization = {},
                        onMarkNotificationsRequested = {},
                        onOpenNotificationSettings = {},
                        onLaunchDeviceAdmin = {},
                        onContinueToApp = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("onboarding_step_accessibility").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("open_accessibility_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("restricted_settings_recovery_card").assertDoesNotExist()
        composeRule.onNodeWithTag("accessibility_service_recovery_card").assertDoesNotExist()

        // Also check All Permissions overview does not falsely display Restricted Settings Recovery
        composeRule.onNodeWithTag("mode_all_permissions").performScrollTo().performClick()
        composeRule.onNodeWithTag("permission_card_accessibility").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("restricted_settings_recovery_card").assertDoesNotExist()
    }

    @Test
    fun suspectedStateOffersConfirmationActionAndConfirmedShowsRestrictedRecovery() {
        store.recordAccessibilitySettingsOpened()
        val suspectedSnapshot = SmartPermissionManager.inspect(app, store)
        assertEqualsState(AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED, suspectedSnapshot.accessibilityState)

        var confirmClicked = false
        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    PermissionsScreen(
                        uiState = OxamUiState(
                            permissionSnapshot = suspectedSnapshot,
                            onboardingStep = OnboardingStep.ACCESSIBILITY
                        ),
                        onRefreshPermissions = {},
                        onOpenAccessibility = {},
                        onOpenRestrictedSettings = {},
                        onOpenUsageAccess = {},
                        onOpenBatteryOptimization = {},
                        onMarkNotificationsRequested = {},
                        onOpenNotificationSettings = {},
                        onLaunchDeviceAdmin = {},
                        onConfirmRestrictedBlocked = { confirmClicked = true },
                        onContinueToApp = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("confirm_restricted_blocked_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("restricted_settings_recovery_card").assertDoesNotExist()
        composeRule.onNodeWithTag("confirm_restricted_blocked_button").performClick()
        assertTrue(confirmClicked)
    }

    @Test
    fun confirmedRestrictedStateDisplaysRestrictedRecoveryCard() {
        store.setRestrictedSettingsConfirmed(true)
        val confirmedSnapshot = SmartPermissionManager.inspect(app, store)

        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    PermissionsScreen(
                        uiState = OxamUiState(
                            permissionSnapshot = confirmedSnapshot,
                            onboardingStep = OnboardingStep.ACCESSIBILITY_RESTRICTED
                        ),
                        onRefreshPermissions = {},
                        onOpenAccessibility = {},
                        onOpenRestrictedSettings = {},
                        onOpenUsageAccess = {},
                        onOpenBatteryOptimization = {},
                        onMarkNotificationsRequested = {},
                        onOpenNotificationSettings = {},
                        onLaunchDeviceAdmin = {},
                        onContinueToApp = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("restricted_settings_recovery_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("restricted_open_app_info_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun disconnectedAccessibilityShowsServiceRecoveryWithoutRestrictedRecovery() {
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        OxamShieldRepository.setServiceConnected(false)

        val snapshot = SmartPermissionManager.inspect(app, store)
        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    PermissionsScreen(
                        uiState = OxamUiState(
                            permissionSnapshot = snapshot,
                            onboardingStep = OnboardingStep.ACCESSIBILITY,
                            isPermissionOnboardingCompleted = true
                        ),
                        onRefreshPermissions = {},
                        onOpenAccessibility = {},
                        onOpenRestrictedSettings = {},
                        onOpenUsageAccess = {},
                        onOpenBatteryOptimization = {},
                        onMarkNotificationsRequested = {},
                        onOpenNotificationSettings = {},
                        onLaunchDeviceAdmin = {},
                        onContinueToApp = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("accessibility_service_recovery_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("service_recovery_verify_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("restricted_settings_recovery_card").assertDoesNotExist()
    }

    @Test
    fun permissionDetailScreenOpensAndReturnsCleanlyOnBack() {
        val snapshot = SmartPermissionManager.inspect(app, store)
        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    PermissionsScreen(
                        uiState = OxamUiState(
                            permissionSnapshot = snapshot,
                            onboardingStep = OnboardingStep.WELCOME,
                            isPermissionOnboardingCompleted = true
                        ),
                        onRefreshPermissions = {},
                        onOpenAccessibility = {},
                        onOpenRestrictedSettings = {},
                        onOpenUsageAccess = {},
                        onOpenBatteryOptimization = {},
                        onMarkNotificationsRequested = {},
                        onOpenNotificationSettings = {},
                        onLaunchDeviceAdmin = {},
                        onContinueToApp = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("permission_details_accessibility").performScrollTo().performClick()
        composeRule.onNodeWithTag("permission_detail_screen_accessibility").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_verify_permission_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("permission_detail_back_button").performClick()
        composeRule.onNodeWithTag("permission_card_accessibility").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun allPermissionFlowBadgesRenderVisibly() {
        composeRule.setContent {
            OxamTheme {
                Column {
                    PermissionFlowState.entries.forEach { state ->
                        PermissionStatusBadge(flowState = state)
                    }
                }
            }
        }
        composeRule.onNodeWithText("Not Requested").assertIsDisplayed()
        composeRule.onNodeWithText("Required").assertIsDisplayed()
        composeRule.onNodeWithText("Waiting for User").assertIsDisplayed()
        composeRule.onNodeWithText("Verifying").assertIsDisplayed()
        composeRule.onNodeWithText("Granted").assertIsDisplayed()
        composeRule.onNodeWithText("Restricted").assertIsDisplayed()
        composeRule.onNodeWithText("Revoked").assertIsDisplayed()
        composeRule.onNodeWithText("Error").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun narrow320dpWithLargeFontScaleRendersWithoutHorizontalOverflow() {
        val snapshot = SmartPermissionManager.inspect(app, store)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)
            ) {
                OxamTheme {
                    ProvideOxamHaptics {
                        PermissionsScreen(
                            uiState = OxamUiState(
                                permissionSnapshot = snapshot,
                                onboardingStep = OnboardingStep.ACCESSIBILITY,
                                isPermissionOnboardingCompleted = true
                            ),
                            onRefreshPermissions = {},
                            onOpenAccessibility = {},
                            onOpenRestrictedSettings = {},
                            onOpenUsageAccess = {},
                            onOpenBatteryOptimization = {},
                            onMarkNotificationsRequested = {},
                            onOpenNotificationSettings = {},
                            onLaunchDeviceAdmin = {},
                            onContinueToApp = {}
                        )
                    }
                }
            }
        }

        val cardBounds = composeRule.onNodeWithTag("permission_card_accessibility").getUnclippedBoundsInRoot()
        assertTrue("Card width must fit inside 320dp viewport", cardBounds.right <= 320.dp)
        assertTrue("Card must have positive width", cardBounds.right > cardBounds.left)
        composeRule.onNodeWithTag("permission_action_accessibility").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("permission_details_accessibility").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp")
    fun standard360dpRendersAllPermissionCardsCleanly() {
        val snapshot = SmartPermissionManager.inspect(app, store)
        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    PermissionsScreen(
                        uiState = OxamUiState(
                            permissionSnapshot = snapshot,
                            isPermissionOnboardingCompleted = true
                        ),
                        onRefreshPermissions = {},
                        onOpenAccessibility = {},
                        onOpenRestrictedSettings = {},
                        onOpenUsageAccess = {},
                        onOpenBatteryOptimization = {},
                        onMarkNotificationsRequested = {},
                        onOpenNotificationSettings = {},
                        onLaunchDeviceAdmin = {},
                        onContinueToApp = {}
                    )
                }
            }
        }

        PermissionId.entries
            .filter { it != PermissionId.OVERLAY }
            .forEach { id ->
                val tag = "permission_card_${id.name.lowercase()}"
                composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
                val bounds = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                assertTrue("$tag exceeds 360dp width", bounds.right <= 360.dp)
            }
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp")
    fun tablet800dpRendersTwoColumnBalancedGridWithoutOverflow() {
        val snapshot = SmartPermissionManager.inspect(app, store)
        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    PermissionsScreen(
                        uiState = OxamUiState(
                            permissionSnapshot = snapshot,
                            isPermissionOnboardingCompleted = true
                        ),
                        onRefreshPermissions = {},
                        onOpenAccessibility = {},
                        onOpenRestrictedSettings = {},
                        onOpenUsageAccess = {},
                        onOpenBatteryOptimization = {},
                        onMarkNotificationsRequested = {},
                        onOpenNotificationSettings = {},
                        onLaunchDeviceAdmin = {},
                        onContinueToApp = {}
                    )
                }
            }
        }

        val accBounds = composeRule.onNodeWithTag("permission_card_accessibility").getUnclippedBoundsInRoot()
        val usageBounds = composeRule.onNodeWithTag("permission_card_usage_access").getUnclippedBoundsInRoot()
        assertTrue("Accessibility and Usage cards should share row on 800dp tablet", usageBounds.left > accBounds.left)
        assertTrue("Usage card must fit inside 800dp viewport", usageBounds.right <= 800.dp)
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp")
    fun landscape640dpRendersScrollableSetupCleanly() {
        val snapshot = SmartPermissionManager.inspect(app, store)
        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    PermissionsScreen(
                        uiState = OxamUiState(
                            permissionSnapshot = snapshot,
                            onboardingStep = OnboardingStep.ACCESSIBILITY,
                            isPermissionOnboardingCompleted = false
                        ),
                        onRefreshPermissions = {},
                        onOpenAccessibility = {},
                        onOpenRestrictedSettings = {},
                        onOpenUsageAccess = {},
                        onOpenBatteryOptimization = {},
                        onMarkNotificationsRequested = {},
                        onOpenNotificationSettings = {},
                        onLaunchDeviceAdmin = {},
                        onContinueToApp = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("onboarding_step_accessibility").assertIsDisplayed()
        composeRule.onNodeWithTag("open_accessibility_button").performScrollTo().assertIsDisplayed()
    }

    private fun assertEqualsState(expected: AccessibilityStateMachine, actual: AccessibilityStateMachine) {
        org.junit.Assert.assertEquals(expected, actual)
    }
}
