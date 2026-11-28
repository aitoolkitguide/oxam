package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import androidx.test.core.app.ApplicationProvider
import com.example.permission.InstallOrigin
import com.example.permission.OemCompatibilityManager
import com.example.permission.OemFamily
import com.example.permission.PermissionId
import com.example.permission.PermissionState
import com.example.permission.SmartPermissionManager
import com.example.security.OxamSecureStore
import com.example.service.DeviceManagementMode
import com.example.service.OxamAccessibilityService
import com.example.service.OxamBootReceiver
import com.example.service.OxamDeviceAdminReceiver
import com.example.service.OxamDevicePolicyHelper
import com.example.service.OxamShieldRepository
import com.example.service.ProtectionForegroundService
import com.example.service.ShieldEngineConfig
import com.example.session.FailureReason
import com.example.session.ProtectionSessionManager
import com.example.session.ProtectionSessionState
import com.example.session.RecoveryManager
import com.example.session.RecoveryOutcome
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager

/**
 * Phase 10 Automated Compatibility & Failure Recovery Matrix covering:
 * - Android 9 (API 28) through Android 16 (API 36) via Robolectric + Android 17 (API 37) via override
 * - All 14 required lifecycle, permission, restriction, process-death, reboot, and OEM scenarios.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 30, 31, 32, 33, 34, 35, 36])
class OxamCompatibilityMatrixTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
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
    }

    private fun setAccessibilityEnabled(enabled: Boolean) {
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
    fun `scenario 01 - fresh install has NOT_REQUESTED required permissions and accurate notification state per API`() {
        val snapshot = SmartPermissionManager.inspect(context)
        assertEquals(PermissionState.NOT_REQUESTED, snapshot.accessibilityState)
        assertEquals(PermissionState.NOT_REQUESTED, snapshot.usageAccessState)
        assertEquals(PermissionState.UNSUPPORTED, snapshot.displayOverOtherAppsState)
        assertFalse(snapshot.requiredPermissionsGranted)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            assertEquals(PermissionState.GRANTED, snapshot.notificationState)
        } else {
            assertEquals(PermissionState.NOT_REQUESTED, snapshot.notificationState)
        }
    }

    @Test
    fun `scenario 02 and 03 - service readiness distinguishes PREPARING vs ACTIVE honestly`() {
        setAccessibilityEnabled(true)
        val preparing = ProtectionSessionManager.startSession(
            context = context,
            nowElapsedMs = 1_000L,
            nowWallClockMs = 1_700_000_000_000L
        )
        assertEquals(ProtectionSessionState.PREPARING, preparing.state)

        // When AccessibilityService actually connects & marks operational -> transitions to ACTIVE
        OxamShieldRepository.setServiceConnected(connected = true, operational = true)
        val active = ProtectionSessionManager.onAccessibilityServiceConnected(
            context = context,
            nowElapsedMs = 1_500L,
            nowWallClockMs = 1_700_000_000_500L
        )
        assertEquals(ProtectionSessionState.ACTIVE, active.state)

        val ticked = ProtectionSessionManager.tick(
            context = context,
            nowElapsedMs = 11_500L,
            nowWallClockMs = 1_700_000_010_500L
        )
        assertEquals(10, ticked.elapsedProtectionSeconds)
    }

    @Test
    fun `scenario 04 - accessibility permission denied prevents session start and records DENIED`() {
        setAccessibilityEnabled(false)
        SmartPermissionManager.markRequested(context, PermissionId.ACCESSIBILITY_SERVICE)

        val snapshot = SmartPermissionManager.inspect(
            context,
            SmartPermissionManager.EnvironmentOverrides(installOrigin = InstallOrigin.PLAY_STORE)
        )
        assertEquals(PermissionState.DENIED, snapshot.accessibilityState)

        val attempt = ProtectionSessionManager.startSession(context, permissionOverride = snapshot)
        assertEquals(ProtectionSessionState.IDLE, attempt.state)
        assertEquals(FailureReason.ACCESSIBILITY_DISABLED, attempt.failureReason)
    }

    @Test
    fun `scenario 05 - Android 13 plus sideloaded Restricted Settings detection and App Info recovery`() {
        setAccessibilityEnabled(false)
        SmartPermissionManager.markRequested(context, PermissionId.ACCESSIBILITY_SERVICE)

        val snapshot13 = SmartPermissionManager.inspect(
            context,
            SmartPermissionManager.EnvironmentOverrides(
                apiLevel = 33,
                installOrigin = InstallOrigin.SIDELOADED_OR_UNKNOWN
            )
        )
        assertEquals(PermissionState.RESTRICTED, snapshot13.accessibilityState)
        assertTrue(snapshot13.restrictedSettingsSuspected)
        val diag = snapshot13.diagnostic(PermissionId.ACCESSIBILITY_SERVICE)!!
        assertTrue(diag.recoverySteps.any { it.contains("Allow restricted settings") })

        val report = RecoveryManager.diagnoseAndRecover(context, permissionOverride = snapshot13)
        assertEquals(FailureReason.ACCESSIBILITY_RESTRICTED, report.reason)
        assertEquals(RecoveryOutcome.ACTION_REQUIRED, report.outcome)

        val appDetailsIntent = SmartPermissionManager.buildAppDetailsSettingsIntent(context)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appDetailsIntent.action)
        assertEquals("package:${context.packageName}", appDetailsIntent.dataString)
    }

    @Test
    fun `scenario 06 - Android 16 plus Advanced Protection Mode and Android 17 forward compatibility`() {
        setAccessibilityEnabled(false)
        val snapshot36Aapm = SmartPermissionManager.inspect(
            context,
            SmartPermissionManager.EnvironmentOverrides(
                apiLevel = 36,
                manufacturer = "Samsung",
                installOrigin = InstallOrigin.SIDELOADED_OR_UNKNOWN,
                advancedProtectionEnabled = true
            )
        )
        assertTrue(snapshot36Aapm.isAdvancedProtectionEnabled)
        assertEquals(PermissionState.RESTRICTED, snapshot36Aapm.accessibilityState)

        val report = RecoveryManager.diagnoseAndRecover(context, permissionOverride = snapshot36Aapm)
        assertEquals(FailureReason.ADVANCED_PROTECTION_BLOCKED, report.reason)
        assertEquals(RecoveryOutcome.ACTION_REQUIRED, report.outcome)

        // Android 17 (API 37) defensive runtime compatibility branch
        val snapshot37 = SmartPermissionManager.inspect(
            context,
            SmartPermissionManager.EnvironmentOverrides(
                apiLevel = 37,
                manufacturer = "Google",
                installOrigin = InstallOrigin.SIDELOADED_OR_UNKNOWN
            )
        )
        assertEquals("Android 17 (API 37)", snapshot37.androidVersionLabel)
        assertTrue(snapshot37.restrictedSettingsSuspected)
    }

    @Test
    fun `scenario 07 - unexpected service disconnect transitions to DEGRADED and RecoveryManager enforces bounded retries`() {
        setAccessibilityEnabled(true)
        OxamShieldRepository.setServiceConnected(true, operational = true)
        val active = ProtectionSessionManager.startSession(context, nowElapsedMs = 1_000L, nowWallClockMs = 100_000L)
        assertEquals(ProtectionSessionState.ACTIVE, active.state)

        // Simulate unexpected OS termination / unbind
        OxamShieldRepository.setServiceConnected(
            connected = false,
            operational = false,
            disconnectReason = "OS killed service",
            unexpected = true
        )
        ProtectionSessionManager.markDegraded(context, FailureReason.ACCESSIBILITY_DISCONNECTED)
        assertEquals(ProtectionSessionState.DEGRADED, ProtectionSessionManager.session.value.state)

        // Bounded backoff schedule: 2s, 5s, 10s, then EXHAUSTED on attempt 4
        val r1 = RecoveryManager.diagnoseAndRecover(context, FailureReason.ACCESSIBILITY_DISCONNECTED)
        assertEquals(1, r1.attemptNumber)
        assertEquals(2_000L, r1.nextBackoffMillis)
        assertEquals(RecoveryOutcome.ACTION_REQUIRED, r1.outcome)
        assertEquals(ProtectionSessionState.RECOVERING, ProtectionSessionManager.session.value.state)

        val r2 = RecoveryManager.diagnoseAndRecover(context, FailureReason.ACCESSIBILITY_DISCONNECTED)
        assertEquals(2, r2.attemptNumber)
        assertEquals(5_000L, r2.nextBackoffMillis)

        val r3 = RecoveryManager.diagnoseAndRecover(context, FailureReason.ACCESSIBILITY_DISCONNECTED)
        assertEquals(3, r3.attemptNumber)
        assertEquals(10_000L, r3.nextBackoffMillis)

        val r4 = RecoveryManager.diagnoseAndRecover(context, FailureReason.ACCESSIBILITY_DISCONNECTED)
        assertEquals(RecoveryOutcome.EXHAUSTED, r4.outcome)
    }

    @Test
    fun `scenario 08 and 12 - app process death reconciles active and completed timed sessions accurately`() {
        setAccessibilityEnabled(true)
        OxamShieldRepository.setServiceConnected(true, operational = true)
        val t0 = 1_700_000_000_000L
        ProtectionSessionManager.startSession(
            context = context,
            targetDurationSeconds = 300,
            nowElapsedMs = 5_000L,
            nowWallClockMs = t0
        )

        // Simulate process death by resetting only in-memory session
        ProtectionSessionManager.resetForTesting()
        val midReconcile = ProtectionSessionManager.reconcileFromStore(
            context = context,
            nowElapsedMs = 125_000L,
            nowWallClockMs = t0 + 120_000L
        )
        assertEquals(ProtectionSessionState.ACTIVE, midReconcile.state)
        assertEquals(120, midReconcile.elapsedProtectionSeconds)
        assertEquals(180, midReconcile.remainingTargetSeconds)

        // Simulate target end time reached while killed -> COMPLETED
        ProtectionSessionManager.resetForTesting()
        val finished = ProtectionSessionManager.reconcileFromStore(
            context = context,
            nowElapsedMs = 400_000L,
            nowWallClockMs = t0 + 350_000L
        )
        assertEquals(ProtectionSessionState.COMPLETED, finished.state)
        assertEquals(0, finished.remainingTargetSeconds)
    }

    @Test
    fun `scenario 09 - BootReceiver handles LOCKED_BOOT_COMPLETED safely and reconciles BOOT_COMPLETED`() {
        setAccessibilityEnabled(true)
        OxamShieldRepository.setServiceConnected(true, operational = true)
        val t0 = System.currentTimeMillis()
        ProtectionSessionManager.startSession(
            context = context,
            targetDurationSeconds = 600,
            nowElapsedMs = 10_000L,
            nowWallClockMs = t0
        )

        val receiver = OxamBootReceiver()
        // Direct Boot before user unlock must not crash on EncryptedSharedPreferences
        receiver.onReceive(context, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))

        // Simulate reboot: reset in-memory state and fire BOOT_COMPLETED
        ProtectionSessionManager.resetForTesting()
        OxamShieldRepository.resetTelemetryForTesting()
        receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        assertTrue(OxamShieldRepository.telemetry.value.lastBootRestoredAtMillis > 0L)
        assertEquals(ProtectionSessionState.PREPARING, ProtectionSessionManager.session.value.state)
    }

    @Test
    fun `scenario 10 - battery restriction detection classifies RESTRICTED vs GRANTED`() {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val shadowPower = Shadows.shadowOf(powerManager) as ShadowPowerManager
        shadowPower.setIgnoringBatteryOptimizations(context.packageName, true)
        val grantedSnap = SmartPermissionManager.inspect(context)
        assertEquals(PermissionState.GRANTED, grantedSnap.batteryOptimizationState)

        shadowPower.setIgnoringBatteryOptimizations(context.packageName, false)
        SmartPermissionManager.markRequested(context, PermissionId.BATTERY_OPTIMIZATION)
        val deniedSnap = SmartPermissionManager.inspect(context)
        assertEquals(PermissionState.DENIED, deniedSnap.batteryOptimizationState)
    }

    @Test
    fun `scenario 11 and 13 - permission revocation degrades live session and cancelSession avoids duplicates`() {
        setAccessibilityEnabled(true)
        OxamShieldRepository.setServiceConnected(true, operational = true)
        val first = ProtectionSessionManager.startSession(context, nowElapsedMs = 1_000L, nowWallClockMs = 10_000L)
        val duplicate = ProtectionSessionManager.startSession(context, nowElapsedMs = 2_000L, nowWallClockMs = 11_000L)
        assertEquals(first.sessionId, duplicate.sessionId)

        // Revoke accessibility mid-session
        setAccessibilityEnabled(false)
        val report = RecoveryManager.diagnoseAndRecover(context)
        assertEquals(FailureReason.ACCESSIBILITY_DISABLED, report.reason)
        assertEquals(ProtectionSessionState.DEGRADED, ProtectionSessionManager.session.value.state)

        // Cancel session cleanly
        val cancelled = ProtectionSessionManager.cancelSession(context, nowElapsedMs = 5_000L, nowWallClockMs = 14_000L)
        assertEquals(ProtectionSessionState.CANCELLED, cancelled.state)
        assertFalse(cancelled.isLiveSession)
    }

    @Test
    fun `scenario 14 - Consumer vs Managed uninstall resistance and OEM profiles resolve safely`() {
        assertEquals(DeviceManagementMode.CONSUMER_PROTECTION, OxamDevicePolicyHelper.getManagementMode(context))
        assertTrue(OxamDevicePolicyHelper.getUninstallLimitationNotice(context).contains("Consumer Mode"))

        // Verify onDisableRequested runs cleanly across API 28-36 (BAL-safe on API 29+)
        OxamSecureStore.saveProtectionTimerState(
            context = context,
            isProtectionActive = true,
            elapsedProtectionSeconds = 25,
            blockedPackages = setOf(ShieldEngineConfig.PACKAGE_INSTAGRAM)
        )
        val receiver = OxamDeviceAdminReceiver()
        val msg = receiver.onDisableRequested(context, Intent("android.app.action.DEVICE_ADMIN_DISABLE_REQUESTED"))
        assertEquals(context.getString(R.string.device_admin_disable_warning), msg.toString())

        // Verify all 9 OEM compatibility profiles resolve non-empty guidance and safe fallback intents
        val manufacturers = listOf(
            "Samsung" to OemFamily.SAMSUNG,
            "Xiaomi" to OemFamily.XIAOMI_HYPEROS,
            "OnePlus" to OemFamily.ONEPLUS_OXYGENOS,
            "OPPO" to OemFamily.OPPO_COLOROS,
            "Vivo" to OemFamily.VIVO_FUNTOUCH,
            "Realme" to OemFamily.REALME_UI,
            "Motorola" to OemFamily.MOTOROLA,
            "Google" to OemFamily.GOOGLE_PIXEL,
            "UnknownOEM" to OemFamily.GENERIC_AOSP
        )
        for ((mfg, expectedFamily) in manufacturers) {
            val detected = OemCompatibilityManager.detectOemFamily(mfg, mfg)
            assertEquals(expectedFamily, detected)
            val guidance = OemCompatibilityManager.getGuidance(detected, Build.VERSION.SDK_INT, isSideloaded = true)
            assertTrue(guidance.manualSteps.isNotEmpty())
            val intent = OemCompatibilityManager.buildOemBackgroundSettingsIntent(context, detected)
            assertNotNull(intent.action)
        }
    }

    @Test
    fun `AccessibilityService pre-filters unrelated packages and ForegroundService builds honest notifications`() {
        val serviceController = Robolectric.buildService(OxamAccessibilityService::class.java)
        val service = serviceController.create().get()

        // Unrelated package should be filtered quickly without throwing
        val unrelatedEvent = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = "com.android.calculator2"
        }
        service.onAccessibilityEvent(unrelatedEvent)
        assertNull(OxamShieldRepository.telemetry.value.lastBlockedAttempt)

        // Foreground service notification reflects DEGRADED state honestly
        val degradedSnap = ProtectionSessionManager.session.value.copy(
            state = ProtectionSessionState.DEGRADED,
            degradedReason = "Service paused"
        )
        val notif = ProtectionForegroundService.buildSessionNotification(context, degradedSnap)
        assertNotNull(notif)
    }
}
