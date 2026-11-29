package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.clock.ClockRenderMode
import com.example.clock.ClockStyleId
import com.example.clock.ClockTimerState
import com.example.clock.toClockTimerState
import com.example.model.OxamUiState
import com.example.model.ProtectedApp
import com.example.model.ProtectionServiceState
import com.example.model.ServiceStatus
import com.example.security.OxamSecureStore
import com.example.service.OxamAccessibilityService
import com.example.service.OxamShieldRepository
import com.example.session.ProtectionSession
import com.example.session.SessionLifecycleState
import com.example.ui.clocks.OxamClockDisplay
import com.example.ui.haptics.ProvideOxamHaptics
import com.example.ui.screens.ClockStudioScreen
import com.example.ui.screens.OxamMainShell
import com.example.ui.theme.OxamTheme
import com.example.viewmodel.OxamViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OxamClockStudioTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var store: OxamSecureStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("oxam_fallback_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("oxam_secure_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        store = OxamSecureStore(app)
        OxamShieldRepository.setServiceConnected(false)
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
    }

    @Test
    fun exactlyTwentyDistinctClockDesignsExistWithSafeSignatureFallback() {
        val entries = ClockStyleId.entries
        assertEquals(20, entries.size)
        assertEquals(20, entries.map { it.id }.toSet().size)
        assertEquals(20, entries.map { it.displayName }.toSet().size)
        assertEquals(20, entries.map { it.number }.toSet().size)

        assertEquals(ClockStyleId.SIGNATURE, ClockStyleId.DEFAULT)
        assertEquals(ClockStyleId.SIGNATURE, store.readSelectedClockStyle())
        assertEquals(ClockStyleId.SIGNATURE, ClockStyleId.fromId(null))
        assertEquals(ClockStyleId.SIGNATURE, ClockStyleId.fromId(""))
        assertEquals(ClockStyleId.SIGNATURE, ClockStyleId.fromId("non_existent_clock_id"))
        assertEquals(ClockStyleId.ORBIT_PRO, ClockStyleId.fromId("orbit_pro"))
    }

    @Test
    fun clockPreferencePersistsAcrossStoreAndViewModelRestart() {
        store.saveSelectedClockStyle(ClockStyleId.EXECUTIVE)

        val freshStore = OxamSecureStore(app)
        assertEquals(ClockStyleId.EXECUTIVE, freshStore.readSelectedClockStyle())

        val vm = OxamViewModel(app)
        assertEquals(ClockStyleId.EXECUTIVE, vm.uiState.value.selectedClockStyle)

        vm.saveSelectedClockStyle(ClockStyleId.CHRONOGRAPH)
        val restartedVm = OxamViewModel(app)
        assertEquals(ClockStyleId.CHRONOGRAPH, restartedVm.uiState.value.selectedClockStyle)
    }

    @Test
    fun clockTimerStateMapsActualSessionCountdownAccurately() {
        val state = OxamUiState(
            activeSession = ProtectionSession(
                sessionId = "s_real",
                startTime = 1_000_000L,
                targetEndTime = 2_800_000L,
                durationMinutes = 30,
                sessionStatus = SessionLifecycleState.ACTIVE,
                strictModeEnabled = true
            ),
            serviceState = ProtectionServiceState(serviceStatus = ServiceStatus.CONNECTED),
            protectionRemainingSeconds = 900L,
            selectedClockStyle = ClockStyleId.RADIAL
        )

        val timerState = state.toClockTimerState()
        assertTrue(timerState.isProtectionActive)
        assertFalse(timerState.isDegraded)
        assertTrue(timerState.isStrictMode)
        assertEquals(900L, timerState.safeRemainingSeconds)
        assertEquals(1800L, timerState.safeTotalSeconds)
        assertEquals("00:15:00", timerState.formattedHms)
        assertEquals(50, timerState.progressPercentInt)
    }

    @Test
    fun allTwentyClocksRenderAcrossAllModesWithRealTimerData() {
        val sampleState = ClockTimerState(
            remainingSeconds = 1234L, // 00:20:34
            totalSeconds = 1800L,
            isProtectionActive = true,
            isStrictMode = false,
            statusLabel = "ACTIVE"
        )
        var currentStyle by mutableStateOf(ClockStyleId.SIGNATURE)
        var currentMode by mutableStateOf(ClockRenderMode.HERO)

        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    OxamClockDisplay(
                        style = currentStyle,
                        timerState = sampleState,
                        renderMode = currentMode
                    )
                }
            }
        }

        ClockStyleId.entries.forEach { style ->
            ClockRenderMode.entries.forEach { mode ->
                composeRule.runOnUiThread {
                    currentStyle = style
                    currentMode = mode
                }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("clock_display_${style.id}").assertIsDisplayed()
                composeRule
                    .onNodeWithContentDescription("${style.displayName} clock, ACTIVE, 00:20:34 remaining")
                    .assertIsDisplayed()
            }
        }
    }

    @Test
    fun clockStudioPreviewDoesNotActivateProtectionAndExitWithoutSavePreservesPreference() {
        var savedCallbackCount = 0
        var exited = false

        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    ClockStudioScreen(
                        savedClockStyle = ClockStyleId.SIGNATURE,
                        onSaveClock = { savedCallbackCount++ },
                        onBack = { exited = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Clock Studio").assertIsDisplayed()
        composeRule.onNodeWithText("Make every second yours.").assertIsDisplayed()

        // Scroll to clock 17 (Analog) and preview it
        composeRule.onNodeWithTag("clock_studio_grid")
            .performScrollToNode(hasTestTag("clock_card_${ClockStyleId.ANALOG.id}"))
        composeRule.onNodeWithTag("clock_card_${ClockStyleId.ANALOG.id}").performClick()
        composeRule.waitForIdle()

        // Toggle simulated OFF and ON states
        composeRule.onNodeWithTag("preview_state_off").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("preview_state_on").performClick()
        composeRule.waitForIdle()

        // Real protection session must remain untouched (IDLE)
        assertEquals(SessionLifecycleState.IDLE, store.readProtectionSession().sessionStatus)
        assertEquals(0, savedCallbackCount)

        // Exit without saving prompts discard confirmation and preserves Signature
        composeRule.onNodeWithTag("clock_studio_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clock_studio_discard_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("discard_dialog_confirm_button").performClick()
        composeRule.waitForIdle()
        assertTrue(exited)
        assertEquals(ClockStyleId.SIGNATURE, store.readSelectedClockStyle())
    }

    @Test
    fun endToEndHomeClockStudioSaveUpdatesHomeAndActiveSessionCountdown() {
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        OxamShieldRepository.setServiceConnected(true)
        val pkgInfo = android.content.pm.PackageInfo().apply { packageName = "com.demo.social" }
        org.robolectric.Shadows.shadowOf(app.packageManager).installPackage(pkgInfo)
        store.saveProtectedApps(
            listOf(
                ProtectedApp(
                    packageName = "com.demo.social",
                    appName = "Demo Social",
                    selectedStatus = true,
                    isInstalledOnDevice = true
                )
            )
        )

        val viewModel = OxamViewModel(app)
        composeRule.setContent {
            OxamTheme {
                ProvideOxamHaptics {
                    val liveUiState by viewModel.uiState.collectAsStateWithLifecycle()
                    OxamMainShell(
                        uiState = liveUiState,
                        viewModel = viewModel,
                        onNavigateToPermissions = {},
                        onLaunchDeviceAdmin = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Verify Home shows default Signature clock, Clock Studio button, no duplicate top-right Settings icon, and 4 bottom tabs
        composeRule.onNodeWithTag("clock_studio_button").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Open Settings").assertDoesNotExist()
        composeRule.onNodeWithTag("clock_display_${ClockStyleId.SIGNATURE.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_tab_my_apps").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_tab_activity").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_tab_settings").assertIsDisplayed()

        // Open Clock Studio
        composeRule.onNodeWithTag("clock_studio_button").performClick()
        composeRule.waitForIdle()

        // Scroll to Split Timer (11) and select + save
        composeRule.onNodeWithTag("clock_studio_grid")
            .performScrollToNode(hasTestTag("clock_card_${ClockStyleId.SPLIT_TIMER.id}"))
        composeRule.onNodeWithTag("clock_card_${ClockStyleId.SPLIT_TIMER.id}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_clock_button").performClick()
        composeRule.waitForIdle()

        // Preference persisted, ViewModel updated, and Home immediately renders Split Timer
        assertEquals(ClockStyleId.SPLIT_TIMER, store.readSelectedClockStyle())
        assertEquals(ClockStyleId.SPLIT_TIMER, viewModel.uiState.value.selectedClockStyle)
        composeRule.onNodeWithTag("clock_display_${ClockStyleId.SPLIT_TIMER.id}")
            .performScrollTo()
            .assertIsDisplayed()

        // Start real protection session and verify Split Timer renders active countdown
        composeRule.runOnUiThread {
            viewModel.activateProtection()
        }
        composeRule.waitForIdle()
        assertEquals(SessionLifecycleState.ACTIVE, viewModel.uiState.value.activeSession.sessionStatus)
        composeRule.onNodeWithTag("clock_display_${ClockStyleId.SPLIT_TIMER.id}")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("PROTECTION ON • ACTIVE")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
