package com.example.security

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.model.AppKind
import com.example.model.BlockedApp
import com.example.model.ProtectionSessionRecord
import com.example.service.OxamShieldRepository
import com.example.service.ShieldEngineConfig
import com.example.session.FailureReason
import com.example.session.ProtectionSessionSnapshot
import com.example.session.ProtectionSessionState
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PersistedSecurityState(
    val hasPersistedConfig: Boolean = false,
    val isStrictLockActive: Boolean = false,
    val isProtectionActive: Boolean = false,
    val elapsedProtectionSeconds: Int = 0,
    val protectionStartedAtMillis: Long = 0L,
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
    val lastAlertDateKey: String = "",
    val accessibilityTooltipDismissed: Boolean = false,
    val lastDailySummaryDateKey: String = "",
    val isFocusModeActive: Boolean = false,
    val focusModeDurationMinutes: Int = 30,
    val focusModeSecondsRemaining: Int = 0,
    val selectedDurationMinutes: Int = 30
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
 * Persists protection toggle state, elapsed wall-clock timer, and strict-lock deadlines
 * across app restarts and device reboots.
 */
object OxamSecureStore {

    private const val PREFS_FILE_NAME = "oxam_secure_prefs"
    private const val FALLBACK_PREFS_NAME = "oxam_secure_prefs_fallback"

    private const val KEY_INITIALIZED = "initialized"
    private const val KEY_STRICT_LOCK_ACTIVE = "strict_lock_active"
    private const val KEY_PROTECTION_ACTIVE = "protection_active"
    private const val KEY_PROTECTION_ELAPSED_BASE_SECS = "protection_elapsed_base_seconds"
    private const val KEY_PROTECTION_STARTED_AT_MS = "protection_started_at_wall_clock_ms"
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
    private const val KEY_A11Y_TOOLTIP_DISMISSED = "a11y_tooltip_dismissed"
    private const val KEY_LAST_DAILY_SUMMARY_DATE = "last_daily_summary_date_key"
    private const val KEY_FOCUS_MODE_ACTIVE = "focus_mode_active"
    private const val KEY_FOCUS_MODE_DURATION_MINS = "focus_mode_duration_minutes"
    private const val KEY_FOCUS_MODE_END_MS = "focus_mode_end_wall_clock_ms"

    // Session Engine & Permission Diagnostics Keys
    private const val KEY_PERM_REQUESTED_PREFIX = "perm_requested_"
    private const val KEY_SESSION_ID = "session_id"
    private const val KEY_SESSION_STATE = "session_state"
    private const val KEY_SESSION_STARTED_WALL_MS = "session_started_wall_ms"
    private const val KEY_SESSION_STARTED_ELAPSED_MS = "session_started_elapsed_ms"
    private const val KEY_SESSION_TARGET_DURATION_SECS = "session_target_duration_secs"
    private const val KEY_SESSION_TARGET_END_WALL_MS = "session_target_end_wall_ms"
    private const val KEY_SESSION_TARGET_END_ELAPSED_MS = "session_target_end_elapsed_ms"
    private const val KEY_SESSION_ACCUMULATED_ACTIVE_SECS = "session_accumulated_active_secs"
    private const val KEY_SESSION_BOOT_COUNT = "session_boot_count"
    private const val KEY_SESSION_DEGRADED_REASON = "session_degraded_reason"
    private const val KEY_SESSION_FAILURE_REASON = "session_failure_reason"
    private const val KEY_SESSION_RECOVERY_ATTEMPTS = "session_recovery_attempts"
    private const val KEY_SESSION_UPDATED_WALL_MS = "session_updated_wall_ms"
    private const val KEY_SELECTED_DURATION_MINS = "selected_duration_minutes"
    private const val KEY_PROTECTED_APPS_JSON = "protected_apps_json"
    private const val KEY_SESSION_HISTORY_JSON = "session_history_json"
    private const val DIRECT_BOOT_PREFS_NAME = "oxam_direct_boot_state"

    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    fun isUserUnlocked(context: Context): Boolean {
        val um = context.getSystemService(Context.USER_SERVICE) as? UserManager ?: return true
        return runCatching { um.isUserUnlocked }.getOrDefault(true)
    }

    @Synchronized
    fun markDirectBootPendingRestore(context: Context, timestampMillis: Long) {
        runCatching {
            val dpCtx = context.createDeviceProtectedStorageContext()
            dpCtx.getSharedPreferences(DIRECT_BOOT_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("pending_boot_restore", true)
                .putLong("locked_boot_ts", timestampMillis)
                .apply()
        }
    }

    @Synchronized
    fun consumeDirectBootPendingRestore(context: Context): Boolean {
        return runCatching {
            val dpCtx = context.createDeviceProtectedStorageContext()
            val prefs = dpCtx.getSharedPreferences(DIRECT_BOOT_PREFS_NAME, Context.MODE_PRIVATE)
            val pending = prefs.getBoolean("pending_boot_restore", false)
            if (pending) {
                prefs.edit().putBoolean("pending_boot_restore", false).apply()
            }
            pending
        }.getOrDefault(false)
    }

    private fun getPrefs(context: Context): SharedPreferences {
        if (!isUserUnlocked(context)) {
            return context.createDeviceProtectedStorageContext()
                .getSharedPreferences(DIRECT_BOOT_PREFS_NAME, Context.MODE_PRIVATE)
        }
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
                appCtx.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
            }
            cachedPrefs = prefs
            return prefs
        }
    }

    @Synchronized
    fun saveProtectionTimerState(
        context: Context,
        isProtectionActive: Boolean,
        elapsedProtectionSeconds: Int,
        blockedPackages: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val safeElapsed = elapsedProtectionSeconds.coerceAtLeast(0)
        val startedAt = if (isProtectionActive) nowMillis else 0L
        getPrefs(context).edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putBoolean(KEY_PROTECTION_ACTIVE, isProtectionActive)
            .putInt(KEY_PROTECTION_ELAPSED_BASE_SECS, safeElapsed)
            .putLong(KEY_PROTECTION_STARTED_AT_MS, startedAt)
            .putBoolean(KEY_STRICT_LOCK_ACTIVE, isProtectionActive)
            .putStringSet(KEY_BLOCKED_PACKAGES, blockedPackages)
            .apply()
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
    fun saveAccessibilityTooltipDismissed(
        context: Context,
        dismissed: Boolean
    ) {
        getPrefs(context).edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putBoolean(KEY_A11Y_TOOLTIP_DISMISSED, dismissed)
            .apply()
    }

    @Synchronized
    fun markDailySummaryShownToday(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val todayKey = formatDateKey(nowMillis)
        getPrefs(context).edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putString(KEY_LAST_DAILY_SUMMARY_DATE, todayKey)
            .apply()
        return todayKey
    }

    @Synchronized
    fun saveFocusModeState(
        context: Context,
        isFocusModeActive: Boolean,
        focusModeDurationMinutes: Int,
        focusModeSecondsRemaining: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val safeRemaining = focusModeSecondsRemaining.coerceAtLeast(0)
        val endWallClockMs = if (isFocusModeActive && safeRemaining > 0) {
            nowMillis + safeRemaining * 1000L
        } else {
            0L
        }
        getPrefs(context).edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putBoolean(KEY_FOCUS_MODE_ACTIVE, isFocusModeActive && safeRemaining > 0)
            .putInt(KEY_FOCUS_MODE_DURATION_MINS, focusModeDurationMinutes.coerceIn(5, 240))
            .putLong(KEY_FOCUS_MODE_END_MS, endWallClockMs)
            .apply()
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

        val storedStrictActive = prefs.getBoolean(KEY_STRICT_LOCK_ACTIVE, false)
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
                effectiveStrictActive = true
            }
        } else {
            remainingFocusSeconds = pausedRemaining.coerceAtLeast(0)
            effectiveStrictActive = false
        }

        val protectionActive = prefs.getBoolean(KEY_PROTECTION_ACTIVE, false)
        val protectionBaseSecs = prefs.getInt(KEY_PROTECTION_ELAPSED_BASE_SECS, 0).coerceAtLeast(0)
        val protectionStartedAt = prefs.getLong(KEY_PROTECTION_STARTED_AT_MS, 0L)
        val currentElapsedSecs = if (protectionActive && protectionStartedAt > 0L) {
            val extra = ((nowMillis - protectionStartedAt) / 1000L).toInt().coerceAtLeast(0)
            protectionBaseSecs + extra
        } else {
            protectionBaseSecs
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

        val storedFocusModeActive = prefs.getBoolean(KEY_FOCUS_MODE_ACTIVE, false)
        val focusModeDurationMinutes = prefs.getInt(KEY_FOCUS_MODE_DURATION_MINS, 30).coerceIn(5, 240)
        val focusModeEndMs = prefs.getLong(KEY_FOCUS_MODE_END_MS, 0L)
        val focusModeSecondsRemaining = if (storedFocusModeActive && focusModeEndMs > nowMillis) {
            ((focusModeEndMs - nowMillis) / 1000L).toInt().coerceAtLeast(1)
        } else {
            0
        }
        val effectiveFocusModeActive = storedFocusModeActive && focusModeSecondsRemaining > 0
        if (storedFocusModeActive && !effectiveFocusModeActive) {
            prefs.edit()
                .putBoolean(KEY_FOCUS_MODE_ACTIVE, false)
                .putLong(KEY_FOCUS_MODE_END_MS, 0L)
                .apply()
        }

        val effectiveProtectionOrStrict = protectionActive || effectiveStrictActive || effectiveFocusModeActive

        return PersistedSecurityState(
            hasPersistedConfig = true,
            isStrictLockActive = effectiveProtectionOrStrict,
            isProtectionActive = protectionActive,
            elapsedProtectionSeconds = currentElapsedSecs,
            protectionStartedAtMillis = if (protectionActive) protectionStartedAt else 0L,
            focusPresetMinutes = presetMinutes,
            remainingFocusSeconds = remainingFocusSeconds,
            temporaryUnlockActive = if (effectiveFocusModeActive) false else effectiveTempActive,
            temporaryUnlockSecondsLeft = if (effectiveFocusModeActive) 0 else tempSecondsLeft,
            blockedPackages = blockedPackages,
            emergencyUnlocksUsedToday = unlocksUsed,
            isProActive = prefs.getBoolean(KEY_PRO_ACTIVE, false),
            selectedPlanName = prefs.getString(KEY_SELECTED_PLAN, "YEARLY") ?: "YEARLY",
            antiBypassInterceptCount = prefs.getInt(KEY_ANTI_BYPASS_COUNT, 0),
            lastBootRestoredAtMillis = prefs.getLong(KEY_LAST_BOOT_RESTORE_MS, 0L),
            dailyLimitMinutes = prefs.getInt(KEY_DAILY_LIMIT_MINUTES, 60),
            limitAlertsEnabled = prefs.getBoolean(KEY_LIMIT_ALERTS_ENABLED, true),
            lastAlertDateKey = prefs.getString(KEY_LAST_ALERT_DATE, "") ?: "",
            accessibilityTooltipDismissed = prefs.getBoolean(KEY_A11Y_TOOLTIP_DISMISSED, false),
            lastDailySummaryDateKey = prefs.getString(KEY_LAST_DAILY_SUMMARY_DATE, "") ?: "",
            isFocusModeActive = effectiveFocusModeActive,
            focusModeDurationMinutes = focusModeDurationMinutes,
            focusModeSecondsRemaining = focusModeSecondsRemaining,
            selectedDurationMinutes = prefs.getInt(KEY_SELECTED_DURATION_MINS, 30).coerceIn(1, 720)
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
                isStrictLockActive = snapshot.isStrictLockActive || snapshot.isProtectionActive,
                temporaryUnlockActive = snapshot.temporaryUnlockActive,
                remainingFocusSeconds = snapshot.remainingFocusSeconds,
                blockedPackages = snapshot.blockedPackages,
                isFocusModeActive = snapshot.isFocusModeActive,
                focusModeSecondsRemaining = snapshot.focusModeSecondsRemaining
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
    fun markPermissionRequested(context: Context, permissionKey: String) {
        getPrefs(context).edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putBoolean("$KEY_PERM_REQUESTED_PREFIX$permissionKey", true)
            .apply()
    }

    @Synchronized
    fun wasPermissionRequested(context: Context, permissionKey: String): Boolean {
        return getPrefs(context).getBoolean("$KEY_PERM_REQUESTED_PREFIX$permissionKey", false)
    }

    @Synchronized
    fun saveSessionSnapshot(context: Context, snapshot: ProtectionSessionSnapshot) {
        getPrefs(context).edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putString(KEY_SESSION_ID, snapshot.sessionId)
            .putString(KEY_SESSION_STATE, snapshot.state.name)
            .putLong(KEY_SESSION_STARTED_WALL_MS, snapshot.startedAtWallClockMs)
            .putLong(KEY_SESSION_STARTED_ELAPSED_MS, snapshot.startedAtElapsedRealtimeMs)
            .putInt(KEY_SESSION_TARGET_DURATION_SECS, snapshot.targetDurationSeconds)
            .putLong(KEY_SESSION_TARGET_END_WALL_MS, snapshot.targetEndWallClockMs)
            .putLong(KEY_SESSION_TARGET_END_ELAPSED_MS, snapshot.targetEndElapsedRealtimeMs)
            .putInt(KEY_SESSION_ACCUMULATED_ACTIVE_SECS, snapshot.accumulatedActiveSeconds)
            .putInt(KEY_SESSION_BOOT_COUNT, snapshot.bootCountAnchor)
            .putString(KEY_SESSION_DEGRADED_REASON, snapshot.degradedReason)
            .putString(KEY_SESSION_FAILURE_REASON, snapshot.failureReason?.name)
            .putInt(KEY_SESSION_RECOVERY_ATTEMPTS, snapshot.recoveryAttempts)
            .putLong(KEY_SESSION_UPDATED_WALL_MS, snapshot.lastUpdatedWallClockMs)
            .apply()
    }

    @Synchronized
    fun readSessionSnapshot(context: Context): ProtectionSessionSnapshot? {
        val prefs = getPrefs(context)
        val stateName = prefs.getString(KEY_SESSION_STATE, null) ?: return null
        val state = runCatching { ProtectionSessionState.valueOf(stateName) }
            .getOrDefault(ProtectionSessionState.IDLE)
        val failureName = prefs.getString(KEY_SESSION_FAILURE_REASON, null)
        val failure = failureName?.let {
            runCatching { FailureReason.valueOf(it) }.getOrNull()
        }
        return ProtectionSessionSnapshot(
            sessionId = prefs.getString(KEY_SESSION_ID, "") ?: "",
            state = state,
            startedAtWallClockMs = prefs.getLong(KEY_SESSION_STARTED_WALL_MS, 0L),
            startedAtElapsedRealtimeMs = prefs.getLong(KEY_SESSION_STARTED_ELAPSED_MS, 0L),
            targetDurationSeconds = prefs.getInt(KEY_SESSION_TARGET_DURATION_SECS, 0),
            targetEndWallClockMs = prefs.getLong(KEY_SESSION_TARGET_END_WALL_MS, 0L),
            targetEndElapsedRealtimeMs = prefs.getLong(KEY_SESSION_TARGET_END_ELAPSED_MS, 0L),
            accumulatedActiveSeconds = prefs.getInt(KEY_SESSION_ACCUMULATED_ACTIVE_SECS, 0),
            bootCountAnchor = prefs.getInt(KEY_SESSION_BOOT_COUNT, -1),
            degradedReason = prefs.getString(KEY_SESSION_DEGRADED_REASON, null),
            failureReason = failure,
            recoveryAttempts = prefs.getInt(KEY_SESSION_RECOVERY_ATTEMPTS, 0),
            lastUpdatedWallClockMs = prefs.getLong(KEY_SESSION_UPDATED_WALL_MS, 0L)
        )
    }

    @Synchronized
    fun saveSelectedDurationMinutes(context: Context, minutes: Int) {
        getPrefs(context).edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putInt(KEY_SELECTED_DURATION_MINS, minutes.coerceIn(1, 720))
            .apply()
    }

    @Synchronized
    fun saveProtectedApps(context: Context, apps: List<BlockedApp>) {
        val array = JSONArray()
        for (app in apps) {
            val obj = JSONObject().apply {
                put("id", app.id)
                put("name", app.name)
                put("packages", JSONArray(app.packageNames.toList()))
                put("blockedTargetLabel", app.blockedTargetLabel)
                put("blockedCountToday", app.blockedCountToday)
                put("minutesSavedToday", app.minutesSavedToday)
                put("isBlocked", app.isBlocked)
                put("kind", app.kind.name)
                put("category", app.category)
                put("addedAtMillis", app.addedAtMillis)
            }
            array.put(obj)
        }
        val activePackages = apps.filter { it.isBlocked }.flatMap { it.packageNames }.toSet()
        getPrefs(context).edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putString(KEY_PROTECTED_APPS_JSON, array.toString())
            .putStringSet(KEY_BLOCKED_PACKAGES, activePackages)
            .apply()
    }

    @Synchronized
    fun readProtectedApps(context: Context): List<BlockedApp>? {
        val raw = getPrefs(context).getString(KEY_PROTECTED_APPS_JSON, null) ?: return null
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<BlockedApp>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val pkgArr = obj.optJSONArray("packages") ?: JSONArray()
                val pkgs = linkedSetOf<String>()
                for (j in 0 until pkgArr.length()) {
                    val pkg = pkgArr.optString(j)
                    if (pkg.isNotBlank()) pkgs.add(pkg)
                }
                if (pkgs.isEmpty()) continue
                val kindName = obj.optString("kind", AppKind.CUSTOM.name)
                val kind = runCatching { AppKind.valueOf(kindName) }.getOrDefault(AppKind.CUSTOM)
                result.add(
                    BlockedApp(
                        id = obj.optString("id", pkgs.first()),
                        name = obj.optString("name", pkgs.first()),
                        packageNames = pkgs,
                        blockedTargetLabel = obj.optString("blockedTargetLabel", "Protected App"),
                        blockedCountToday = obj.optInt("blockedCountToday", 0),
                        minutesSavedToday = obj.optInt("minutesSavedToday", 0),
                        isBlocked = obj.optBoolean("isBlocked", true),
                        kind = kind,
                        category = obj.optString("category", "App"),
                        addedAtMillis = obj.optLong("addedAtMillis", 0L)
                    )
                )
            }
            result
        }.getOrNull()
    }

    @Synchronized
    fun appendSessionRecord(context: Context, record: ProtectionSessionRecord) {
        if (record.sessionId.isBlank()) return
        val existing = readSessionHistory(context)
            .filterNot { it.sessionId == record.sessionId }
        val updated = (listOf(record) + existing).take(100)
        val array = JSONArray()
        for (entry in updated) {
            val obj = JSONObject().apply {
                put("sessionId", entry.sessionId)
                put("startTimeMillis", entry.startTimeMillis)
                put("endTimeMillis", entry.endTimeMillis)
                put("targetDurationSeconds", entry.targetDurationSeconds)
                put("actualDurationSeconds", entry.actualDurationSeconds)
                put("selectedPackages", JSONArray(entry.selectedPackages))
                put("sessionStatus", entry.sessionStatus.name)
            }
            array.put(obj)
        }
        getPrefs(context).edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putString(KEY_SESSION_HISTORY_JSON, array.toString())
            .apply()
    }

    @Synchronized
    fun readSessionHistory(context: Context): List<ProtectionSessionRecord> {
        val raw = getPrefs(context).getString(KEY_SESSION_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<ProtectionSessionRecord>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val pkgArr = obj.optJSONArray("selectedPackages") ?: JSONArray()
                val pkgs = mutableListOf<String>()
                for (j in 0 until pkgArr.length()) {
                    val pkg = pkgArr.optString(j)
                    if (pkg.isNotBlank()) pkgs.add(pkg)
                }
                val statusName = obj.optString("sessionStatus", ProtectionSessionState.COMPLETED.name)
                val status = runCatching { ProtectionSessionState.valueOf(statusName) }
                    .getOrDefault(ProtectionSessionState.COMPLETED)
                result.add(
                    ProtectionSessionRecord(
                        sessionId = obj.optString("sessionId", ""),
                        startTimeMillis = obj.optLong("startTimeMillis", 0L),
                        endTimeMillis = obj.optLong("endTimeMillis", 0L),
                        targetDurationSeconds = obj.optInt("targetDurationSeconds", 0),
                        actualDurationSeconds = obj.optInt("actualDurationSeconds", 0),
                        selectedPackages = pkgs,
                        sessionStatus = status
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun clearForTesting(context: Context) {
        getPrefs(context).edit().clear().apply()
        runCatching {
            context.createDeviceProtectedStorageContext()
                .getSharedPreferences(DIRECT_BOOT_PREFS_NAME, Context.MODE_PRIVATE)
                .edit().clear().apply()
        }
        cachedPrefs = null
    }

    private fun formatDateKey(timeMillis: Long): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMillis))
    }
}
