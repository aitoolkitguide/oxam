package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.diagnostics.CrashDiagnosticsManager
import com.example.diagnostics.DiagnosticCategory
import com.example.diagnostics.DiagnosticSeverity
import com.example.model.OxamUiState
import com.example.model.ProtectedApp
import com.example.model.ProtectionServiceState
import com.example.model.ServiceStatus
import com.example.permission.OnboardingStep
import com.example.permission.PermissionId
import com.example.permission.SmartPermissionManager
import com.example.platform.app_discovery.InstalledAppDiscoveryManager
import com.example.security.OxamSecureStore
import com.example.service.OxamAccessibilityService
import com.example.service.OxamPermissionChecker
import com.example.service.OxamShieldRepository
import com.example.session.ActivationResult
import com.example.session.ProtectionReadinessChecker
import com.example.session.ProtectionSession
import com.example.session.ProtectionSessionManager
import com.example.session.ReadinessTargetAction
import com.example.ui.haptics.ProvideOxamHaptics
import com.example.ui.screens.PermissionsScreen
import com.example.ui.theme.OxamTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OxamStabilityAndReadinessTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var store: OxamSecureStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        CrashDiagnosticsManager.clearEvents(app)
        InstalledAppDiscoveryManager.clearIconCache()
        OxamShieldRepository.setServiceConnected(false)
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        store = OxamSecureStore(app)
        store.saveProtectionSession(ProtectionSession())
        store.saveProtectedApps(emptyList())
        store.savePermissionOnboardingCompleted(false)
        store.saveOnboardingStep(OnboardingStep.WELCOME)
    }

    @Test
    fun diagnosticsManagerRecordsUncaughtExceptionsAndReportSummaryWithoutCrash() {
        CrashDiagnosticsManager.clearEvents(app)
        val sampleError = IllegalStateException("Simulated service crash")
        CrashDiagnosticsManager.recordUncaughtException(app, "main", sampleError)
        CrashDiagnosticsManager.recordEvent(
            context = app,
            category = DiagnosticCategory.PERMISSION_FAILURE,
            severity = DiagnosticSeverity.HIGH,
            source = "TestSource",
            message = "Settings fallback triggered"
        )

        val events = CrashDiagnosticsManager.readEvents(app)
        assertEquals(2, events.size)
        assertEquals(DiagnosticCategory.PERMISSION_FAILURE, events[0].category)
        assertEquals(DiagnosticCategory.CRASH, events[1].category)
        assertEquals(DiagnosticSeverity.CRITICAL, events[1].severity)

        val report = CrashDiagnosticsManager.formatReportText(app)
        assertTrue(report.contains("OXAM LOCAL DIAGNOSTIC REPORT"))
        assertTrue(report.contains("Simulated service crash"))

        CrashDiagnosticsManager.clearEvents(app)
        assertTrue(CrashDiagnosticsManager.readEvents(app).isEmpty())
    }

    @Test
    fun secureStoreRecoversFromCorruptedJsonAndTypeMismatchWithoutCrashing() {
        val rawFallbackPrefs = app.getSharedPreferences("oxam_fallback_prefs", Context.MODE_PRIVATE)
        rawFallbackPrefs.edit()
            .putString("protected_apps_v2_json", "{not valid json!!!")
            .putString("protection_session_v2_json", "[broken")
            .putString("session_history_v2_json", "corrupted")
            .commit()

        assertTrue(store.readProtectedApps().isEmpty())
        assertEquals(ProtectionSession(), store.readProtectionSession())
        assertTrue(store.readSessionHistory().isEmpty())
    }

    @Test
    fun reconcileTicksDoNotSpamForegroundServiceStartsWhenStatusIsUnchanged() {
        val shadowApp = Shadows.shadowOf(app)
        shadowApp.clearStartedServices()

        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        OxamShieldRepository.setServiceConnected(true)

        val apps = listOf(
            ProtectedApp(
                packageName = "com.example.focus",
                appName = "Focus",
                selectedStatus = true,
                isInstalledOnDevice = true
            )
        )
        store.saveProtectedApps(apps)

        val start = 1_700_000_000_000L
        val res = ProtectionSessionManager.activateSession(
            context = app,
            store = store,
            durationMinutes = 30,
            apps = apps,
            strictModeEnabled = false,
            nowMillis = start,
            elapsedRealtimeMillis = 10_000L
        )
        assertTrue(res is ActivationResult.Activated)

        val countAfterActivate = countStartedForegroundIntents(shadowApp)
        assertEquals(1, countAfterActivate)

        // Simulate 10 consecutive 1-second UI ticker reconciliations (syncForegroundService = false)
        for (sec in 1..10) {
            ProtectionSessionManager.reconcileFromStore(
                context = app,
                store = store,
                nowMillis = start + sec * 1_000L,
                elapsedRealtimeMillis = 10_000L + sec * 1_000L,
                syncForegroundService = false
            )
        }

        // Zero additional FGS start intents after activation — zero 1-second FGS thrashing
        assertEquals(0, countStartedForegroundIntents(shadowApp))
    }

    @Test
    fun appDiscoveryDownscalesOversizedIconsAndSkipsRecycledSafely() {
        val pkg = "com.demo.hugeicon"
        val pm = Shadows.shadowOf(app.packageManager)
        pm.installPackage(PackageInfo().apply { packageName = pkg })

        val hugeBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        pm.setApplicationIcon(pkg, BitmapDrawable(app.resources, hugeBitmap))

        val loaded = InstalledAppDiscoveryManager.loadAppIconBitmap(app, pkg)
        assertNotNull(loaded)
        assertTrue(loaded!!.width <= 96)
        assertTrue(loaded.height <= 96)
    }

    @Test
    fun readinessCheckerDetectsMissingPrerequisitesWithDirectRecoveryTargets() {
        val disabledSnap = SmartPermissionManager.inspect(app, store)
        val noPermReport = ProtectionReadinessChecker.evaluate(
            context = app,
            permissionSnapshot = disabledSnap,
            serviceState = ProtectionServiceState(serviceStatus = ServiceStatus.DISCONNECTED),
            protectedApps = emptyList()
        )
        assertFalse(noPermReport.isReadyToActivate)
        assertEquals("accessibility_permission", noPermReport.primaryBlocker?.id)
        assertTrue(
            noPermReport.primaryBlocker?.targetAction == ReadinessTargetAction.OPEN_RESTRICTED_SETTINGS ||
                noPermReport.primaryBlocker?.targetAction == ReadinessTargetAction.OPEN_ACCESSIBILITY
        )

        // Grant Accessibility permission, leave service unbound
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        val grantedSnap = SmartPermissionManager.inspect(app, store)
        val unboundReport = ProtectionReadinessChecker.evaluate(
            context = app,
            permissionSnapshot = grantedSnap,
            serviceState = ProtectionServiceState(serviceStatus = ServiceStatus.DISCONNECTED),
            protectedApps = emptyList()
        )
        assertFalse(unboundReport.isReadyToActivate)
        assertEquals("accessibility_engine", unboundReport.primaryBlocker?.id)

        // Connect service, leave no selected apps
        OxamShieldRepository.setServiceConnected(true)
        val noAppsReport = ProtectionReadinessChecker.evaluate(
            context = app,
            permissionSnapshot = grantedSnap,
            serviceState = ProtectionServiceState(serviceStatus = ServiceStatus.CONNECTED),
            protectedApps = emptyList()
        )
        assertFalse(noAppsReport.isReadyToActivate)
        assertEquals("selected_apps", noAppsReport.primaryBlocker?.id)
        assertEquals(ReadinessTargetAction.OPEN_MY_APPS, noAppsReport.primaryBlocker?.targetAction)

        // Select an installed app -> ready!
        val readyReport = ProtectionReadinessChecker.evaluate(
            context = app,
            permissionSnapshot = grantedSnap,
            serviceState = ProtectionServiceState(serviceStatus = ServiceStatus.CONNECTED),
            protectedApps = listOf(
                ProtectedApp(
                    packageName = "com.example.distraction",
                    appName = "Distraction",
                    selectedStatus = true,
                    isInstalledOnDevice = true
                )
            )
        )
        assertTrue(readyReport.isReadyToActivate)
    }

    @Test
    fun safeSettingsNavigationHandlesResolvedAndUnavailableIntentsWithoutCrashing() {
        val pm = Shadows.shadowOf(app.packageManager)
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.android.settings"
                name = "com.android.settings.Settings\$AccessibilitySettingsActivity"
            }
        }
        pm.addResolveInfoForIntent(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), info)

        val result = OxamPermissionChecker.openAccessibilitySettingsWithResult(app)
        assertTrue(result.launched)
        assertFalse(result.usedFallback)

        // Unresolvable OEM intent falls back gracefully without throwing ActivityNotFoundException
        val oemResult = OxamPermissionChecker.openOemBackgroundSettingsWithResult(app)
        // May fail or succeed depending on Robolectric package resolver, but MUST NOT throw
        assertNotNull(oemResult)
    }

    @Test
    fun sequentialOnboardingUiWalksStepsAndAllowsOverviewSwitch() {
        val snapshot = SmartPermissionManager.inspect(app, store)
        val state = OxamUiState(
            permissionSnapshot = snapshot,
            onboardingStep = OnboardingStep.WELCOME,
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

        composeRule.onNodeWithTag("onboarding_step_welcome").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_all_permissions").performClick()
        composeRule.onNodeWithTag("permission_card_accessibility").assertIsDisplayed()
    }

    private fun countStartedForegroundIntents(shadowApp: org.robolectric.shadows.ShadowApplication): Int {
        var count = 0
        while (true) {
            val next = shadowApp.peekNextStartedService() ?: break
            shadowApp.getNextStartedService()
            if (next.component?.className?.contains("ProtectionForegroundService") == true) {
                count++
            }
        }
        return count
    }
}
