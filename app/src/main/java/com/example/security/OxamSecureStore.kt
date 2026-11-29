package com.example.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.clock.ClockStyleId
import com.example.diagnostics.CrashDiagnosticsManager
import com.example.diagnostics.DiagnosticCategory
import com.example.diagnostics.DiagnosticSeverity
import com.example.model.AppProtectionStatus
import com.example.model.ProtectedApp
import com.example.model.ProtectionSessionRecord
import com.example.permission.OnboardingStep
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
    val onboardingStep: OnboardingStep = OnboardingStep.WELCOME,
    val hapticFeedbackEnabled: Boolean = true
)

class OxamSecureStore(context: Context) {

    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences
        get() = getOrCreateSharedPrefs(appContext)

    private fun safeGetString(key: String, default: String? = null): String? {
        return runCatching { prefs.getString(key, default) }.getOrElse { err ->
            handleReadFailure(key, err)
            default
        }
    }

    private fun safeGetBoolean(key: String, default: Boolean): Boolean {
        return runCatching { prefs.getBoolean(key, default) }.getOrElse { err ->
            handleReadFailure(key, err)
            default
        }
    }

    private fun safeGetInt(key: String, default: Int): Int {
        return runCatching { prefs.getInt(key, default) }.getOrElse { err ->
            handleReadFailure(key, err)
            default
        }
    }

    private fun safeGetLong(key: String, default: Long): Long {
        return runCatching { prefs.getLong(key, default) }.getOrElse { err ->
            handleReadFailure(key, err)
            default
        }
    }

    private fun handleReadFailure(key: String, err: Throwable) {
        CrashDiagnosticsManager.recordEvent(
            context = appContext,
            category = DiagnosticCategory.STORAGE_RECOVERY,
            severity = DiagnosticSeverity.HIGH,
            source = "OxamSecureStore",
            message = "Recovered from corrupted preference read for key=$key",
            throwable = err
        )
        if (err is ClassCastException) {
            runCatching { prefs.edit().remove(key).apply() }
        } else if (err::class.java.simpleName.contains("AEAD", ignoreCase = true) ||
            err is SecurityException
        ) {
            resetCorruptedEncryptedPrefs(appContext)
        }
    }

    private inline fun safeEdit(crossinline block: SharedPreferences.Editor.() -> Unit) {
        runCatching {
            val editor = prefs.edit()
            editor.block()
            editor.apply()
        }.onFailure { err ->
            CrashDiagnosticsManager.recordEvent(
                context = appContext,
                category = DiagnosticCategory.STORAGE_RECOVERY,
                severity = DiagnosticSeverity.HIGH,
                source = "OxamSecureStore",
                message = "Recovered from preference write error",
                throwable = err
            )
            resetCorruptedEncryptedPrefs(appContext)
            runCatching {
                val editor = prefs.edit()
                editor.block()
                editor.apply()
            }
        }
    }

    fun readSnapshot(): SecureStoreSnapshot {
        return SecureStoreSnapshot(
            accountLabel = safeGetString(KEY_ACCOUNT_LABEL, "Local Device Profile") ?: "Local Device Profile",
            isSignedIn = safeGetBoolean(KEY_IS_SIGNED_IN, false),
            isGuestMode = safeGetBoolean(KEY_IS_GUEST_MODE, false),
            selectedDurationMinutes = safeGetInt(KEY_SELECTED_DURATION_MIN, 30).coerceIn(1, 1440),
            isCustomDuration = safeGetBoolean(KEY_IS_CUSTOM_DURATION, false),
            customHours = safeGetInt(KEY_CUSTOM_HOURS, 0).coerceIn(0, 24),
            customMinutes = safeGetInt(KEY_CUSTOM_MINUTES, 45).coerceIn(0, 59),
            strictModePreferred = safeGetBoolean(KEY_STRICT_MODE_PREFERRED, false),
            defaultFullBlockPreferred = safeGetBoolean(KEY_DEFAULT_FULL_BLOCK, true),
            sessionNotificationsEnabled = safeGetBoolean(KEY_SESSION_NOTIFICATIONS, true),
            statusNotificationsEnabled = safeGetBoolean(KEY_STATUS_NOTIFICATIONS, true),
            lastBootRestoredAtMillis = safeGetLong(KEY_LAST_BOOT_RESTORED, 0L),
            selectedClockId = readSelectedClockStyle().id,
            permissionOnboardingCompleted = isPermissionOnboardingCompleted(),
            onboardingStep = readOnboardingStep(),
            hapticFeedbackEnabled = isHapticFeedbackEnabled()
        )
    }

    fun isPermissionOnboardingCompleted(): Boolean {
        return safeGetBoolean(KEY_PERMISSION_ONBOARDING_COMPLETED, false)
    }

    fun savePermissionOnboardingCompleted(completed: Boolean) {
        safeEdit { putBoolean(KEY_PERMISSION_ONBOARDING_COMPLETED, completed) }
    }

    fun readOnboardingStep(): OnboardingStep {
        val raw = safeGetString(KEY_ONBOARDING_STEP, null)
        return OnboardingStep.fromName(raw)
    }

    fun saveOnboardingStep(step: OnboardingStep) {
        safeEdit { putString(KEY_ONBOARDING_STEP, step.name) }
    }

    fun isHapticFeedbackEnabled(): Boolean {
        return safeGetBoolean(KEY_HAPTIC_FEEDBACK_ENABLED, true)
    }

    fun saveHapticFeedbackEnabled(enabled: Boolean) {
        safeEdit { putBoolean(KEY_HAPTIC_FEEDBACK_ENABLED, enabled) }
    }

    fun getAccessibilitySettingsAttempts(): Int {
        return safeGetInt(KEY_ACC_SETTINGS_ATTEMPTS, 0).coerceAtLeast(0)
    }

    fun recordAccessibilitySettingsOpened() {
        val next = getAccessibilitySettingsAttempts() + 1
        safeEdit {
            putInt(KEY_ACC_SETTINGS_ATTEMPTS, next)
            putBoolean(KEY_ACC_RETURN_PENDING, true)
            remove(KEY_LAST_PERMISSION_ERROR)
        }
    }

    fun isAccessibilityReturnPending(): Boolean {
        return safeGetBoolean(KEY_ACC_RETURN_PENDING, false)
    }

    fun clearAccessibilityReturnPending() {
        safeEdit { putBoolean(KEY_ACC_RETURN_PENDING, false) }
    }

    fun isRestrictedSettingsConfirmed(): Boolean {
        return safeGetBoolean(KEY_RESTRICTED_SETTINGS_CONFIRMED, false)
    }

    fun setRestrictedSettingsConfirmed(confirmed: Boolean) {
        safeEdit { putBoolean(KEY_RESTRICTED_SETTINGS_CONFIRMED, confirmed) }
    }

    fun resetAccessibilityRestrictionSignals() {
        safeEdit {
            putInt(KEY_ACC_SETTINGS_ATTEMPTS, 0)
            putBoolean(KEY_ACC_RETURN_PENDING, false)
            putBoolean(KEY_RESTRICTED_SETTINGS_CONFIRMED, false)
            remove(KEY_LAST_PERMISSION_ERROR)
        }
    }

    fun readLastPermissionError(): String? {
        return safeGetString(KEY_LAST_PERMISSION_ERROR, null)?.takeIf { it.isNotBlank() }
    }

    fun saveLastPermissionError(message: String?) {
        safeEdit {
            if (message.isNullOrBlank()) {
                remove(KEY_LAST_PERMISSION_ERROR)
            } else {
                putString(KEY_LAST_PERMISSION_ERROR, message.take(300))
            }
        }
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
        safeEdit {
            putString(KEY_ACCOUNT_LABEL, accountLabel)
            putBoolean(KEY_IS_SIGNED_IN, isSignedIn)
            putBoolean(KEY_IS_GUEST_MODE, isGuestMode)
        }
    }

    fun saveDurationConfig(
        selectedMinutes: Int,
        isCustomDuration: Boolean,
        customHours: Int,
        customMinutes: Int
    ) {
        safeEdit {
            putInt(KEY_SELECTED_DURATION_MIN, selectedMinutes.coerceIn(1, 1440))
            putBoolean(KEY_IS_CUSTOM_DURATION, isCustomDuration)
            putInt(KEY_CUSTOM_HOURS, customHours.coerceIn(0, 24))
            putInt(KEY_CUSTOM_MINUTES, customMinutes.coerceIn(0, 59))
        }
    }

    fun saveStrictModePreferred(enabled: Boolean) {
        safeEdit { putBoolean(KEY_STRICT_MODE_PREFERRED, enabled) }
    }

    fun saveDefaultFullBlockPreferred(enabled: Boolean) {
        safeEdit { putBoolean(KEY_DEFAULT_FULL_BLOCK, enabled) }
    }

    fun saveNotificationPreferences(sessionEnabled: Boolean, statusEnabled: Boolean) {
        safeEdit {
            putBoolean(KEY_SESSION_NOTIFICATIONS, sessionEnabled)
            putBoolean(KEY_STATUS_NOTIFICATIONS, statusEnabled)
        }
    }

    fun markBootRestored(timestampMillis: Long = System.currentTimeMillis()) {
        safeEdit { putLong(KEY_LAST_BOOT_RESTORED, timestampMillis) }
    }

    fun readSelectedClockStyle(): ClockStyleId {
        val raw = safeGetString(KEY_SELECTED_CLOCK_ID, null)
        return ClockStyleId.fromId(raw)
    }

    fun saveSelectedClockStyle(style: ClockStyleId) {
        safeEdit { putString(KEY_SELECTED_CLOCK_ID, style.id) }
    }

    fun readProtectedApps(): List<ProtectedApp> {
        val raw = safeGetString(KEY_PROTECTED_APPS_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = ArrayList<ProtectedApp>(array.length())
            val seen = HashSet<String>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val pkg = obj.optString("packageName", "").trim()
                if (pkg.isEmpty() || !seen.add(pkg)) continue
                val statusName = obj.optString("protectionStatus", AppProtectionStatus.PAUSED.name)
                val status = runCatching { AppProtectionStatus.valueOf(statusName) }
                    .getOrDefault(AppProtectionStatus.PAUSED)
                result.add(
                    ProtectedApp(
                        packageName = pkg,
                        appName = obj.optString("appName", pkg).ifBlank { pkg },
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
        }.getOrElse { err ->
            CrashDiagnosticsManager.recordEvent(
                context = appContext,
                category = DiagnosticCategory.STORAGE_RECOVERY,
                severity = DiagnosticSeverity.MEDIUM,
                source = "OxamSecureStore.readProtectedApps",
                message = "Recovered from invalid protected apps JSON",
                throwable = err
            )
            emptyList()
        }
    }

    fun saveProtectedApps(apps: List<ProtectedApp>) {
        val array = JSONArray()
        val seen = HashSet<String>()
        apps.forEach { app ->
            if (app.packageName.isBlank() || !seen.add(app.packageName)) return@forEach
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
        safeEdit { putString(KEY_PROTECTED_APPS_JSON, array.toString()) }
    }

    fun readProtectionSession(): ProtectionSession {
        val raw = safeGetString(KEY_PROTECTION_SESSION_JSON, null) ?: return ProtectionSession()
        return runCatching {
            val obj = JSONObject(raw)
            val status = runCatching {
                SessionLifecycleState.valueOf(obj.optString("sessionStatus", SessionLifecycleState.IDLE.name))
            }.getOrDefault(SessionLifecycleState.IDLE)

            val packagesArray = obj.optJSONArray("selectedPackages")
            val pkgs = buildSet {
                if (packagesArray != null) {
                    for (i in 0 until packagesArray.length()) {
                        val pkg = packagesArray.optString(i, "")
                        if (pkg.isNotBlank()) add(pkg)
                    }
                }
            }
            ProtectionSession(
                sessionId = obj.optString("sessionId", ""),
                startTime = obj.optLong("startTime", -1L).takeIf { it > 0L },
                targetEndTime = obj.optLong("targetEndTime", -1L).takeIf { it > 0L },
                actualEndTime = obj.optLong("actualEndTime", -1L).takeIf { it > 0L },
                durationMinutes = obj.optInt("durationMinutes", 30).coerceIn(1, 1440),
                selectedPackages = pkgs,
                sessionStatus = status,
                strictModeEnabled = obj.optBoolean("strictModeEnabled", false),
                startElapsedRealtimeMillis = obj.optLong("startElapsedRealtimeMillis", -1L).takeIf { it > 0L },
                cooldownUntilMillis = obj.optLong("cooldownUntilMillis", -1L).takeIf { it > 0L },
                lastReconciledAtMillis = obj.optLong("lastReconciledAtMillis", 0L),
                startedBeforeReboot = obj.optBoolean("startedBeforeReboot", false),
                failureReason = obj.optString("failureReason", "").takeIf { it.isNotBlank() }
            )
        }.getOrElse { err ->
            CrashDiagnosticsManager.recordEvent(
                context = appContext,
                category = DiagnosticCategory.STORAGE_RECOVERY,
                severity = DiagnosticSeverity.MEDIUM,
                source = "OxamSecureStore.readProtectionSession",
                message = "Recovered from invalid session JSON",
                throwable = err
            )
            ProtectionSession()
        }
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
        safeEdit { putString(KEY_PROTECTION_SESSION_JSON, obj.toString()) }
    }

    fun readSessionHistory(): List<ProtectionSessionRecord> {
        val raw = safeGetString(KEY_SESSION_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = ArrayList<ProtectionSessionRecord>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val sid = obj.optString("sessionId", "")
                if (sid.isBlank()) continue
                val status = runCatching {
                    SessionLifecycleState.valueOf(obj.optString("sessionStatus", SessionLifecycleState.COMPLETED.name))
                }.getOrDefault(SessionLifecycleState.COMPLETED)
                result.add(
                    ProtectionSessionRecord(
                        sessionId = sid,
                        startTime = obj.optLong("startTime", 0L),
                        targetEndTime = obj.optLong("targetEndTime", 0L),
                        actualEndTime = obj.optLong("actualEndTime", 0L),
                        durationMinutes = obj.optInt("durationMinutes", 30).coerceAtLeast(1),
                        selectedPackagesCount = obj.optInt("selectedPackagesCount", 0).coerceAtLeast(0),
                        sessionStatus = status,
                        wasStrictMode = obj.optBoolean("wasStrictMode", false),
                        blockedAttemptsDuringSession = obj.optInt("blockedAttemptsDuringSession", 0).coerceAtLeast(0)
                    )
                )
            }
            result
        }.getOrElse { err ->
            CrashDiagnosticsManager.recordEvent(
                context = appContext,
                category = DiagnosticCategory.STORAGE_RECOVERY,
                severity = DiagnosticSeverity.MEDIUM,
                source = "OxamSecureStore.readSessionHistory",
                message = "Recovered from invalid session history JSON",
                throwable = err
            )
            emptyList()
        }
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
        safeEdit { putString(KEY_SESSION_HISTORY_JSON, array.toString()) }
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
        val raw = safeGetString(KEY_PERMISSION_RECORDS_JSON, null) ?: return emptyMap()
        return runCatching {
            val array = JSONArray(raw)
            val map = LinkedHashMap<PermissionId, PermissionStateRecord>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = runCatching { PermissionId.valueOf(obj.optString("permissionId", "")) }.getOrNull() ?: continue
                val status = runCatching {
                    PermissionStatus.valueOf(obj.optString("permissionStatus", ""))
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
        safeEdit { putString(KEY_PERMISSION_RECORDS_JSON, array.toString()) }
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
        private const val KEY_ONBOARDING_STEP = "onboarding_step_v1"
        private const val KEY_HAPTIC_FEEDBACK_ENABLED = "haptic_feedback_enabled"
        private const val KEY_ACC_SETTINGS_ATTEMPTS = "acc_settings_attempts_v1"
        private const val KEY_ACC_RETURN_PENDING = "acc_return_pending_v1"
        private const val KEY_RESTRICTED_SETTINGS_CONFIRMED = "restricted_settings_confirmed_v1"
        private const val KEY_LAST_PERMISSION_ERROR = "last_permission_error_v1"

        private val prefsLock = Any()

        @Volatile
        private var cachedPrefs: SharedPreferences? = null

        @Volatile
        private var cachedForContextHash: Int = 0

        private fun getOrCreateSharedPrefs(appContext: Context): SharedPreferences {
            val ctxHash = System.identityHashCode(appContext)
            cachedPrefs?.let { existing ->
                if (cachedForContextHash == ctxHash) return existing
            }
            return synchronized(prefsLock) {
                cachedPrefs?.let { existing ->
                    if (cachedForContextHash == ctxHash) return@synchronized existing
                }
                val created = createEncryptedPrefs(appContext)
                    ?: appContext.getSharedPreferences(PLAIN_PREFS_NAME, Context.MODE_PRIVATE)
                cachedPrefs = created
                cachedForContextHash = ctxHash
                created
            }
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
            }.getOrElse { err ->
                CrashDiagnosticsManager.recordEvent(
                    context = context,
                    category = DiagnosticCategory.STORAGE_RECOVERY,
                    severity = DiagnosticSeverity.HIGH,
                    source = "OxamSecureStore.createEncryptedPrefs",
                    message = "EncryptedSharedPreferences unavailable; falling back cleanly",
                    throwable = err
                )
                null
            }
        }

        private fun resetCorruptedEncryptedPrefs(context: Context) {
            synchronized(prefsLock) {
                runCatching { context.deleteSharedPreferences(ENCRYPTED_PREFS_NAME) }
                cachedPrefs = createEncryptedPrefs(context)
                    ?: context.getSharedPreferences(PLAIN_PREFS_NAME, Context.MODE_PRIVATE)
                cachedForContextHash = System.identityHashCode(context)
            }
        }
    }
}
