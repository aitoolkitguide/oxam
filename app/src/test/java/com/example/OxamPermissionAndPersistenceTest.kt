package com.example

import android.app.Application
import android.content.ComponentName
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppProtectionStatus
import com.example.model.ProtectedApp
import com.example.permission.AccessibilityStateMachine
import com.example.permission.OemCompatibilityManager
import com.example.permission.OemFamily
import com.example.permission.OnboardingStep
import com.example.permission.PermissionId
import com.example.permission.PermissionStatus
import com.example.permission.SmartPermissionManager
import com.example.security.OxamSecureStore
import com.example.service.OxamAccessibilityService
import com.example.service.OxamShieldRepository
import com.example.session.ActivationResult
import com.example.session.ProtectionSessionManager
import com.example.session.RecoveryManager
import com.example.session.RecoveryResult
import com.example.session.SessionLifecycleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OxamPermissionAndPersistenceTest {

    private lateinit var app: Application
    private lateinit var store: OxamSecureStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("oxam_fallback_prefs", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("oxam_secure_prefs", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val appOps = app.getSystemService(android.content.Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        org.robolectric.Shadows.shadowOf(appOps).setMode(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            app.packageName,
            android.app.AppOpsManager.MODE_ERRORED
        )
        store = OxamSecureStore(app)
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        OxamShieldRepository.setServiceConnected(false)
    }

    @Test
    @Config(sdk = [31])
    fun scenario1_android12EnabledAccessibilityIsHealthyWithUnsupportedRuntimeNotifications() {
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        OxamShieldRepository.setServiceConnected(true)

        val snapshot = SmartPermissionManager.inspect(app, store)
        assertEquals(AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED, snapshot.accessibilityState)
        assertEquals(PermissionStatus.GRANTED, snapshot.statusOf(PermissionId.ACCESSIBILITY))
        assertFalse(snapshot.isRestrictedConfirmed)
        assertFalse(snapshot.restrictedSettingsLikely)

        val notifDiag = snapshot.diagnostics.first { it.id == PermissionId.NOTIFICATIONS }
        assertFalse(notifDiag.isApplicableOnDevice)
    }

    @Test
    fun scenario2And5_android13SideloadedEnabledNormallyHasZeroRestrictionFlags() {
        // Sideloaded / ADB install (null installer in Robolectric) with Accessibility enabled
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        OxamShieldRepository.setServiceConnected(true)

        val snapshot = SmartPermissionManager.inspect(app, store)
        assertEquals(AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED, snapshot.accessibilityState)
        assertEquals(PermissionStatus.GRANTED, snapshot.statusOf(PermissionId.ACCESSIBILITY))
        assertFalse(snapshot.isRestrictedConfirmed)
        assertFalse(snapshot.isRestrictedSuspected)
        assertFalse(snapshot.restrictedSettingsLikely)
    }

    @Test
    fun scenario3_android13SideloadedDisabledInitiallyIsNotFalsePositiveRestricted() {
        // Initial launch on Android 14 with null/non-Play installer and Accessibility disabled:
        // MUST be ACCESSIBILITY_DISABLED (NOT_REQUESTED), NEVER RESTRICTED!
        val snapshotBefore = SmartPermissionManager.inspect(app, store)
        assertEquals(AccessibilityStateMachine.ACCESSIBILITY_DISABLED, snapshotBefore.accessibilityState)
        assertEquals(PermissionStatus.NOT_REQUESTED, snapshotBefore.statusOf(PermissionId.ACCESSIBILITY))
        assertFalse(snapshotBefore.isRestrictedConfirmed)
        assertFalse(snapshotBefore.isRestrictedSuspected)
        assertFalse(snapshotBefore.restrictedSettingsLikely)
        assertEquals(OnboardingStep.ACCESSIBILITY, snapshotBefore.recommendedNextStep)

        val appOps = app.getSystemService(android.content.Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        org.robolectric.Shadows.shadowOf(appOps).setMode(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            app.packageName,
            android.app.AppOpsManager.MODE_ERRORED
        )
        store.markPermissionRequested(PermissionId.USAGE_ACCESS)
        val snapshotRequested = SmartPermissionManager.inspect(app, store)
        assertEquals(PermissionStatus.DENIED, snapshotRequested.statusOf(PermissionId.USAGE_ACCESS))
    }

    @Test
    fun scenario4And6_suspectedAfterFailedReturnAndConfirmedRestrictedResetsUponGrant() {
        // 1. User opens Accessibility Settings and returns with it still disabled -> SUSPECTED (not yet confirmed)
        store.recordAccessibilitySettingsOpened()
        val suspectedSnap = SmartPermissionManager.inspect(app, store)
        assertEquals(AccessibilityStateMachine.RESTRICTED_SETTINGS_SUSPECTED, suspectedSnap.accessibilityState)
        assertEquals(PermissionStatus.DENIED, suspectedSnap.statusOf(PermissionId.ACCESSIBILITY))
        assertTrue(suspectedSnap.isRestrictedSuspected)
        assertFalse(suspectedSnap.isRestrictedConfirmed)
        assertFalse(suspectedSnap.restrictedSettingsLikely)

        // 2. User confirms Android blocked/greyed out the switch -> RESTRICTED_SETTINGS_BLOCK_CONFIRMED
        store.setRestrictedSettingsConfirmed(true)
        val confirmedSnap = SmartPermissionManager.inspect(app, store)
        assertEquals(AccessibilityStateMachine.RESTRICTED_SETTINGS_BLOCK_CONFIRMED, confirmedSnap.accessibilityState)
        assertEquals(PermissionStatus.RESTRICTED, confirmedSnap.statusOf(PermissionId.ACCESSIBILITY))
        assertTrue(confirmedSnap.isRestrictedConfirmed)
        assertTrue(confirmedSnap.restrictedSettingsLikely)
        assertEquals(OnboardingStep.ACCESSIBILITY_RESTRICTED, confirmedSnap.recommendedNextStep)

        // 3. User authorizes App Info & enables Accessibility -> clears all restriction signals cleanly
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        OxamShieldRepository.setServiceConnected(true)

        val grantedSnap = SmartPermissionManager.inspect(app, store)
        assertEquals(AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED, grantedSnap.accessibilityState)
        assertEquals(PermissionStatus.GRANTED, grantedSnap.statusOf(PermissionId.ACCESSIBILITY))
        assertFalse(grantedSnap.isRestrictedConfirmed)
        assertFalse(grantedSnap.isRestrictedSuspected)
        assertFalse(store.isRestrictedSettingsConfirmed())
        assertEquals(0, store.getAccessibilitySettingsAttempts())
    }

    @Test
    fun scenario7_accessibilityEnabledButServiceDisconnectedTriggersServiceRecoveryNotRestricted() {
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        OxamShieldRepository.setServiceConnected(false)

        val snapshot = SmartPermissionManager.inspect(app, store)
        assertEquals(AccessibilityStateMachine.ACCESSIBILITY_SERVICE_DISCONNECTED, snapshot.accessibilityState)
        assertTrue(snapshot.isAccessibilityPermissionEnabled)
        assertTrue(snapshot.isServiceDisconnectedRecoveryNeeded)
        assertFalse(snapshot.isRestrictedConfirmed)
        assertEquals(PermissionStatus.GRANTED, snapshot.statusOf(PermissionId.ACCESSIBILITY))
    }

    @Test
    fun permissionErrorStateIsRecordedSeparatelyFromRestrictedSettings() {
        store.saveLastPermissionError("Unable to open Accessibility Settings activity.")
        val snapshot = SmartPermissionManager.inspect(app, store)
        assertEquals(AccessibilityStateMachine.PERMISSION_ERROR, snapshot.accessibilityState)
        assertEquals(PermissionStatus.ERROR, snapshot.statusOf(PermissionId.ACCESSIBILITY))
        assertFalse(snapshot.isRestrictedConfirmed)
    }

    @Test
    fun oemCompatibilityCoversAllMajorManufacturersIncludingMotorola() {
        assertEquals(OemFamily.SAMSUNG, OemCompatibilityManager.detectOemGuidance("samsung").family)
        assertEquals(OemFamily.XIAOMI, OemCompatibilityManager.detectOemGuidance("Xiaomi").family)
        assertEquals(OemFamily.OPPO_REALME, OemCompatibilityManager.detectOemGuidance("realme").family)
        assertEquals(OemFamily.ONEPLUS, OemCompatibilityManager.detectOemGuidance("OnePlus").family)
        assertEquals(OemFamily.VIVO, OemCompatibilityManager.detectOemGuidance("vivo").family)
        assertEquals(OemFamily.MOTOROLA, OemCompatibilityManager.detectOemGuidance("motorola").family)
        assertEquals(OemFamily.STOCK_GOOGLE, OemCompatibilityManager.detectOemGuidance("Google").family)
        assertEquals(OemFamily.OTHER, OemCompatibilityManager.detectOemGuidance("Nokia").family)
    }

    @Test
    fun persistenceRoundTripAndStrictModeRecoveryFlowsWork() {
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        OxamShieldRepository.setServiceConnected(true)

        val apps = listOf(
            ProtectedApp(
                packageName = "com.example.focus",
                appName = "FocusTarget",
                category = "Social",
                addedAt = 123456L,
                selectedStatus = true,
                protectionStatus = AppProtectionStatus.PAUSED,
                isInstalledOnDevice = true
            )
        )
        store.saveProtectedApps(apps)
        assertEquals(1, store.readProtectedApps().size)

        val now = 1_700_000_000_000L
        val activated = ProtectionSessionManager.activateSession(
            context = app,
            store = store,
            durationMinutes = 60,
            apps = apps,
            strictModeEnabled = true,
            nowMillis = now,
            elapsedRealtimeMillis = 10_000L
        )
        assertTrue(activated is ActivationResult.Activated)

        val badCommit = RecoveryManager.verifyTypedCommitment(app, store, "wrong phrase")
        assertTrue(badCommit is RecoveryResult.Rejected)
        assertEquals(SessionLifecycleState.ACTIVE, store.readProtectionSession().sessionStatus)

        val cooldown = RecoveryManager.startCooldown(app, store, nowMillis = now + 1000L)
        assertTrue(cooldown is RecoveryResult.CooldownStarted)
        assertEquals(SessionLifecycleState.RECOVERING, store.readProtectionSession().sessionStatus)

        val tooEarly = RecoveryManager.completeCooldownIfElapsed(app, store, nowMillis = now + 10_000L)
        assertTrue(tooEarly is RecoveryResult.Rejected)

        val unlocked = RecoveryManager.completeCooldownIfElapsed(
            app,
            store,
            nowMillis = now + (RecoveryManager.DEFAULT_COOLDOWN_SECONDS + 2L) * 1000L
        )
        assertTrue(unlocked is RecoveryResult.Unlocked)
        assertEquals(SessionLifecycleState.CANCELLED, store.readProtectionSession().sessionStatus)
    }

    @Test
    fun scenario8_permissionPersistenceRemembersGrantAcrossRestartsAndDetectsRevocation() {
        val initialSnapshot = SmartPermissionManager.inspect(app, store)
        assertTrue(initialSnapshot.statusOf(PermissionId.ACCESSIBILITY) != PermissionStatus.GRANTED)
        assertEquals(false, store.isPermissionOnboardingCompleted())

        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        OxamShieldRepository.setServiceConnected(true)

        val grantedSnapshot = SmartPermissionManager.inspect(app, store)
        assertEquals(PermissionStatus.GRANTED, grantedSnapshot.statusOf(PermissionId.ACCESSIBILITY))
        assertEquals(AccessibilityStateMachine.ACCESSIBILITY_SERVICE_CONNECTED, grantedSnapshot.accessibilityState)
        assertEquals(false, grantedSnapshot.hasRevokedPermissions)

        store.savePermissionOnboardingCompleted(true)
        assertTrue(store.isPermissionOnboardingCompleted())

        val subsequentLaunchSnapshot = SmartPermissionManager.inspect(app, store)
        assertEquals(PermissionStatus.GRANTED, subsequentLaunchSnapshot.statusOf(PermissionId.ACCESSIBILITY))
        assertEquals(false, subsequentLaunchSnapshot.hasRevokedPermissions)
        assertFalse(subsequentLaunchSnapshot.isRestrictedConfirmed)
        val record = store.readPermissionRecords()[PermissionId.ACCESSIBILITY]
        assertTrue(record != null)
        assertTrue(record!!.firstGrantedAt != null)
        assertTrue(record.firstGrantedAt!! > 0L)

        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        OxamShieldRepository.setServiceConnected(false)

        val revokedSnapshot = SmartPermissionManager.inspect(app, store)
        assertEquals(PermissionStatus.REVOKED, revokedSnapshot.statusOf(PermissionId.ACCESSIBILITY))
        assertTrue(revokedSnapshot.hasRevokedPermissions)
        assertTrue(revokedSnapshot.revokedRequiredPermissions.any { it.id == PermissionId.ACCESSIBILITY })
    }

    @Test
    fun hapticFeedbackPreferencesPersistAndRespectSettings() {
        assertTrue(store.isHapticFeedbackEnabled())

        store.saveHapticFeedbackEnabled(false)
        assertEquals(false, store.isHapticFeedbackEnabled())
        assertEquals(false, store.readSnapshot().hapticFeedbackEnabled)

        store.saveHapticFeedbackEnabled(true)
        assertTrue(store.isHapticFeedbackEnabled())
        assertTrue(store.readSnapshot().hapticFeedbackEnabled)
    }
}
