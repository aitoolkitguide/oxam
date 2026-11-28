package com.example

import android.app.Application
import android.content.ComponentName
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppProtectionStatus
import com.example.model.ProtectedApp
import com.example.permission.OemCompatibilityManager
import com.example.permission.OemFamily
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
        store = OxamSecureStore(app)
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        OxamShieldRepository.setServiceConnected(false)
    }

    @Test
    fun sideloadedAndroid13DetectsRestrictedAccessibilityAndUpdatesOnGrant() {
        val snapshotBefore = SmartPermissionManager.inspect(app, store)
        val accBefore = snapshotBefore.statusOf(PermissionId.ACCESSIBILITY)
        assertTrue(accBefore == PermissionStatus.RESTRICTED || accBefore == PermissionStatus.NOT_REQUESTED)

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

        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)
        val snapshotAfter = SmartPermissionManager.inspect(app, store)
        assertEquals(PermissionStatus.GRANTED, snapshotAfter.statusOf(PermissionId.ACCESSIBILITY))
    }

    @Test
    fun oemCompatibilityCoversMajorManufacturers() {
        assertEquals(OemFamily.SAMSUNG, OemCompatibilityManager.detectOemGuidance("samsung").family)
        assertEquals(OemFamily.XIAOMI, OemCompatibilityManager.detectOemGuidance("Xiaomi").family)
        assertEquals(OemFamily.OPPO_REALME, OemCompatibilityManager.detectOemGuidance("realme").family)
        assertEquals(OemFamily.ONEPLUS, OemCompatibilityManager.detectOemGuidance("OnePlus").family)
        assertEquals(OemFamily.VIVO, OemCompatibilityManager.detectOemGuidance("vivo").family)
        assertEquals(OemFamily.STOCK_GOOGLE, OemCompatibilityManager.detectOemGuidance("Google").family)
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

        // Wrong commitment phrase rejected
        val badCommit = RecoveryManager.verifyTypedCommitment(app, store, "wrong phrase")
        assertTrue(badCommit is RecoveryResult.Rejected)
        assertEquals(SessionLifecycleState.ACTIVE, store.readProtectionSession().sessionStatus)

        // Start cooldown -> RECOVERING -> wait -> unlock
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
    fun permissionPersistenceRemembersGrantAndDetectsRevocation() {
        // Initially not granted
        val initialSnapshot = SmartPermissionManager.inspect(app, store)
        assertTrue(initialSnapshot.statusOf(PermissionId.ACCESSIBILITY) != PermissionStatus.GRANTED)
        assertEquals(false, store.isPermissionOnboardingCompleted())

        // Grant accessibility
        val cn = ComponentName(app, OxamAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cn)

        val grantedSnapshot = SmartPermissionManager.inspect(app, store)
        assertEquals(PermissionStatus.GRANTED, grantedSnapshot.statusOf(PermissionId.ACCESSIBILITY))
        assertEquals(false, grantedSnapshot.hasRevokedPermissions)

        // Complete onboarding
        store.savePermissionOnboardingCompleted(true)
        assertTrue(store.isPermissionOnboardingCompleted())

        // Simulate subsequent launch verification: permission remains granted, no revocation
        val subsequentLaunchSnapshot = SmartPermissionManager.inspect(app, store)
        assertEquals(PermissionStatus.GRANTED, subsequentLaunchSnapshot.statusOf(PermissionId.ACCESSIBILITY))
        assertEquals(false, subsequentLaunchSnapshot.hasRevokedPermissions)
        val record = store.readPermissionRecords()[PermissionId.ACCESSIBILITY]
        assertTrue(record != null)
        assertTrue(record!!.firstGrantedAt != null)
        assertTrue(record.firstGrantedAt!! > 0L)

        // Simulate user revoking permission outside the app in Android OS Settings
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")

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
