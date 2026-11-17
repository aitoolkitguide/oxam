package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import com.example.model.AnalyticsRange
import com.example.model.OxamUiState
import com.example.security.OxamSecureStore
import com.example.service.OxamAccessibilityService
import com.example.service.OxamBootReceiver
import com.example.service.OxamDeviceAdminReceiver
import com.example.service.OxamDevicePolicyHelper
import com.example.service.OxamNotificationHelper
import com.example.service.OxamShieldRepository
import com.example.service.ShieldEngineConfig
import com.example.viewmodel.OxamViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
    }

    @After
    fun tearDown() {
        OxamSecureStore.clearForTesting(context)
        Dispatchers.resetMain()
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

        // Single AccessibilityNodeInfo representing a QS panel node
        val qsPanelNode = AccessibilityNodeInfo.obtain().apply {
            packageName = "com.android.systemui"
            viewIdResourceName = "com.android.systemui:id/quick_settings_panel"
            text = "Wi-Fi"
            isClickable = true
        }
        assertTrue(service.detectQuickSettingsTamper(qsPanelNode))
        qsPanelNode.recycle()

        // Multi-node Quick Settings hierarchy evaluation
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

        // Simulate 2 minutes elapsed while device rebooted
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
        OxamSecureStore.saveStrictLockState(
            context = context,
            isStrictLockActive = true,
            focusPresetMinutes = 25,
            remainingFocusSeconds = 25 * 60,
            temporaryUnlockActive = false,
            temporaryUnlockSecondsLeft = 0,
            blockedPackages = setOf(ShieldEngineConfig.PACKAGE_YOUTUBE),
            nowMillis = now
        )

        val receiver = OxamBootReceiver()
        receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        val repoConfig = OxamShieldRepository.config.value
        assertTrue(repoConfig.isStrictLockActive)
        assertTrue(repoConfig.blockedPackages.contains(ShieldEngineConfig.PACKAGE_YOUTUBE))
        assertTrue(repoConfig.remainingFocusSeconds in 1495..1500)
        assertTrue(OxamShieldRepository.telemetry.value.lastBootRestoredAtMillis > 0L)
    }

    @Test
    fun `OxamDeviceAdminReceiver warns and records anti-bypass when Strict Lock is active`() {
        val now = System.currentTimeMillis()
        OxamSecureStore.saveStrictLockState(
            context = context,
            isStrictLockActive = true,
            focusPresetMinutes = 45,
            remainingFocusSeconds = 45 * 60,
            temporaryUnlockActive = false,
            temporaryUnlockSecondsLeft = 0,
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
    fun `ViewModel syncs app toggles into OxamShieldRepository`() = runTest {
        val viewModel = OxamViewModel()
        advanceUntilIdle()

        assertTrue(
            OxamShieldRepository.config.value.blockedPackages.contains(ShieldEngineConfig.PACKAGE_INSTAGRAM)
        )

        viewModel.toggleAppBlock("instagram")
        advanceUntilIdle()

        assertFalse(
            OxamShieldRepository.config.value.blockedPackages.contains(ShieldEngineConfig.PACKAGE_INSTAGRAM)
        )
    }

    @Test
    fun `OxamSecureStore persists mindful limit settings and alert date key`() {
        val t0 = 1_700_000_000_000L
        OxamSecureStore.saveMindfulAlertSettings(
            context = context,
            dailyLimitMinutes = 45,
            limitAlertsEnabled = false,
            markAlertSentToday = true,
            nowMillis = t0
        )

        val restored = OxamSecureStore.readSnapshot(context, nowMillis = t0)
        assertTrue(restored.hasPersistedConfig)
        assertEquals(45, restored.dailyLimitMinutes)
        assertFalse(restored.limitAlertsEnabled)
        assertTrue(restored.lastAlertDateKey.isNotEmpty())
    }

    @Test
    fun `OxamNotificationHelper posts notification when granted and creates channel`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = Shadows.shadowOf(app)

        // Denied by default on SDK 36 until granted
        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val blockedResult = OxamNotificationHelper.postLimitApproachingNotification(
            context = context,
            usedMinutes = 49,
            dailyLimitMinutes = 60,
            blockedReelsToday = 23
        )
        assertFalse(blockedResult)

        // Grant permission and verify notification + channel creation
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
    fun `OxamUiState and ViewModel compute analytics series and approaching limit thresholds`() = runTest {
        val viewModel = OxamViewModel()
        advanceUntilIdle()

        // Default baselineTodayUsageMinutes = 49, dailyLimitMinutes = 60 -> 80% is 48 -> approaching
        assertTrue(viewModel.uiState.value.isApproachingDailyLimit)
        assertEquals(7, viewModel.uiState.value.analyticsPoints.size)

        viewModel.setDailyLimitMinutes(context, 90)
        advanceUntilIdle()
        assertEquals(90, viewModel.uiState.value.dailyLimitMinutes)
        // 49 < 72 (80% of 90)
        assertFalse(viewModel.uiState.value.isApproachingDailyLimit)

        viewModel.selectAnalyticsRange(AnalyticsRange.FORTNIGHT_14D)
        advanceUntilIdle()
        assertEquals(8, viewModel.uiState.value.analyticsPoints.size)

        viewModel.selectAnalyticsRange(AnalyticsRange.MONTH_30D)
        advanceUntilIdle()
        assertEquals(5, viewModel.uiState.value.analyticsPoints.size)

        val customState = OxamUiState(
            dailyLimitMinutes = 45,
            baselineTodayUsageMinutes = 50
        )
        assertTrue(customState.isApproachingDailyLimit)
        assertEquals(0, customState.remainingDailyGoalMinutes)
        assertEquals(0f, customState.dailyGoalRemainingFraction, 0.001f)
        assertEquals(50, customState.analyticsPoints.last().screenTimeMinutes)

        // Default 60m goal with 49m used -> 11m left
        val onTrackState = OxamUiState(
            dailyLimitMinutes = 100,
            baselineTodayUsageMinutes = 40
        )
        assertEquals(60, onTrackState.remainingDailyGoalMinutes)
        assertEquals(0.60f, onTrackState.dailyGoalRemainingFraction, 0.001f)

        // Clamping checks (min 15m, max 240m)
        viewModel.setDailyLimitMinutes(context, 5)
        advanceUntilIdle()
        assertEquals(15, viewModel.uiState.value.dailyLimitMinutes)

        viewModel.setDailyLimitMinutes(context, 300)
        advanceUntilIdle()
        assertEquals(240, viewModel.uiState.value.dailyLimitMinutes)
    }
}
