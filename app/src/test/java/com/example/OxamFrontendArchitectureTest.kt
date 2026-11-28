package com.example

import android.app.AppOpsManager
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppDiscoveryState
import com.example.model.AppKind
import com.example.model.BlockedApp
import com.example.model.InstalledAppCandidate
import com.example.model.OxamMainTab
import com.example.model.OxamUiState
import com.example.model.ProtectionDurationConfig
import com.example.model.ProtectionSessionRecord
import com.example.platform.app_discovery.InstalledAppDiscoveryManager
import com.example.security.OxamSecureStore
import com.example.service.OxamAccessibilityService
import com.example.service.OxamShieldRepository
import com.example.service.ShieldEngineConfig
import com.example.session.ProtectionSessionManager
import com.example.session.ProtectionSessionState
import com.example.session.RecoveryManager
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.InstalledAppsScreen
import com.example.ui.screens.MyAppsScreen
import com.example.ui.screens.OxamMainShell
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.OxamTheme
import com.example.viewmodel.OxamViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OxamFrontendArchitectureTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        OxamSecureStore.clearForTesting(context)
        ProtectionSessionManager.resetForTesting()
        RecoveryManager.resetForTesting()
        OxamShieldRepository.resetTelemetryForTesting()
    }

    @After
    fun tearDown() {
        OxamSecureStore.clearForTesting(context)
        ProtectionSessionManager.resetForTesting()
        RecoveryManager.resetForTesting()
        OxamShieldRepository.resetTelemetryForTesting()
        Dispatchers.resetMain()
    }

    private fun setAccessibilityAndUsageEnabled(enabled: Boolean) {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            if (enabled) 1 else 0
        )
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            if (enabled) "${context.packageName}/${OxamAccessibilityService::class.java.name}" else ""
        )
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val shadowAppOps = Shadows.shadowOf(appOps)
        shadowAppOps.setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            context.applicationInfo.uid,
            context.packageName,
            if (enabled) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_ERRORED
        )
    }

    private fun registerInstalledLaunchableApp(
        pkgName: String,
        label: String,
        category: Int = ApplicationInfo.CATEGORY_SOCIAL,
        flags: Int = 0
    ) {
        val shadowPm = Shadows.shadowOf(context.packageManager)
        val appInfo = ApplicationInfo().apply {
            packageName = pkgName
            nonLocalizedLabel = label
            this.category = category
            this.flags = flags
        }
        val pkgInfo = PackageInfo().apply {
            packageName = pkgName
            applicationInfo = appInfo
        }
        shadowPm.installPackage(pkgInfo)

        val actInfo = ActivityInfo().apply {
            packageName = pkgName
            name = "$pkgName.MainActivity"
            applicationInfo = appInfo
            exported = true
        }
        val resolveInfo = ResolveInfo().apply {
            activityInfo = actInfo
            nonLocalizedLabel = label
        }
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(pkgName)
        }
        @Suppress("DEPRECATION")
        shadowPm.addResolveInfoForIntent(launcherIntent, resolveInfo)

        val comp = ComponentName(pkgName, "$pkgName.MainActivity")
        shadowPm.addActivityIfNotPresent(comp)
        val filter = IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        shadowPm.addIntentFilterForActivity(comp, filter)
    }

    @Test
    fun `4-tab shell navigates across Home MyApps Activity Settings without 5th Add Apps tab and opens InstalledApps from MyApps`() {
        var discoveryLoaded = false

        composeTestRule.setContent {
            OxamTheme {
                OxamMainShell(
                    uiState = OxamUiState(
                        accessibilityGranted = true,
                        usageAccessGranted = true,
                        appDiscoveryState = AppDiscoveryState(
                            candidates = listOf(
                                InstalledAppCandidate("com.reddit.frontpage", "Reddit", "Social", false, true)
                            )
                        )
                    ),
                    onRefreshPermissions = {},
                    onToggleProtection = {},
                    onResetTimer = {},
                    onSelectDurationMinutes = { null },
                    onOpenPermissionsSetup = {},
                    onOpenAccessibilitySettings = {},
                    onOpenUsageAccessSettings = {},
                    onOpenBatteryOptimizationSettings = {},
                    onOpenAppInfoForRestrictedSettings = {},
                    onOpenOemBackgroundSettings = {},
                    buildDeviceAdminIntent = { Intent() },
                    onRunRecoveryCheck = {},
                    onConfirmEmergencyUnlock = {},
                    onConfirmEndSessionViaPolicy = {},
                    onDismissEmergencySheet = {},
                    onRelockImmediately = {},
                    onStartFocusMode = {},
                    onLoadInstalledApps = { discoveryLoaded = true },
                    onAddSelectedInstalledApps = {},
                    onToggleAppBlock = {},
                    onRemoveProtectedApp = {},
                    onClearMyAppsFeedback = {},
                    onSetLimitAlertsEnabled = {},
                    onSetStrictLockActive = {},
                    onRequestEmergencyUnlock = {},
                    onSignOut = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Exactly 4 bottom nav tabs exist (no 5th Add Apps tab)
        composeTestRule.onNodeWithTag("nav_tab_tab_home").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_tab_my_apps").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_tab_activity").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_tab_settings").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("Add Apps").fetchSemanticsNodes().size)

        // Navigate to My Apps -> "+ Add Apps" lives inside My Apps
        composeTestRule.onNodeWithTag("nav_tab_tab_my_apps").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("my_apps_add_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(discoveryLoaded)
        composeTestRule.onNodeWithTag("installed_apps_screen").assertIsDisplayed()

        // Navigate back from InstalledAppsScreen to My Apps
        composeTestRule.onNodeWithTag("installed_apps_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("my_apps_add_button").assertIsDisplayed()

        // Navigate to Activity tab (empty state)
        composeTestRule.onNodeWithTag("nav_tab_tab_activity").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("activity_empty_state").assertIsDisplayed()

        // Navigate to Settings tab
        composeTestRule.onNodeWithTag("nav_tab_tab_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_section_account").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_section_protection").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w840dp-h800dp")
    fun `adaptive NavigationRail renders on expanded tablet screen width`() {
        composeTestRule.setContent {
            OxamTheme {
                OxamMainShell(
                    uiState = OxamUiState(accessibilityGranted = true, usageAccessGranted = true),
                    onRefreshPermissions = {},
                    onToggleProtection = {},
                    onResetTimer = {},
                    onSelectDurationMinutes = { null },
                    onOpenPermissionsSetup = {},
                    onOpenAccessibilitySettings = {},
                    onOpenUsageAccessSettings = {},
                    onOpenBatteryOptimizationSettings = {},
                    onOpenAppInfoForRestrictedSettings = {},
                    onOpenOemBackgroundSettings = {},
                    buildDeviceAdminIntent = { Intent() },
                    onRunRecoveryCheck = {},
                    onConfirmEmergencyUnlock = {},
                    onConfirmEndSessionViaPolicy = {},
                    onDismissEmergencySheet = {},
                    onRelockImmediately = {},
                    onStartFocusMode = {},
                    onLoadInstalledApps = {},
                    onAddSelectedInstalledApps = {},
                    onToggleAppBlock = {},
                    onRemoveProtectedApp = {},
                    onClearMyAppsFeedback = {},
                    onSetLimitAlertsEnabled = {},
                    onSetStrictLockActive = {},
                    onRequestEmergencyUnlock = {},
                    onSignOut = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("rail_tab_tab_home").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rail_tab_tab_my_apps").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rail_tab_tab_activity").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rail_tab_tab_settings").assertIsDisplayed()
    }

    @Test
    fun `InstalledAppDiscoveryManager excludes Oxam and critical system packages and handles empty discovery`() {
        // Fresh Robolectric PackageManager without custom launcher intents returns safe empty list
        val emptyState = InstalledAppDiscoveryManager.discoverLaunchableApps(context, emptySet())
        assertNull(emptyState.errorMessage)
        assertTrue(emptyState.candidates.isEmpty())

        // Install Oxam itself, critical Settings, and user apps
        registerInstalledLaunchableApp(context.packageName, "Oxam")
        registerInstalledLaunchableApp("com.android.settings", "Settings", ApplicationInfo.CATEGORY_UNDEFINED, ApplicationInfo.FLAG_SYSTEM)
        registerInstalledLaunchableApp("com.reddit.frontpage", "Reddit", ApplicationInfo.CATEGORY_SOCIAL)
        registerInstalledLaunchableApp("com.twitter.android", "X", ApplicationInfo.CATEGORY_SOCIAL)

        val state = InstalledAppDiscoveryManager.discoverLaunchableApps(
            context = context,
            alreadyProtectedPackages = setOf("com.twitter.android")
        )

        val pkgs = state.candidates.map { it.packageName }.toSet()
        assertFalse(context.packageName in pkgs)
        assertFalse("com.android.settings" in pkgs)
        assertTrue("com.reddit.frontpage" in pkgs)
        assertTrue("com.twitter.android" in pkgs)
        assertTrue(state.candidates.first { it.packageName == "com.twitter.android" }.alreadyAdded)
        assertFalse(state.candidates.first { it.packageName == "com.reddit.frontpage" }.alreadyAdded)
        assertTrue(InstalledAppDiscoveryManager.isPackageInstalledAndSupported(context, "com.reddit.frontpage"))
        assertFalse(InstalledAppDiscoveryManager.isPackageInstalledAndSupported(context, "com.nonexistent.app"))
    }

    @Test
    fun `InstalledAppsScreen preserves multi-selection across search and disables confirm when zero selected`() {
        val candidates = listOf(
            InstalledAppCandidate("com.reddit.frontpage", "Reddit", "Social"),
            InstalledAppCandidate("com.zhiliaoapp.musically", "TikTok", "Video"),
            InstalledAppCandidate("com.already.added", "Slack", "Productivity", alreadyAdded = true),
            InstalledAppCandidate("com.unsupported.sys", "SysUI", "System", isSupported = false, unsupportedReason = "Critical system package")
        )
        var confirmed: List<InstalledAppCandidate> = emptyList()

        composeTestRule.setContent {
            OxamTheme {
                InstalledAppsScreen(
                    discoveryState = AppDiscoveryState(isLoading = false, candidates = candidates),
                    onLoadInstalledApps = {},
                    onConfirmSelection = { confirmed = it },
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Button disabled when 0 selected
        composeTestRule.onNodeWithTag("add_selected_apps_button").assertIsNotEnabled()

        // Select Reddit
        composeTestRule.onNodeWithTag("installed_app_row_com.reddit.frontpage").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_selected_apps_button").assertIsEnabled()

        // Filter for TikTok, select it, then clear filter -> selection count should be 2
        composeTestRule.onNodeWithTag("installed_apps_search_input").performTextInput("TikTok")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("installed_app_row_com.zhiliaoapp.musically").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("installed_apps_search_clear").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Add Selected Apps (2)").assertIsDisplayed()

        // Click Add Selected Apps -> returns both selected apps
        composeTestRule.onNodeWithTag("add_selected_apps_button").performClick()
        assertEquals(setOf("com.reddit.frontpage", "com.zhiliaoapp.musically"), confirmed.map { it.packageName }.toSet())
    }

    @Test
    fun `MyAppsScreen supports search filtering app toggling removal and active session removal policy`() {
        var removedId: String? = null
        var toggledId: String? = null

        composeTestRule.setContent {
            OxamTheme {
                MyAppsScreen(
                    uiState = OxamUiState(
                        apps = listOf(
                            BlockedApp("instagram", "Instagram", setOf("com.instagram.android"), "Reels", 0, 0, isBlocked = true, kind = AppKind.INSTAGRAM),
                            BlockedApp("com.reddit.frontpage", "Reddit", setOf("com.reddit.frontpage"), "App Guard", 0, 0, isBlocked = true, kind = AppKind.CUSTOM, category = "Social")
                        ),
                        myAppsFeedbackMessage = "Turn off Protection before removing Reddit."
                    ),
                    onOpenAddApps = {},
                    onToggleAppBlock = { toggledId = it },
                    onRemoveApp = { removedId = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("my_apps_feedback_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("my_apps_search_input").performTextInput("Reddit")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reddit").assertIsDisplayed()

        composeTestRule.onNodeWithTag("toggle_com.reddit.frontpage").performClick()
        assertEquals("com.reddit.frontpage", toggledId)

        composeTestRule.onNodeWithTag("remove_app_com.reddit.frontpage").performClick()
        assertEquals("com.reddit.frontpage", removedId)
    }

    @Test
    fun `ViewModel persists added apps custom duration and verified session history across cold restart`() = runTest(testDispatcher) {
        setAccessibilityAndUsageEnabled(true)
        OxamShieldRepository.setServiceConnected(connected = true, operational = true)
        registerInstalledLaunchableApp("com.reddit.frontpage", "Reddit")

        val vm1 = OxamViewModel()
        vm1.hydrateFromSecureStore(context)

        // Add installed app + prevent duplicate + validate uninstalled rejection
        vm1.addSelectedInstalledApps(
            context,
            listOf(
                InstalledAppCandidate("com.reddit.frontpage", "Reddit", "Social"),
                InstalledAppCandidate("com.reddit.frontpage", "Reddit", "Social"),
                InstalledAppCandidate("com.missing.app", "Missing", "Social")
            )
        )
        assertTrue(vm1.uiState.value.apps.any { it.primaryPackageName == "com.reddit.frontpage" })
        assertEquals(1, vm1.uiState.value.apps.count { it.primaryPackageName == "com.reddit.frontpage" })
        assertFalse(vm1.uiState.value.apps.any { it.primaryPackageName == "com.missing.app" })
        assertTrue("com.reddit.frontpage" in OxamShieldRepository.config.value.blockedPackages)

        // Custom duration validation
        assertNotNull(vm1.selectDurationMinutes(context, 0))
        assertNotNull(vm1.selectDurationMinutes(context, -5))
        assertNotNull(vm1.selectDurationMinutes(context, ProtectionDurationConfig.MAX_CUSTOM_MINUTES + 1))
        assertNull(vm1.selectDurationMinutes(context, 90))
        assertEquals(90, vm1.uiState.value.selectedDurationMinutes)

        // Start & end session to generate verified session history record
        vm1.onProtectionToggleFromUi(context)
        assertTrue(vm1.uiState.value.isProtectionActive)
        assertFalse(vm1.removeProtectedApp(context, "com.reddit.frontpage")) // Blocked during active strict session
        vm1.confirmEndSessionViaPolicy(context)
        assertFalse(vm1.uiState.value.isProtectionActive)
        assertTrue(vm1.uiState.value.sessionHistory.isNotEmpty())

        // Cold restart with fresh ViewModel
        val vm2 = OxamViewModel()
        vm2.hydrateFromSecureStore(context)
        assertTrue(vm2.uiState.value.apps.any { it.primaryPackageName == "com.reddit.frontpage" })
        assertEquals(90, vm2.uiState.value.selectedDurationMinutes)
        assertTrue(vm2.uiState.value.sessionHistory.isNotEmpty())

        // Removal succeeds once protection is OFF
        assertTrue(vm2.removeProtectedApp(context, "com.reddit.frontpage"))
        assertFalse(vm2.uiState.value.apps.any { it.primaryPackageName == "com.reddit.frontpage" })
    }

    @Test
    fun `Protection ON fails gracefully without required permissions or 0 apps and handles service disconnection`() = runTest(testDispatcher) {
        val vm = OxamViewModel()
        setAccessibilityAndUsageEnabled(false)
        vm.hydrateFromSecureStore(context)

        // Cannot start without required permissions
        vm.onProtectionToggleFromUi(context)
        assertFalse(vm.uiState.value.isProtectionActive)
        assertNotNull(vm.uiState.value.protectionFeedbackMessage)

        // Cannot start with 0 selected apps even when permissions granted
        setAccessibilityAndUsageEnabled(true)
        OxamShieldRepository.setServiceConnected(connected = true, operational = true)
        vm.refreshSystemPermissions(context)
        vm.uiState.value.apps.filter { it.isBlocked }.forEach { vm.toggleAppBlock(it.id) }
        vm.onProtectionToggleFromUi(context)
        assertFalse(vm.uiState.value.isProtectionActive)
        assertTrue(vm.uiState.value.protectionFeedbackMessage.orEmpty().contains("My Apps"))

        // Re-enable Instagram & start cleanly
        vm.toggleAppBlock("instagram")
        vm.onProtectionToggleFromUi(context)
        assertTrue(vm.uiState.value.isProtectionActive)

        // Simulate unexpected service disconnection -> transitions to DEGRADED/RECOVERING, never silently reports healthy
        OxamShieldRepository.setServiceConnected(connected = false, operational = false)
        setAccessibilityAndUsageEnabled(false)
        vm.refreshSystemPermissions(context)
        assertFalse(vm.uiState.value.isProtectionActive)
        assertEquals(ProtectionSessionState.DEGRADED, vm.uiState.value.sessionState)
    }

    @Test
    fun `OxamAccessibilityService blocks custom user apps during active session while keeping selective filtering for Instagram`() {
        val service = OxamAccessibilityService()
        val blockedSet = setOf(ShieldEngineConfig.PACKAGE_INSTAGRAM, "com.reddit.frontpage")

        // Inactive session -> custom app not blocked
        assertFalse(
            service.shouldBlockCustomAppDuringSession(
                config = ShieldEngineConfig(
                    isStrictLockActive = false,
                    temporaryUnlockActive = false,
                    blockedPackages = blockedSet
                ),
                pkg = "com.reddit.frontpage"
            )
        )

        // Active session -> custom app blocked, Instagram NOT full-app blocked (selective Reels only)
        assertTrue(
            service.shouldBlockCustomAppDuringSession(
                config = ShieldEngineConfig(
                    isStrictLockActive = true,
                    temporaryUnlockActive = false,
                    blockedPackages = blockedSet
                ),
                pkg = "com.reddit.frontpage"
            )
        )
        assertFalse(
            service.shouldBlockCustomAppDuringSession(
                config = ShieldEngineConfig(
                    isStrictLockActive = true,
                    temporaryUnlockActive = false,
                    blockedPackages = blockedSet
                ),
                pkg = ShieldEngineConfig.PACKAGE_INSTAGRAM
            )
        )

        // Temporary emergency unlock pauses custom app block
        assertFalse(
            service.shouldBlockCustomAppDuringSession(
                config = ShieldEngineConfig(
                    isStrictLockActive = true,
                    temporaryUnlockActive = true,
                    blockedPackages = blockedSet
                ),
                pkg = "com.reddit.frontpage"
            )
        )

        // Selective Reels node still works independently
        val reelsNode = AccessibilityNodeInfo.obtain().apply {
            packageName = ShieldEngineConfig.PACKAGE_INSTAGRAM
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager"
        }
        assertNotNull(service.detectShortFormVideoInterface(reelsNode, ShieldEngineConfig.PACKAGE_INSTAGRAM))
        reelsNode.recycle()
    }

    @Test
    fun `ActivityScreen displays verified session summary metrics and session list`() {
        val now = 1_700_000_000_000L
        val records = listOf(
            ProtectionSessionRecord(
                sessionId = "s1",
                startTimeMillis = now - 1_800_000L,
                endTimeMillis = now,
                targetDurationSeconds = 1800,
                actualDurationSeconds = 1800,
                selectedPackages = listOf(ShieldEngineConfig.PACKAGE_INSTAGRAM, "com.reddit.frontpage"),
                sessionStatus = ProtectionSessionState.COMPLETED
            ),
            ProtectionSessionRecord(
                sessionId = "s2",
                startTimeMillis = now - 3_600_000L,
                endTimeMillis = now - 3_000_000L,
                targetDurationSeconds = 1800,
                actualDurationSeconds = 600,
                selectedPackages = listOf(ShieldEngineConfig.PACKAGE_YOUTUBE),
                sessionStatus = ProtectionSessionState.CANCELLED
            )
        )

        composeTestRule.setContent {
            OxamTheme {
                ActivityScreen(uiState = OxamUiState(sessionHistory = records))
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("activity_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("40m").assertIsDisplayed()
        composeTestRule.onNodeWithTag("activity_session_s1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("activity_session_s2").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 protected apps").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 protected app").assertIsDisplayed()
    }

    @Test
    fun `SettingsScreen renders all 5 sections and opens Support legal info dialogs and Sign-In notice`() {
        var returnedToSignIn = false
        composeTestRule.setContent {
            OxamTheme {
                SettingsScreen(
                    uiState = OxamUiState(accessibilityGranted = true, usageAccessGranted = true),
                    onRefreshPermissions = {},
                    onOpenPermissionsSetup = {},
                    onOpenAccessibilitySettings = {},
                    onOpenUsageAccessSettings = {},
                    onOpenBatteryOptimizationSettings = {},
                    onOpenAppInfoForRestrictedSettings = {},
                    onOpenOemBackgroundSettings = {},
                    buildDeviceAdminIntent = { Intent() },
                    onSetLimitAlertsEnabled = {},
                    onSetStrictLockActive = {},
                    onRequestEmergencyUnlock = {},
                    onRunRecoveryCheck = {},
                    onSignOut = { returnedToSignIn = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_section_account").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_section_protection").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_section_preferences").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_section_security").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_section_support").performScrollTo().assertIsDisplayed()

        // Privacy Policy modal
        composeTestRule.onNodeWithTag("settings_privacy_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_info_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Close").performClick()
        composeTestRule.waitForIdle()

        // UI-only Google Sign-In status banner
        composeTestRule.onNodeWithTag("settings_google_signin_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_info_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Close").performClick()
        composeTestRule.waitForIdle()

        // Return to Sign-In button
        composeTestRule.onNodeWithTag("logout_button").performScrollTo().performClick()
        assertTrue(returnedToSignIn)
    }
}
