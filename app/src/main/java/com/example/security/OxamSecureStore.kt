package com.example.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.service.OxamShieldRepository
import com.example.service.ShieldEngineConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PersistedSecurityState(
    val hasPersistedConfig: Boolean = false,
    val isStrictLockActive: Boolean = true,
    val focusPresetMinutes: Int = 45,
    val remainingFocusSeconds: Int = 45 * 60,
    val temporaryUnlockActive: Boolean = false,
    val temporaryUnlockSecondsLeft: Int = 0,
    val blockedPackages: Set<String> = defaultProtectedPackages(),
    val emergencyUnlocksUsedToday: Int = 1,
    val isProActive: Boolean = false,
    val selectedPlanName: String = "YEARLY",
    val antiBypassInterceptCount: Int = 0,
    val lastBootRestoredAtMillis: Long = 0L,
    val dailyLimitMinutes: Int = 60,
    val limitAlertsEnabled: Boolean = true,
    val lastAlertDateKey: String = ""
)

fun defaultProtectedPackages(): Set<String> = setOf(
    ShieldEngineConfig.PACKAGE_INSTAGRAM,
    ShieldEngineConfig.PACKAGE_YOUTUBE,
    ShieldEngineConfig.PACKAGE_SNAPCHAT,
    ShieldEngineConfig.PACKAGE_TIKTOK,
    ShieldEngineConfig.PACKAGE_TIKTOK_ALT
)

/**
 * Hardware-backed AES-256 encrypted persistence layer built on Jetpack Security
 * [EncryptedSharedPreferences] (`AES256_SIV` key encryption + `AES256_GCM` value encryption).
 *
 * Persists Strict Lock UTC deadlines so countdowns survive device reboots without losing
 * a single second of enforced lockdown.
 */
object OxamSecureStore {

    private const val PREFS_FILE_NAME = "oxam_secure_prefs"
    private const val FALLBACK_PREFS_NAME = "oxam_secure_prefs_fallback"

    private const val KEY_INITIALIZED = "initialized"
    private const val KEY_STRICT_LOCK_ACTIVE = "strict_lock_active"
    private const val KEY_FOCUS_PRESET_MINS = "focus_preset_minutes"
    private const val KEY_LOCK_END_WALL_CLOCK_MS = "lock_end_wall_clock_ms"
    private const val KEY_PAUSED_REMAINING_SECS = "paused_remaining_seconds"
    private const val KEY_TEMP_UNLOCK_ACTIVE = "temp_unlock_active"
    private const val KEY_TEMP_UNLOCK_END_MS = "temp_unlock_end_ms"
    private const val KEY_BLOCKED_PACKAGES = "blocked_packages"
    private const val KEY_EMERGENCY_UNLOCKS_USED = "emergency_unlocks_used"
    private const val KEY_QUOTA_DATE = "quota_date_key"
    private const val KEY_PRO_ACTIVE = "pro_active"
    private const val KEY_SELECTED_PLAN = "selected_plan"
    private const val KEY_ANTI_BYPASS_COUNT = "anti_bypass_count"
    private const val KEY_LAST_BOOT_RESTORE_MS = "last_boot_restore_ms"
    private const val KEY_DAILY_LIMIT_MINUTES = "daily_limit_minutes"
    private const val KEY_LIMIT_ALERTS_ENABLED = "limit_alerts_enabled"
    private const val KEY_LAST_ALERT_DATE = "last_alert_date_key"

    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    private fun getPrefs(context: Context): SharedPreferences {
        cachedPrefs?.let { return it }
        synchronized(this) {
            cachedPrefs?.let { return it }
            val appCtx = context.applicationContext ?: context
            val prefs = runCatching {
                val masterKey = MasterKey.Builder(appCtx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()

                EncryptedSharedPreferences.create(
                    appCtx,
                    PREFS_FILE_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrElse {
                // Safe fallback for Robolectric/JVM environments without hardware AndroidKeyStore
                appCtx.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
            }
            cachedPrefs = prefs
            return prefs
        }
    }

    @Synchronized
    fun saveStrictLockState(
        context: Context,
        isStrictLockActive: Boolean,
        focusPresetMinutes: Int,
        remainingFocusSeconds: Int,
        temporaryUnlockActive: Boolean,
        temporaryUnlockSecondsLeft: Int,
        blockedPackages: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val prefs = getPrefs(context)
        val safeRemaining = remainingFocusSeconds.coerceAtLeast(0)
        val lockEndMillis = if (isStrictLockActive && safeRemaining > 0) {
            nowMillis + safeRemaining * 1000L
        } else {
            0L
        }
        val tempEndMillis = if (temporaryUnlockActive && temporaryUnlockSecondsLeft > 0) {
            nowMillis + temporaryUnlockSecondsLeft * 1000L
        } else {
            0L
        }

        prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putBoolean(KEY_STRICT_LOCK_ACTIVE, isStrictLockActive)
            .putInt(KEY_FOCUS_PRESET_MINS, focusPresetMinutes)
            .putLong(KEY_LOCK_END_WALL_CLOCK_MS, lockEndMillis)
            .putInt(KEY_PAUSED_REMAINING_SECS, safeRemaining)
            .putBoolean(KEY_TEMP_UNLOCK_ACTIVE, temporaryUnlockActive)
            .putLong(KEY_TEMP_UNLOCK_END_MS, tempEndMillis)
            .putStringSet(KEY_BLOCKED_PACKAGES, blockedPackages)
            .apply()
    }

    @Synchronized
    fun saveQuotaAndSubscription(
        context: Context,
        emergencyUnlocksUsedToday: Int,
        isProActive: Boolean,
        selectedPlanName: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val prefs = getPrefs(context)
        prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putInt(KEY_EMERGENCY_UNLOCKS_USED, emergencyUnlocksUsedToday)
            .putString(KEY_QUOTA_DATE, formatDateKey(nowMillis))
            .putBoolean(KEY_PRO_ACTIVE, isProActive)
            .putString(KEY_SELECTED_PLAN, selectedPlanName)
            .apply()
    }

    @Synchronized
    fun saveMindfulAlertSettings(
        context: Context,
        dailyLimitMinutes: Int,
        limitAlertsEnabled: Boolean,
        markAlertSentToday: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val prefs = getPrefs(context)
        val editor = prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putInt(KEY_DAILY_LIMIT_MINUTES, dailyLimitMinutes)
            .putBoolean(KEY_LIMIT_ALERTS_ENABLED, limitAlertsEnabled)
        if (markAlertSentToday) {
            editor.putString(KEY_LAST_ALERT_DATE, formatDateKey(nowMillis))
        }
        editor.apply()
    }

    @Synchronized
    fun incrementAntiBypassCount(context: Context): Int {
        val prefs = getPrefs(context)
        val next = prefs.getInt(KEY_ANTI_BYPASS_COUNT, 0) + 1
        prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putInt(KEY_ANTI_BYPASS_COUNT, next)
            .apply()
        return next
    }

    @Synchronized
    fun readSnapshot(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): PersistedSecurityState {
        val prefs = getPrefs(context)
        if (!prefs.getBoolean(KEY_INITIALIZED, false)) {
            return PersistedSecurityState(hasPersistedConfig = false)
        }

        val todayKey = formatDateKey(nowMillis)
        val savedDateKey = prefs.getString(KEY_QUOTA_DATE, todayKey) ?: todayKey
        val unlocksUsed = if (savedDateKey == todayKey) {
            prefs.getInt(KEY_EMERGENCY_UNLOCKS_USED, 1)
        } else {
            prefs.edit()
                .putInt(KEY_EMERGENCY_UNLOCKS_USED, 0)
                .putString(KEY_QUOTA_DATE, todayKey)
                .apply()
            0
        }

        val storedStrictActive = prefs.getBoolean(KEY_STRICT_LOCK_ACTIVE, true)
        val presetMinutes = prefs.getInt(KEY_FOCUS_PRESET_MINS, 45)
        val lockEndWallClock = prefs.getLong(KEY_LOCK_END_WALL_CLOCK_MS, 0L)
        val pausedRemaining = prefs.getInt(KEY_PAUSED_REMAINING_SECS, presetMinutes * 60)

        val remainingFocusSeconds: Int
        val effectiveStrictActive: Boolean
        if (storedStrictActive) {
            if (lockEndWallClock > 0L) {
                val deltaSec = ((lockEndWallClock - nowMillis) / 1000L).toInt()
                if (deltaSec > 0) {
                    remainingFocusSeconds = deltaSec
                    effectiveStrictActive = true
                } else {
                    remainingFocusSeconds = 0
                    effectiveStrictActive = false
                }
            } else {
                remainingFocusSeconds = pausedRemaining.coerceAtLeast(0)
                effectiveStrictActive = remainingFocusSeconds > 0
            }
        } else {
            remainingFocusSeconds = pausedRemaining.coerceAtLeast(0)
            effectiveStrictActive = false
        }

        val storedTempActive = prefs.getBoolean(KEY_TEMP_UNLOCK_ACTIVE, false)
        val tempEndMillis = prefs.getLong(KEY_TEMP_UNLOCK_END_MS, 0L)
        val tempSecondsLeft = if (storedTempActive && tempEndMillis > nowMillis) {
            ((tempEndMillis - nowMillis) / 1000L).toInt().coerceAtLeast(1)
        } else {
            0
        }
        val effectiveTempActive = storedTempActive && tempSecondsLeft > 0

        val blockedPackages = prefs.getStringSet(KEY_BLOCKED_PACKAGES, null)?.toSet()
            ?: defaultProtectedPackages()

        return PersistedSecurityState(
            hasPersistedConfig = true,
            isStrictLockActive = effectiveStrictActive,
            focusPresetMinutes = presetMinutes,
            remainingFocusSeconds = remainingFocusSeconds,
            temporaryUnlockActive = effectiveTempActive,
            temporaryUnlockSecondsLeft = tempSecondsLeft,
            blockedPackages = blockedPackages,
            emergencyUnlocksUsedToday = unlocksUsed,
            isProActive = prefs.getBoolean(KEY_PRO_ACTIVE, false),
            selectedPlanName = prefs.getString(KEY_SELECTED_PLAN, "YEARLY") ?: "YEARLY",
            antiBypassInterceptCount = prefs.getInt(KEY_ANTI_BYPASS_COUNT, 0),
            lastBootRestoredAtMillis = prefs.getLong(KEY_LAST_BOOT_RESTORE_MS, 0L),
            dailyLimitMinutes = prefs.getInt(KEY_DAILY_LIMIT_MINUTES, 60),
            limitAlertsEnabled = prefs.getBoolean(KEY_LIMIT_ALERTS_ENABLED, true),
            lastAlertDateKey = prefs.getString(KEY_LAST_ALERT_DATE, "") ?: ""
        )
    }

    /**
     * Hydrates [OxamShieldRepository] from encrypted storage immediately upon reboot,
     * package upgrade, or accessibility service rebind.
     */
    @Synchronized
    fun restoreIntoRepository(
        context: Context,
        markBootRestored: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): PersistedSecurityState {
        val snapshot = readSnapshot(context, nowMillis)
        if (snapshot.hasPersistedConfig) {
            OxamShieldRepository.updateConfig(
                isStrictLockActive = snapshot.isStrictLockActive,
                temporaryUnlockActive = snapshot.temporaryUnlockActive,
                remainingFocusSeconds = snapshot.remainingFocusSeconds,
                blockedPackages = snapshot.blockedPackages
            )
            OxamShieldRepository.syncRestoredSecurityMetrics(
                antiBypassCount = snapshot.antiBypassInterceptCount,
                lastBootRestoredAtMillis = if (markBootRestored) nowMillis else snapshot.lastBootRestoredAtMillis
            )
        }

        if (markBootRestored) {
            getPrefs(context).edit()
                .putLong(KEY_LAST_BOOT_RESTORE_MS, nowMillis)
                .apply()
            OxamShieldRepository.setLastBootRestored(nowMillis)
        }
        return snapshot
    }

    @Synchronized
    fun clearForTesting(context: Context) {
        getPrefs(context).edit().clear().apply()
        cachedPrefs = null
    }

    private fun formatDateKey(timeMillis: Long): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMillis))
    }
}
