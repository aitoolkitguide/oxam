package com.example.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.clock.ClockStyleId
import com.example.model.AppProtectionStatus
import com.example.model.ProtectedApp
import com.example.model.ProtectionSessionRecord
import com.example.permission.PermissionId
import com.example.permission.PermissionStateRecord
import com.example.permission.PermissionStatus
import com.example.service.OxamShieldRepository
import com.example.session.ProtectionSession
import com.example.session.SessionLifecycleState
import org.json.JSONArray
import org.json.JSONObject

data class SecureStoreSnapshot(
    val accountLabel: String = "Local Device Profile",
    val isSignedIn: Boolean = false,
    val isGuestMode: Boolean = false,
    val selectedDurationMinutes: Int = 30,
    val isCustomDuration: Boolean = false,
    val customHours: Int = 0,
    val customMinutes: Int = 45,
    val strictModePreferred: Boolean = false,
    val defaultFullBlockPreferred: Boolean = true,
    val sessionNotificationsEnabled: Boolean = true,
    val statusNotificationsEnabled: Boolean = true,
    val lastBootRestoredAtMillis: Long = 0L,
    val selectedClockId: String = ClockStyleId.DEFAULT.id,
    val permissionOnboardingCompleted: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true
)

class OxamSecureStore(private val context: Context) {

    private val prefs: SharedPreferences by lazy {
        createEncryptedPrefs(context) ?: context.getSharedPreferences(PLAIN_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences? {
        return runCatching {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                ENCRYPTED_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrNull()
    }

    fun readSnapshot(): SecureStoreSnapshot {
        return SecureStoreSnapshot(
            accountLabel = prefs.getString(KEY_ACCOUNT_LABEL, "Local Device Profile") ?: "Local Device Profile",
            isSignedIn = prefs.getBoolean(KEY_IS_SIGNED_IN, false),
            isGuestMode = prefs.getBoolean(KEY_IS_GUEST_MODE, false),
            selectedDurationMinutes = prefs.getInt(KEY_SELECTED_DURATION_MIN, 30),
            isCustomDuration = prefs.getBoolean(KEY_IS_CUSTOM_DURATION, false),
            customHours = prefs.getInt(KEY_CUSTOM_HOURS, 0),
            customMinutes = prefs.getInt(KEY_CUSTOM_MINUTES, 45),
            strictModePreferred = prefs.getBoolean(KEY_STRICT_MODE_PREFERRED, false),
            defaultFullBlockPreferred = prefs.getBoolean(KEY_DEFAULT_FULL_BLOCK, true),
            sessionNotificationsEnabled = prefs.getBoolean(KEY_SESSION_NOTIFICATIONS, true),
            statusNotificationsEnabled = prefs.getBoolean(KEY_STATUS_NOTIFICATIONS, true),
            lastBootRestoredAtMillis = prefs.getLong(KEY_LAST_BOOT_RESTORED, 0L),
            selectedClockId = readSelectedClockStyle().id,
            permissionOnboardingCompleted = isPermissionOnboardingCompleted(),
            hapticFeedbackEnabled = isHapticFeedbackEnabled()
        )
    }

    fun isPermissionOnboardingCompleted(): Boolean {
        return prefs.getBoolean(KEY_PERMISSION_ONBOARDING_COMPLETED, false)
    }

    fun savePermissionOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_PERMISSION_ONBOARDING_COMPLETED, completed).apply()
    }

    fun isHapticFeedbackEnabled(): Boolean {
        return prefs.getBoolean(KEY_HAPTIC_FEEDBACK_ENABLED, true)
    }

    fun saveHapticFeedbackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTIC_FEEDBACK_ENABLED, enabled).apply()
    }

    fun restoreIntoRepository() {
        val apps = readProtectedApps()
        val session = readProtectionSession()
        OxamShieldRepository.synchronizeAppsAndSession(
            apps = apps,
            sessionStatus = session.sessionStatus,
            strictModeEnabled = session.strictModeEnabled,
            targetEndTimeMillis = session.targetEndTime
        )
    }

    fun saveAuthSession(accountLabel: String, isSignedIn: Boolean, isGuestMode: Boolean) {
        prefs.edit()
            .putString(KEY_ACCOUNT_LABEL, accountLabel)
            .putBoolean(KEY_IS_SIGNED_IN, isSignedIn)
            .putBoolean(KEY_IS_GUEST_MODE, isGuestMode)
            .apply()
    }

    fun saveDurationConfig(
        selectedMinutes: Int,
        isCustomDuration: Boolean,
        customHours: Int,
        customMinutes: Int
    ) {
        prefs.edit()
            .putInt(KEY_SELECTED_DURATION_MIN, selectedMinutes.coerceIn(1, 1440))
            .putBoolean(KEY_IS_CUSTOM_DURATION, isCustomDuration)
            .putInt(KEY_CUSTOM_HOURS, customHours.coerceIn(0, 24))
            .putInt(KEY_CUSTOM_MINUTES, customMinutes.coerceIn(0, 59))
            .apply()
    }

    fun saveStrictModePreferred(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STRICT_MODE_PREFERRED, enabled).apply()
    }

    fun saveDefaultFullBlockPreferred(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEFAULT_FULL_BLOCK, enabled).apply()
    }

    fun saveNotificationPreferences(sessionEnabled: Boolean, statusEnabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_SESSION_NOTIFICATIONS, sessionEnabled)
            .putBoolean(KEY_STATUS_NOTIFICATIONS, statusEnabled)
            .apply()
    }

    fun markBootRestored(timestampMillis: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_BOOT_RESTORED, timestampMillis).apply()
    }

    fun readSelectedClockStyle(): ClockStyleId {
        val raw = prefs.getString(KEY_SELECTED_CLOCK_ID, null)
        return ClockStyleId.fromId(raw)
    }

    fun saveSelectedClockStyle(style: ClockStyleId) {
        prefs.edit().putString(KEY_SELECTED_CLOCK_ID, style.id).apply()
    }

    fun readProtectedApps(): List<ProtectedApp> {
        val raw = prefs.getString(KEY_PROTECTED_APPS_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = ArrayList<ProtectedApp>(array.length())
            val seen = HashSet<String>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val pkg = obj.getString("packageName")
                if (!seen.add(pkg)) continue
                val statusName = obj.optString("protectionStatus", AppProtectionStatus.PAUSED.name)
                val status = runCatching { AppProtectionStatus.valueOf(statusName) }
                    .getOrDefault(AppProtectionStatus.PAUSED)
                result.add(
                    ProtectedApp(
                        packageName = pkg,
                        appName = obj.getString("appName"),
                        category = obj.optString("category", "App"),
                        addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
                        selectedStatus = obj.optBoolean("selectedStatus", true),
                        protectionStatus = status,
                        isFullAppBlocked = obj.optBoolean("isFullAppBlocked", true),
                        isShortFormBlockingEnabled = obj.optBoolean("isShortFormBlockingEnabled", true),
                        isInstalledOnDevice = obj.optBoolean("isInstalledOnDevice", true),
                        todayUsageMinutes = obj.optInt("todayUsageMinutes", 0),
                        blockedAttemptsCount = obj.optInt("blockedAttemptsCount", 0)
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun saveProtectedApps(apps: List<ProtectedApp>) {
        val array = JSONArray()
        val seen = HashSet<String>()
        apps.forEach { app ->
            if (!seen.add(app.packageName)) return@forEach
            val obj = JSONObject().apply {
                put("packageName", app.packageName)
                put("appName", app.appName)
                put("category", app.category)
                put("addedAt", app.addedAt)
                put("selectedStatus", app.selectedStatus)
                put("protectionStatus", app.protectionStatus.name)
                put("isFullAppBlocked", app.isFullAppBlocked)
                put("isShortFormBlockingEnabled", app.isShortFormBlockingEnabled)
                put("isInstalledOnDevice", app.isInstalledOnDevice)
                put("todayUsageMinutes", app.todayUsageMinutes)
                put("blockedAttemptsCount", app.blockedAttemptsCount)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_PROTECTED_APPS_JSON, array.toString()).apply()
    }

    fun readProtectionSession(): ProtectionSession {
        val raw = prefs.getString(KEY_PROTECTION_SESSION_JSON, null) ?: return ProtectionSession()
        return runCatching {
            val obj = JSONObject(raw)
            val status = runCatching {
                SessionLifecycleState.valueOf(obj.optString("sessionStatus", SessionLifecycleState.IDLE.name))
            }.getOrDefault(SessionLifecycleState.IDLE)

            val packagesArray = obj.optJSONArray("selectedPackages")
            val pkgs = buildSet {
                if (packagesArray != null) {
                    for (i in 0 until packagesArray.length()) {
                        add(packagesArray.getString(i))
                    }
                }
            }
            ProtectionSession(
                sessionId = obj.optString("sessionId", ""),
                startTime = obj.optLong("startTime", -1L).takeIf { it > 0L },
                targetEndTime = obj.optLong("targetEndTime", -1L).takeIf { it > 0L },
                actualEndTime = obj.optLong("actualEndTime", -1L).takeIf { it > 0L },
                durationMinutes = obj.optInt("durationMinutes", 30),
                selectedPackages = pkgs,
                sessionStatus = status,
                strictModeEnabled = obj.optBoolean("strictModeEnabled", false),
                startElapsedRealtimeMillis = obj.optLong("startElapsedRealtimeMillis", -1L).takeIf { it > 0L },
                cooldownUntilMillis = obj.optLong("cooldownUntilMillis", -1L).takeIf { it > 0L },
                lastReconciledAtMillis = obj.optLong("lastReconciledAtMillis", 0L),
                startedBeforeReboot = obj.optBoolean("startedBeforeReboot", false),
                failureReason = obj.optString("failureReason", "").takeIf { it.isNotBlank() }
            )
        }.getOrDefault(ProtectionSession())
    }

    fun saveProtectionSession(session: ProtectionSession) {
        val packagesArray = JSONArray().apply {
            session.selectedPackages.forEach { put(it) }
        }
        val obj = JSONObject().apply {
            put("sessionId", session.sessionId)
            put("startTime", session.startTime ?: -1L)
            put("targetEndTime", session.targetEndTime ?: -1L)
            put("actualEndTime", session.actualEndTime ?: -1L)
            put("durationMinutes", session.durationMinutes)
            put("selectedPackages", packagesArray)
            put("sessionStatus", session.sessionStatus.name)
            put("strictModeEnabled", session.strictModeEnabled)
            put("startElapsedRealtimeMillis", session.startElapsedRealtimeMillis ?: -1L)
            put("cooldownUntilMillis", session.cooldownUntilMillis ?: -1L)
            put("lastReconciledAtMillis", session.lastReconciledAtMillis)
            put("startedBeforeReboot", session.startedBeforeReboot)
            put("failureReason", session.failureReason ?: "")
        }
        prefs.edit().putString(KEY_PROTECTION_SESSION_JSON, obj.toString()).apply()
    }

    fun readSessionHistory(): List<ProtectionSessionRecord> {
        val raw = prefs.getString(KEY_SESSION_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = ArrayList<ProtectionSessionRecord>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val status = runCatching {
                    SessionLifecycleState.valueOf(obj.optString("sessionStatus", SessionLifecycleState.COMPLETED.name))
                }.getOrDefault(SessionLifecycleState.COMPLETED)
                result.add(
                    ProtectionSessionRecord(
                        sessionId = obj.getString("sessionId"),
                        startTime = obj.getLong("startTime"),
                        targetEndTime = obj.getLong("targetEndTime"),
                        actualEndTime = obj.getLong("actualEndTime"),
                        durationMinutes = obj.getInt("durationMinutes"),
                        selectedPackagesCount = obj.optInt("selectedPackagesCount", 0),
                        sessionStatus = status,
                        wasStrictMode = obj.optBoolean("wasStrictMode", false),
                        blockedAttemptsDuringSession = obj.optInt("blockedAttemptsDuringSession", 0)
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun appendSessionRecord(record: ProtectionSessionRecord) {
        val existing = readSessionHistory().filterNot { it.sessionId == record.sessionId }
        val updated = (listOf(record) + existing).take(100)
        val array = JSONArray()
        updated.forEach { item ->
            val obj = JSONObject().apply {
                put("sessionId", item.sessionId)
                put("startTime", item.startTime)
                put("targetEndTime", item.targetEndTime)
                put("actualEndTime", item.actualEndTime)
                put("durationMinutes", item.durationMinutes)
                put("selectedPackagesCount", item.selectedPackagesCount)
                put("sessionStatus", item.sessionStatus.name)
                put("wasStrictMode", item.wasStrictMode)
                put("blockedAttemptsDuringSession", item.blockedAttemptsDuringSession)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_SESSION_HISTORY_JSON, array.toString()).apply()
    }

    fun markPermissionRequested(id: PermissionId, timestampMillis: Long = System.currentTimeMillis()) {
        val current = readPermissionRecords().toMutableMap()
        val prev = current[id]
        if (prev == null || prev.permissionStatus != PermissionStatus.GRANTED) {
            current[id] = PermissionStateRecord(
                permissionId = id,
                permissionStatus = PermissionStatus.REQUESTED,
                isRequired = prev?.isRequired ?: (id == PermissionId.ACCESSIBILITY || id == PermissionId.USAGE_ACCESS),
                firstGrantedAt = prev?.firstGrantedAt,
                lastVerifiedAt = timestampMillis,
                failureReason = null,
                recoveryInstructions = prev?.recoveryInstructions
            )
            savePermissionRecords(current)
        }
    }

    fun readPermissionRecords(): Map<PermissionId, PermissionStateRecord> {
        val raw = prefs.getString(KEY_PERMISSION_RECORDS_JSON, null) ?: return emptyMap()
        return runCatching {
            val array = JSONArray(raw)
            val map = LinkedHashMap<PermissionId, PermissionStateRecord>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = runCatching { PermissionId.valueOf(obj.getString("permissionId")) }.getOrNull() ?: continue
                val status = runCatching {
                    PermissionStatus.valueOf(obj.getString("permissionStatus"))
                }.getOrDefault(PermissionStatus.NOT_REQUESTED)
                val isReq = obj.optBoolean("isRequired", id == PermissionId.ACCESSIBILITY || id == PermissionId.USAGE_ACCESS)
                val firstGranted = obj.optLong("firstGrantedAt", -1L).takeIf { it > 0L }
                map[id] = PermissionStateRecord(
                    permissionId = id,
                    permissionStatus = status,
                    isRequired = isReq,
                    firstGrantedAt = firstGranted,
                    lastVerifiedAt = obj.optLong("lastVerifiedAt", 0L),
                    failureReason = obj.optString("failureReason", "").takeIf { it.isNotBlank() },
                    recoveryInstructions = obj.optString("recoveryInstructions", "").takeIf { it.isNotBlank() }
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun savePermissionRecords(records: Map<PermissionId, PermissionStateRecord>) {
        val array = JSONArray()
        records.values.forEach { record ->
            val obj = JSONObject().apply {
                put("permissionId", record.permissionId.name)
                put("permissionStatus", record.permissionStatus.name)
                put("isRequired", record.isRequired)
                put("firstGrantedAt", record.firstGrantedAt ?: -1L)
                put("lastVerifiedAt", record.lastVerifiedAt)
                put("failureReason", record.failureReason ?: "")
                put("recoveryInstructions", record.recoveryInstructions ?: "")
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_PERMISSION_RECORDS_JSON, array.toString()).apply()
    }

    companion object {
        private const val ENCRYPTED_PREFS_NAME = "oxam_secure_prefs"
        private const val PLAIN_PREFS_NAME = "oxam_fallback_prefs"

        private const val KEY_ACCOUNT_LABEL = "account_label"
        private const val KEY_IS_SIGNED_IN = "is_signed_in"
        private const val KEY_IS_GUEST_MODE = "is_guest_mode"
        private const val KEY_SELECTED_DURATION_MIN = "selected_duration_min"
        private const val KEY_IS_CUSTOM_DURATION = "is_custom_duration"
        private const val KEY_CUSTOM_HOURS = "custom_hours"
        private const val KEY_CUSTOM_MINUTES = "custom_minutes"
        private const val KEY_STRICT_MODE_PREFERRED = "strict_mode_preferred"
        private const val KEY_DEFAULT_FULL_BLOCK = "default_full_block"
        private const val KEY_SESSION_NOTIFICATIONS = "session_notifications"
        private const val KEY_STATUS_NOTIFICATIONS = "status_notifications"
        private const val KEY_LAST_BOOT_RESTORED = "last_boot_restored"
        private const val KEY_PROTECTED_APPS_JSON = "protected_apps_v2_json"
        private const val KEY_PROTECTION_SESSION_JSON = "protection_session_v2_json"
        private const val KEY_SESSION_HISTORY_JSON = "session_history_v2_json"
        private const val KEY_PERMISSION_RECORDS_JSON = "permission_records_json"
        private const val KEY_SELECTED_CLOCK_ID = "selected_clock_style_id"
        private const val KEY_PERMISSION_ONBOARDING_COMPLETED = "permission_onboarding_completed"
        private const val KEY_HAPTIC_FEEDBACK_ENABLED = "haptic_feedback_enabled"
    }
}
