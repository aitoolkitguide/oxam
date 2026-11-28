package com.example

import android.app.Application
import android.content.ComponentName
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppProtectionStatus
import com.example.model.ProtectedApp
import com.example.model.ProtectionDurationConfig
import com.example.model.ProtectionSessionRecord
import com.example.model.computeActivityMetrics
import com.example.model.validateCustomDuration
import com.example.security.OxamSecureStore
import com.example.service.OxamAccessibilityService
import com.example.service.OxamShieldRepository
import com.example.session.ActivationResult
import com.example.session.ProtectionSession
import com.example.session.ProtectionSessionManager
import com.example.session.SessionLifecycleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OxamTimerAndSessionTest {

    private lateinit var app: Application
    private lateinit var store: OxamSecureStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        store = OxamSecureStore(app)
        OxamShieldRepository.setServiceConnected(false)
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        store.saveProtectionSession(ProtectionSession())
        store.saveProtectedApps(emptyList())
    }

    @Test
    fun presetDurationsMatchSpecification() {
        val config = ProtectionDurationConfig()
        assertEquals(listOf(15, 30, 60, 120, 240), config.presets)
    }

    @Test
    fun customDurationValidationRejectsInvalidInputsAndAcceptsValid() {
        assertFalse(validateCustomDuration("0", "0").isValid)
        assertFalse(validateCustomDuration("-1", "30").isValid)
        assertFalse(validateCustomDuration("0", "-5").isValid)
        assertFalse(validateCustomDuration("0", "65").isValid)
        assertFalse(validateCustomDuration("25", "0").isValid)
        assertFalse(validateCustomDuration("abc", "15").isValid)

        val valid = validateCustomDuration("1", "45")
        assertTrue(valid.isValid)
        assertEquals(105, valid.totalMinutes)
        assertNull(valid.errorMessage)
    }

    @Test
    fun activationFailsWithoutAppsOrAccessibilityNeverStartsFakeTimer() {
        // 1. No apps selected
        val noApps = ProtectionSessionManager.activateSession(
            context = app,
            store = store,
            durationMinutes = 30,
            apps = emptyList(),
            strictModeEnabled = false
        )
        assertTrue(noApps is ActivationResult.Failed)
        assertTrue((noApps as ActivationResult.Failed).requiresAppSelection)
        assertEquals(SessionLifecycleState.IDLE, store.readProtectionSession().sessionStatus)

        // 2. App selected, Accessibility disabled
        val sampleApp = ProtectedApp(
            packageName = "com.example.distraction",
            appName = "Distraction",
            selectedStatus = true,
            isInstalledOnDevice = true
        )
        val noAcc = ProtectionSessionManager.activateSession(
            context = app,
            store = store,
            durationMinutes = 30,
            apps = listOf(sampleApp),
            strictModeEnabled = false
        )
        assertTrue(noAcc is ActivationResult.Failed)
        assertTrue((noAcc as ActivationResult.Failed).requiresAccessibility)
        assertEquals(SessionLifecycleState.IDLE, store.readProtectionSession().sessionStatus)

        // 3. Accessibility enabled in Settings, but Service NOT connected
        enableAccessibilitySetting()
        OxamShieldRepository.setServiceConnected(false)
        val notBound = ProtectionSessionManager.activateSession(
            context = app,
            store = store,
            durationMinutes = 30,
            apps = listOf(sampleApp),
            strictModeEnabled = false
        )
        assertTrue(notBound is ActivationResult.Failed)
        assertEquals(SessionLifecycleState.IDLE, store.readProtectionSession().sessionStatus)
    }

    @Test
    fun activationSucceedsWhenOperationalAndPreventsDuplicateSessions() {
        enableAccessibilitySetting()
        OxamShieldRepository.setServiceConnected(true)
        val apps = listOf(
            ProtectedApp(
                packageName = "com.example.distraction",
                appName = "Distraction",
                selectedStatus = true,
                isInstalledOnDevice = true
            )
        )
        store.saveProtectedApps(apps)

        val now = 1_700_000_000_000L
        val result = ProtectionSessionManager.activateSession(
            context = app,
            store = store,
            durationMinutes = 30,
            apps = apps,
            strictModeEnabled = true,
            nowMillis = now,
            elapsedRealtimeMillis = 50_000L
        )
        assertTrue(result is ActivationResult.Activated)
        val session = (result as ActivationResult.Activated).session
        assertEquals(SessionLifecycleState.ACTIVE, session.sessionStatus)
        assertEquals(now + 30 * 60_000L, session.targetEndTime)
        assertEquals(AppProtectionStatus.ACTIVE_PROTECTED, store.readProtectedApps().first().protectionStatus)

        // Duplicate activation rejected
        val duplicate = ProtectionSessionManager.activateSession(
            context = app,
            store = store,
            durationMinutes = 15,
            apps = apps,
            strictModeEnabled = false,
            nowMillis = now + 5_000L,
            elapsedRealtimeMillis = 55_000L
        )
        assertTrue(duplicate is ActivationResult.Failed)
    }

    @Test
    fun monotonicTimingServiceDisconnectDegradedAndRebootCompletion() {
        enableAccessibilitySetting()
        OxamShieldRepository.setServiceConnected(true)
        val apps = listOf(
            ProtectedApp(
                packageName = "com.example.distraction",
                appName = "Distraction",
                selectedStatus = true,
                isInstalledOnDevice = true
            )
        )
        store.saveProtectedApps(apps)

        val startWall = 1_700_000_000_000L
        val startElapsed = 100_000L
        val activated = ProtectionSessionManager.activateSession(
            context = app,
            store = store,
            durationMinutes = 15,
            apps = apps,
            strictModeEnabled = false,
            nowMillis = startWall,
            elapsedRealtimeMillis = startElapsed
        ) as ActivationResult.Activated

        // Monotonic elapsed check after 5 minutes (even if wall clock drifts)
        val remAfter5m = ProtectionSessionManager.computeRemainingSeconds(
            session = activated.session,
            nowMillis = startWall + 1_000L,
            elapsedRealtimeMillis = startElapsed + 5 * 60_000L
        )
        assertEquals(10 * 60L, remAfter5m)

        // Permission revoked mid-session -> DEGRADED
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        val degraded = ProtectionSessionManager.reconcileFromStore(
            context = app,
            store = store,
            nowMillis = startWall + 5 * 60_000L,
            elapsedRealtimeMillis = startElapsed + 5 * 60_000L
        )
        assertEquals(SessionLifecycleState.DEGRADED, degraded.sessionStatus)

        // Post-reboot recovery before expiry -> restores using wall clock
        enableAccessibilitySetting()
        OxamShieldRepository.setServiceConnected(true)
        val postRebootActive = ProtectionSessionManager.reconcileFromStore(
            context = app,
            store = store,
            nowMillis = startWall + 10 * 60_000L,
            elapsedRealtimeMillis = 2_000L, // elapsedRealtime reset after reboot
            isPostReboot = true
        )
        assertTrue(postRebootActive.startedBeforeReboot)
        assertEquals(SessionLifecycleState.ACTIVE, postRebootActive.sessionStatus)
        assertEquals(
            5 * 60L,
            ProtectionSessionManager.computeRemainingSeconds(
                postRebootActive,
                nowMillis = startWall + 10 * 60_000L,
                elapsedRealtimeMillis = 2_000L
            )
        )

        // Completion after targetEndTime
        val completed = ProtectionSessionManager.reconcileFromStore(
            context = app,
            store = store,
            nowMillis = startWall + 16 * 60_000L,
            elapsedRealtimeMillis = 362_000L
        )
        assertEquals(SessionLifecycleState.COMPLETED, completed.sessionStatus)
        val history = store.readSessionHistory()
        assertEquals(1, history.size)
        assertEquals(SessionLifecycleState.COMPLETED, history.first().sessionStatus)
    }

    @Test
    fun activityMetricsComputeOnlyRealRecordedSessions() {
        val emptyMetrics = computeActivityMetrics(emptyList(), currentSelectedAppsCount = 2)
        assertEquals(0, emptyMetrics.totalSessions)
        assertEquals(0, emptyMetrics.totalProtectionMinutes)
        assertNull(emptyMetrics.averageSessionMinutes)

        val records = listOf(
            ProtectionSessionRecord("s1", 1000L, 1801000L, 1801000L, 30, 3, SessionLifecycleState.COMPLETED, false, 0),
            ProtectionSessionRecord("s2", 2000000L, 5600000L, 2600000L, 60, 2, SessionLifecycleState.CANCELLED, true, 1)
        )
        val metrics = computeActivityMetrics(records, currentSelectedAppsCount = 3)
        assertEquals(2, metrics.totalSessions)
        assertEquals(1, metrics.completedSessions)
        assertEquals(1, metrics.interruptedSessions)
        assertEquals(40, metrics.totalProtectionMinutes)
        assertEquals(20, metrics.averageSessionMinutes)
        assertEquals(3, metrics.appsProtectedCount)
    }

    private fun enableAccessibilitySetting() {
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
    }
}
