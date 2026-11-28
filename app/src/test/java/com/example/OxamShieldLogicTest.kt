package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import com.example.security.OxamSecureStore
import com.example.service.OxamAccessibilityService
import com.example.service.OxamBootReceiver
import com.example.service.OxamDeviceAdminReceiver
import com.example.service.OxamDevicePolicyHelper
import com.example.service.OxamNotificationHelper
import com.example.service.OxamShieldRepository
import com.example.service.ShieldEngineConfig
import com.example.session.ProtectionSessionManager
import com.example.session.ProtectionSessionState
import com.example.session.RecoveryManager
import com.example.ui.haptics.HapticFeedbackManager
import com.example.ui.haptics.OxamHapticType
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OxamShieldLogicTest {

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

    private fun setAccessibilityEnabledInShadow(enabled: Boolean) {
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
    }

    @Test
    fun `detects Instagram Reels active player node`() {
        val service = OxamAccessibilityService()
        val root = AccessibilityNodeInfo.obtain().apply {
            packageName = ShieldEngineConfig.PACKAGE_INSTAGRAM
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager"
            text = "Reels"
        }

        val match = service.detectShortFormVideoInterface(root, ShieldEngineConfig.PACKAGE_INSTAGRAM)
        assertNotNull(match)
        root.recycle()
    }

    @Test
    fun `detects YouTube Shorts node and TikTok package`() {
        val service = OxamAccessibilityService()
        val ytNode = AccessibilityNodeInfo.obtain().apply {
            packageName = ShieldEngineConfig.PACKAGE_YOUTUBE
            contentDescription = "Shorts"
            isSelected = true
        }
        assertNotNull(service.detectShortFormVideoInterface(ytNode, ShieldEngineConfig.PACKAGE_YOUTUBE))
        ytNode.recycle()

        val tiktokNode = AccessibilityNodeInfo.obtain().apply {
            packageName = ShieldEngineConfig.PACKAGE_TIKTOK
        }
        assertEquals(
            "TikTok Feed",
            service.detectShortFormVideoInterface(tiktokNode, ShieldEngineConfig.PACKAGE_TIKTOK)
        )
        tiktokNode.recycle()
    }

    @Test
    fun `does not trigger Instagram block on unselected home screen`() {
        val service = OxamAccessibilityService()
        val root = AccessibilityNodeInfo.obtain().apply {
            packageName = ShieldEngineConfig.PACKAGE_INSTAGRAM
            viewIdResourceName = "com.instagram.android:id/feed_tab"
            text = "Home"
        }

        val match = service.detectShortFormVideoInterface(root, ShieldEngineConfig.PACKAGE_INSTAGRAM)
        assertNull(match)
        root.recycle()
    }

    @Test
    fun `detects Settings and Device Admin deactivation bypass attempts`() {
        val service = OxamAccessibilityService()

        val forceStopNode = AccessibilityNodeInfo.obtain().apply {
            packageName = "com.android.settings"
            text = "Oxam App Info - Force stop or Uninstall"
        }
        assertTrue(service.detectBypassAttempt(forceStopNode, "com.android.settings"))
        forceStopNode.recycle()

        val adminDeactivateNode = AccessibilityNodeInfo.obtain().apply {
            packageName = "com.android.settings"
            text = "Oxam Anti-Uninstall Guard - Deactivate this device admin app"
        }
        assertTrue(service.detectBypassAttempt(adminDeactivateNode, "com.android.settings"))
        adminDeactivateNode.recycle()

        val benignSettings = AccessibilityNodeInfo.obtain().apply {
            packageName = "com.android.settings"
            text = "Wi-Fi and Display Brightness"
        }
        assertFalse(service.detectBypassAttempt(benignSettings, "com.android.settings"))
        benignSettings.recycle()
    }

    @Test
    fun `detects Quick Settings tamper inside SystemUI while ignoring benign notifications`() {
        val service = OxamAccessibilityService()

        val qsPanelNode = AccessibilityNodeInfo.obtain().apply {
            packageName = "com.android.systemui"
            viewIdResourceName = "com.android.systemui:id/quick_settings_panel"
            text = "Wi-Fi"
            isClickable = true
        }
        assertTrue(service.detectQuickSettingsTamper(qsPanelNode))
        qsPanelNode.recycle()

        val multiNodeQs = listOf(
            OxamAccessibilityService.SystemUiNodeSnapshot(
                viewId = "com.android.systemui:id/quick_settings_panel",
                text = "",
                contentDescription = "",
                isClickable = false
            ),
            OxamAccessibilityService.SystemUiNodeSnapshot(
                viewId = "com.android.systemui:id/qs_tile",
                text = "wifi",
                contentDescription = "wi-fi",
                isClickable = true
            ),
            OxamAccessibilityService.SystemUiNodeSnapshot(
                viewId = "com.android.systemui:id/qs_tile",
                text = "airplane mode",
                contentDescription = "airplane mode",
                isClickable = true
            )
        )
        assertTrue(service.evaluateQuickSettingsTamper(multiNodeQs))

        val regularNotification = AccessibilityNodeInfo.obtain().apply {
            packageName = "com.android.systemui"
            viewIdResourceName = "com.android.systemui:id/notification_stack_scroller"
            text = "Message: Connected to office Wi-Fi"
        }
        assertFalse(service.detectQuickSettingsTamper(regularNotification))
        regularNotification.recycle()
    }

    @Test
    fun `OxamSecureStore persists elapsed protection timer when active and freezes when paused`() {
        val t0 = 1_700_000_000_000L
        OxamSecureStore.saveProtectionTimerState(
            context = context,
            isProtectionActive = true,
            elapsedProtectionSeconds = 100,
            blockedPackages = setOf(ShieldEngineConfig.PACKAGE_INSTAGRAM),
            nowMillis = t0
        )

        // 45 seconds later while active -> 145 seconds elapsed
        val activeSnapshot = OxamSecureStore.readSnapshot(context, nowMillis = t0 + 45_000L)
        assertTrue(activeSnapshot.isProtectionActive)
        assertEquals(145, activeSnapshot.elapsedProtectionSeconds)

        // Pause at 145 seconds -> remains 145 even 120 seconds later
        OxamSecureStore.saveProtectionTimerState(
            context = context,
            isProtectionActive = false,
            elapsedProtectionSeconds = 145,
            blockedPackages = setOf(ShieldEngineConfig.PACKAGE_INSTAGRAM),
            nowMillis = t0 + 45_000L
        )
        val pausedSnapshot = OxamSecureStore.readSnapshot(context, nowMillis = t0 + 165_000L)
        assertFalse(pausedSnapshot.isProtectionActive)
        assertEquals(145, pausedSnapshot.elapsedProtectionSeconds)
    }

    @Test
    fun `OxamSecureStore preserves exact Strict Lock deadline across reboot`() {
        val t0 = 1_700_000_000_000L
        OxamSecureStore.saveStrictLockState(
            context = context,
            isStrictLockActive = true,
            focusPresetMinutes = 45,
            remainingFocusSeconds = 45 * 60,
            temporaryUnlockActive = false,
            temporaryUnlockSecondsLeft = 0,
            blockedPackages = setOf(ShieldEngineConfig.PACKAGE_INSTAGRAM),
            nowMillis = t0
        )

        val afterRebootMs = t0 + 120_000L
        val restored = OxamSecureStore.readSnapshot(context, nowMillis = afterRebootMs)

        assertTrue(restored.hasPersistedConfig)
        assertTrue(restored.isStrictLockActive)
        assertEquals(43 * 60, restored.remainingFocusSeconds)
        assertTrue(restored.blockedPackages.contains(ShieldEngineConfig.PACKAGE_INSTAGRAM))
    }

    @Test
    fun `OxamBootReceiver restores repository state on BOOT_COMPLETED`() {
        val now = System.currentTimeMillis()
        OxamSecureStore.saveProtectionTimerState(
            context = context,
            isProtectionActive = true,
            elapsedProtectionSeconds = 60,
            blockedPackages = setOf(ShieldEngineConfig.PACKAGE_YOUTUBE),
            nowMillis = now
        )

        val receiver = OxamBootReceiver()
        receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        val repoConfig = OxamShieldRepository.config.value
        assertTrue(repoConfig.isStrictLockActive)
        assertTrue(repoConfig.blockedPackages.contains(ShieldEngineConfig.PACKAGE_YOUTUBE))
        assertTrue(OxamShieldRepository.telemetry.value.lastBootRestoredAtMillis > 0L)
    }

    @Test
    fun `OxamDeviceAdminReceiver warns and records anti-bypass when protection is active`() {
        val now = System.currentTimeMillis()
        OxamSecureStore.saveProtectionTimerState(
            context = context,
            isProtectionActive = true,
            elapsedProtectionSeconds = 15,
            blockedPackages = setOf(ShieldEngineConfig.PACKAGE_INSTAGRAM),
            nowMillis = now
        )

        val adminReceiver = OxamDeviceAdminReceiver()
        val warning = adminReceiver.onDisableRequested(
            context,
            Intent("android.app.action.DEVICE_ADMIN_DISABLE_REQUESTED")
        )

        assertEquals(context.getString(R.string.device_admin_disable_warning), warning.toString())
        val intent = OxamDevicePolicyHelper.buildAddDeviceAdminIntent(context)
        assertEquals(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN, intent.action)
    }

    @Test
    fun `ViewModel handles UI-only Google Sign-In temporary notice and dismiss`() = runTest {
        val viewModel = OxamViewModel()
        viewModel.initializeSession(context)
        testDispatcher.scheduler.runCurrent()

        assertFalse(viewModel.uiState.value.isAuthChecking)
        assertFalse(viewModel.uiState.value.isAuthenticated)
        assertNull(viewModel.uiState.value.authNoticeMessage)

        // Tapping Google button shows clear temporary notice without pretending login succeeded
        viewModel.onGoogleSignInClicked()
        assertEquals("Google Sign-In integration will be available soon.", viewModel.uiState.value.authNoticeMessage)
        assertFalse(viewModel.uiState.value.isAuthenticated)

        // Dismissing temporary notice clears it
        viewModel.dismissAuthNotice()
        assertNull(viewModel.uiState.value.authNoticeMessage)

        // Sign out returns to unauthenticated initial state
        var signOutCompleted = false
        viewModel.signOut(context) { signOutCompleted = true }
        testDispatcher.scheduler.runCurrent()
        assertTrue(signOutCompleted)
        assertFalse(viewModel.uiState.value.isAuthenticated)
    }

    @Test
    fun `ViewModel enforces Accessibility permission and operational service before ACTIVE and degrades if revoked`() = runTest {
        val viewModel = OxamViewModel()
        setAccessibilityEnabledInShadow(false)
        viewModel.initializeSession(context)
        testDispatcher.scheduler.runCurrent()

        // Attempting to turn ON protection without Accessibility must fail cleanly
        viewModel.toggleProtection(context, nowElapsedMs = 1000L, nowWallClockMs = 10_000L)
        assertFalse(viewModel.uiState.value.isProtectionActive)
        assertEquals(ProtectionSessionState.IDLE, viewModel.uiState.value.sessionState)
        assertNotNull(viewModel.uiState.value.protectionFeedbackMessage)

        // Accessibility setting enabled, but service not yet bound -> honest PREPARING state (not ACTIVE)
        setAccessibilityEnabledInShadow(true)
        viewModel.toggleProtection(context, nowElapsedMs = 2000L, nowWallClockMs = 20_000L)
        assertEquals(ProtectionSessionState.PREPARING, viewModel.uiState.value.sessionState)
        assertFalse(viewModel.uiState.value.isProtectionActive)

        // Once AccessibilityService connects and reports operational -> promotes to ACTIVE
        OxamShieldRepository.setServiceConnected(connected = true, operational = true)
        ProtectionSessionManager.onAccessibilityServiceConnected(context, nowElapsedMs = 2100L, nowWallClockMs = 20_100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(ProtectionSessionState.ACTIVE, viewModel.uiState.value.sessionState)
        assertTrue(viewModel.uiState.value.isProtectionActive)
        assertTrue(OxamShieldRepository.config.value.isStrictLockActive)
        assertNull(viewModel.uiState.value.protectionFeedbackMessage)

        // Revoking Accessibility while active transitions session honestly to DEGRADED and pauses protection
        setAccessibilityEnabledInShadow(false)
        OxamShieldRepository.setServiceConnected(connected = false, operational = false, unexpected = true)
        viewModel.refreshSystemPermissions(context)
        testDispatcher.scheduler.runCurrent()
        assertFalse(viewModel.uiState.value.isProtectionActive)
        assertEquals(ProtectionSessionState.DEGRADED, viewModel.uiState.value.sessionState)
        assertFalse(OxamShieldRepository.config.value.isStrictLockActive)
        assertNotNull(viewModel.uiState.value.protectionFeedbackMessage)
    }

    @Test
    fun `ViewModel syncs app toggles into OxamShieldRepository`() = runTest {
        val viewModel = OxamViewModel()
        testDispatcher.scheduler.runCurrent()

        assertTrue(
            OxamShieldRepository.config.value.blockedPackages.contains(ShieldEngineConfig.PACKAGE_INSTAGRAM)
        )

        viewModel.toggleAppBlock("instagram")
        testDispatcher.scheduler.runCurrent()

        assertFalse(
            OxamShieldRepository.config.value.blockedPackages.contains(ShieldEngineConfig.PACKAGE_INSTAGRAM)
        )
    }

    @Test
    fun `OxamNotificationHelper posts notification when granted and creates channel`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = Shadows.shadowOf(app)

        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val blockedResult = OxamNotificationHelper.postLimitApproachingNotification(
            context = context,
            usedMinutes = 49,
            dailyLimitMinutes = 60,
            blockedReelsToday = 23
        )
        assertFalse(blockedResult)

        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val postedResult = OxamNotificationHelper.postLimitApproachingNotification(
            context = context,
            usedMinutes = 49,
            dailyLimitMinutes = 60,
            blockedReelsToday = 23
        )
        assertTrue(postedResult)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNotNull(nm.getNotificationChannel(OxamNotificationHelper.CHANNEL_ID))
        val shadowNm = Shadows.shadowOf(nm)
        assertEquals(1, shadowNm.size())
    }

    @Test
    fun `HapticFeedbackManager tracks events and respects disabled state`() {
        val manager = HapticFeedbackManager(view = null, composeHaptic = null, isEnabled = true)
        assertNull(manager.lastEvent)
        assertEquals(0, manager.dispatchCount)

        manager.triggerToggle()
        assertEquals(OxamHapticType.TOGGLE, manager.lastEvent)
        assertEquals(1, manager.dispatchCount)

        manager.triggerClick()
        assertEquals(OxamHapticType.BUTTON_CLICK, manager.lastEvent)
        manager.triggerStepTick()
        assertEquals(OxamHapticType.STEP_TICK, manager.lastEvent)
        manager.triggerConfirm()
        assertEquals(OxamHapticType.CONFIRM, manager.lastEvent)
        manager.triggerAlert()
        assertEquals(OxamHapticType.ALERT, manager.lastEvent)
        assertEquals(5, manager.dispatchCount)

        manager.isEnabled = false
        manager.triggerToggle()
        assertEquals(5, manager.dispatchCount)
        assertEquals(OxamHapticType.ALERT, manager.lastEvent)
    }

    @Test
    fun `Focus Mode blocks entire target apps and persists deadline across reboot`() {
        val service = OxamAccessibilityService()
        val activeFocusConfig = ShieldEngineConfig(
            isFocusModeActive = true,
            focusModeSecondsRemaining = 900,
            blockedPackages = setOf(ShieldEngineConfig.PACKAGE_INSTAGRAM, ShieldEngineConfig.PACKAGE_YOUTUBE)
        )
        assertTrue(service.shouldBlockEntireAppInFocusMode(activeFocusConfig, ShieldEngineConfig.PACKAGE_INSTAGRAM))
        assertTrue(service.shouldBlockEntireAppInFocusMode(activeFocusConfig, ShieldEngineConfig.PACKAGE_YOUTUBE))
        assertFalse(service.shouldBlockEntireAppInFocusMode(activeFocusConfig, "com.android.calculator2"))

        val t0 = 1_700_000_000_000L
        OxamSecureStore.saveFocusModeState(
            context = context,
            isFocusModeActive = true,
            focusModeDurationMinutes = 30,
            focusModeSecondsRemaining = 30 * 60,
            nowMillis = t0
        )
        val midReboot = OxamSecureStore.readSnapshot(context, nowMillis = t0 + 600_000L)
        assertTrue(midReboot.isFocusModeActive)
        assertEquals(20 * 60, midReboot.focusModeSecondsRemaining)
    }
}
