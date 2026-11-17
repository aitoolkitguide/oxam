package com.example.viewmodel

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.AnalyticsRange
import com.example.model.OxamUiState
import com.example.model.SubscriptionPlan
import com.example.model.defaultBlockedApps
import com.example.security.OxamSecureStore
import com.example.service.OxamDevicePolicyHelper
import com.example.service.OxamNotificationHelper
import com.example.service.OxamPermissionChecker
import com.example.service.OxamShieldRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OxamViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(OxamUiState())
    val uiState: StateFlow<OxamUiState> = _uiState.asStateFlow()

    private var focusTimerJob: Job? = null
    private var cooldownTimerJob: Job? = null
    private var tempUnlockTimerJob: Job? = null

    private var lastAppliedSessionBlocks: Map<String, Int> = emptyMap()
    private var appContext: Context? = null

    init {
        startFocusTicker()
        observeShieldTelemetry()
        syncShieldConfig(persistToStore = false)
    }

    /**
     * Hydrates encrypted strict-lock timers, quotas, subscription state, mindful alert settings,
     * and blocked app rules from [OxamSecureStore].
     */
    fun hydrateFromSecureStore(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val snapshot = OxamSecureStore.restoreIntoRepository(ctx)
        val permStatus = OxamPermissionChecker.checkPermissions(ctx)

        if (snapshot.hasPersistedConfig) {
            val restoredPlan = runCatching {
                SubscriptionPlan.valueOf(snapshot.selectedPlanName)
            }.getOrDefault(SubscriptionPlan.YEARLY)

            _uiState.update { state ->
                state.copy(
                    accessibilityGranted = permStatus.accessibilityEnabled,
                    usageAccessGranted = permStatus.usageAccessGranted,
                    deviceAdminActive = permStatus.deviceAdminActive,
                    batteryOptimizationIgnored = permStatus.batteryOptimizationIgnored,
                    notificationPermissionGranted = permStatus.notificationPermissionGranted,
                    isStrictLockActive = snapshot.isStrictLockActive,
                    focusPresetMinutes = snapshot.focusPresetMinutes,
                    remainingFocusSeconds = snapshot.remainingFocusSeconds,
                    temporaryUnlockActive = snapshot.temporaryUnlockActive,
                    temporaryUnlockSecondsLeft = snapshot.temporaryUnlockSecondsLeft,
                    emergencyUnlocksUsedToday = snapshot.emergencyUnlocksUsedToday,
                    isProActive = snapshot.isProActive,
                    selectedPlan = restoredPlan,
                    dailyLimitMinutes = snapshot.dailyLimitMinutes,
                    limitAlertsEnabled = snapshot.limitAlertsEnabled,
                    antiBypassInterceptCount = maxOf(state.antiBypassInterceptCount, snapshot.antiBypassInterceptCount),
                    lastBootRestoredAtMillis = snapshot.lastBootRestoredAtMillis,
                    apps = state.apps.map { app ->
                        app.copy(isBlocked = app.packageNames.any { it in snapshot.blockedPackages })
                    }
                )
            }
            if (snapshot.temporaryUnlockActive && snapshot.temporaryUnlockSecondsLeft > 0) {
                startTempUnlockTicker()
            }
        } else {
            refreshSystemPermissions(ctx)
            persistCurrentState(ctx)
        }
        syncShieldConfig(persistToStore = false)
        maybeDispatchAutoLimitNotification(ctx)
    }

    private fun observeShieldTelemetry() {
        viewModelScope.launch {
            OxamShieldRepository.telemetry.collect { telemetry ->
                _uiState.update { state ->
                    val updatedApps = state.apps.map { app ->
                        val prevSession = app.packageNames.sumOf { lastAppliedSessionBlocks[it] ?: 0 }
                        val latestSession = app.packageNames.sumOf { telemetry.sessionBlocksByPackage[it] ?: 0 }
                        val delta = (latestSession - prevSession).coerceAtLeast(0)
                        if (delta > 0) {
                            app.copy(
                                blockedCountToday = app.blockedCountToday + delta,
                                minutesSavedToday = app.minutesSavedToday + (delta * 4)
                            )
                        } else {
                            app
                        }
                    }
                    lastAppliedSessionBlocks = telemetry.sessionBlocksByPackage

                    val banner = telemetry.lastBlockedAttempt?.let { attempt ->
                        "${attempt.reason} (${attempt.packageName.substringAfterLast('.')})"
                    }

                    state.copy(
                        isServiceConnected = telemetry.isServiceConnected,
                        deviceAdminActive = state.deviceAdminActive || telemetry.isDeviceAdminActive,
                        antiBypassInterceptCount = maxOf(state.antiBypassInterceptCount, telemetry.antiBypassTriggersCount),
                        lastBootRestoredAtMillis = maxOf(state.lastBootRestoredAtMillis, telemetry.lastBootRestoredAtMillis),
                        lastBlockedBanner = banner,
                        apps = updatedApps
                    )
                }
            }
        }
    }

    private fun syncShieldConfig(persistToStore: Boolean = true) {
        val state = _uiState.value
        val activePackages = state.apps
            .filter { it.isBlocked }
            .flatMap { it.packageNames }
            .toSet()

        OxamShieldRepository.updateConfig(
            isStrictLockActive = state.isStrictLockActive,
            temporaryUnlockActive = state.temporaryUnlockActive,
            remainingFocusSeconds = state.remainingFocusSeconds,
            blockedPackages = activePackages
        )

        val ctx = appContext
        if (persistToStore && ctx != null) {
            persistCurrentState(ctx)
        }
        if (ctx != null) {
            OxamDevicePolicyHelper.syncUninstallPolicy(
                context = ctx,
                blockUninstall = state.isStrictLockActive && !state.temporaryUnlockActive
            )
        }
    }

    private fun persistCurrentState(context: Context) {
        val state = _uiState.value
        val activePackages = state.apps
            .filter { it.isBlocked }
            .flatMap { it.packageNames }
            .toSet()

        OxamSecureStore.saveStrictLockState(
            context = context,
            isStrictLockActive = state.isStrictLockActive,
            focusPresetMinutes = state.focusPresetMinutes,
            remainingFocusSeconds = state.remainingFocusSeconds,
            temporaryUnlockActive = state.temporaryUnlockActive,
            temporaryUnlockSecondsLeft = state.temporaryUnlockSecondsLeft,
            blockedPackages = activePackages
        )
        OxamSecureStore.saveQuotaAndSubscription(
            context = context,
            emergencyUnlocksUsedToday = state.emergencyUnlocksUsedToday,
            isProActive = state.isProActive,
            selectedPlanName = state.selectedPlan.name
        )
        OxamSecureStore.saveMindfulAlertSettings(
            context = context,
            dailyLimitMinutes = state.dailyLimitMinutes,
            limitAlertsEnabled = state.limitAlertsEnabled
        )
    }

    private fun startFocusTicker() {
        focusTimerJob?.cancel()
        focusTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _uiState.update { state ->
                    if (state.isStrictLockActive && !state.temporaryUnlockActive && state.remainingFocusSeconds > 0) {
                        state.copy(remainingFocusSeconds = state.remainingFocusSeconds - 1)
                    } else {
                        state
                    }
                }
                syncShieldConfig(persistToStore = false)
            }
        }
    }

    fun refreshSystemPermissions(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val status = OxamPermissionChecker.checkPermissions(ctx)
        val usageMap = if (status.usageAccessGranted) {
            OxamPermissionChecker.queryTodayTargetUsageMinutes(ctx)
        } else {
            emptyMap()
        }
        OxamShieldRepository.setDeviceAdminActive(status.deviceAdminActive)

        _uiState.update { state ->
            state.copy(
                accessibilityGranted = status.accessibilityEnabled,
                usageAccessGranted = status.usageAccessGranted,
                deviceAdminActive = status.deviceAdminActive,
                batteryOptimizationIgnored = status.batteryOptimizationIgnored,
                notificationPermissionGranted = status.notificationPermissionGranted,
                apps = state.apps.map { app ->
                    val realMinutes = app.packageNames.sumOf { usageMap[it] ?: 0 }
                    app.copy(liveUsageMinutes = realMinutes)
                }
            )
        }
        maybeDispatchAutoLimitNotification(ctx)
    }

    private fun maybeDispatchAutoLimitNotification(context: Context) {
        val state = _uiState.value
        if (!state.limitAlertsEnabled || !state.isApproachingDailyLimit) return

        val snapshot = OxamSecureStore.readSnapshot(context)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (snapshot.lastAlertDateKey == todayKey) return

        val posted = OxamNotificationHelper.postLimitApproachingNotification(
            context = context,
            usedMinutes = state.effectiveTodayUsageMinutes,
            dailyLimitMinutes = state.dailyLimitMinutes,
            blockedReelsToday = state.totalReelsBlockedToday
        )
        if (posted) {
            OxamSecureStore.saveMindfulAlertSettings(
                context = context,
                dailyLimitMinutes = state.dailyLimitMinutes,
                limitAlertsEnabled = state.limitAlertsEnabled,
                markAlertSentToday = true
            )
            _uiState.update {
                it.copy(lastAlertFeedback = "Mindful check-in alert sent (${state.effectiveTodayUsageMinutes}m / ${state.dailyLimitMinutes}m)")
            }
        }
    }

    fun setDailyLimitMinutes(context: Context, minutes: Int) {
        val clamped = minutes.coerceIn(15, 240)
        val ctx = context.applicationContext ?: context
        appContext = ctx
        _uiState.update {
            it.copy(
                dailyLimitMinutes = clamped,
                lastAlertFeedback = "Daily limit set to ${clamped}m"
            )
        }
        OxamSecureStore.saveMindfulAlertSettings(
            context = ctx,
            dailyLimitMinutes = clamped,
            limitAlertsEnabled = _uiState.value.limitAlertsEnabled
        )
        maybeDispatchAutoLimitNotification(ctx)
    }

    fun setLimitAlertsEnabled(context: Context, enabled: Boolean) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        _uiState.update {
            it.copy(
                limitAlertsEnabled = enabled,
                notificationPermissionGranted = OxamPermissionChecker.hasNotificationPermission(ctx),
                lastAlertFeedback = if (enabled) "Mindful alerts enabled" else "Mindful alerts muted"
            )
        }
        OxamSecureStore.saveMindfulAlertSettings(
            context = ctx,
            dailyLimitMinutes = _uiState.value.dailyLimitMinutes,
            limitAlertsEnabled = enabled
        )
    }

    fun triggerMindfulLimitNotification(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val state = _uiState.value
        val hasPerm = OxamPermissionChecker.hasNotificationPermission(ctx)
        if (!hasPerm) {
            _uiState.update {
                it.copy(
                    notificationPermissionGranted = false,
                    lastAlertFeedback = "Notification permission required to post system alert"
                )
            }
            return
        }
        val posted = OxamNotificationHelper.postLimitApproachingNotification(
            context = ctx,
            usedMinutes = state.effectiveTodayUsageMinutes,
            dailyLimitMinutes = state.dailyLimitMinutes,
            blockedReelsToday = state.totalReelsBlockedToday
        )
        _uiState.update {
            it.copy(
                notificationPermissionGranted = true,
                lastAlertFeedback = if (posted) {
                    "Sent alert: ${state.effectiveTodayUsageMinutes}m of ${state.dailyLimitMinutes}m daily budget"
                } else {
                    "Unable to post notification on this device"
                }
            )
        }
    }

    fun selectAnalyticsRange(range: AnalyticsRange) {
        _uiState.update { it.copy(analyticsRange = range) }
    }

    fun openAccessibilitySettings(context: Context) {
        OxamPermissionChecker.openAccessibilitySettings(context)
    }

    fun openUsageAccessSettings(context: Context) {
        OxamPermissionChecker.openUsageAccessSettings(context)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        OxamPermissionChecker.openBatteryOptimizationSettings(context)
    }

    fun buildDeviceAdminIntent(context: Context): Intent {
        return OxamDevicePolicyHelper.buildAddDeviceAdminIntent(context)
    }

    fun loginWithGoogle() {
        _uiState.update {
            it.copy(
                isAuthenticated = true,
                userName = "Alex Rivera",
                userEmail = "alex.rivera@gmail.com",
                authProvider = "Google"
            )
        }
    }

    fun loginWithPhoneOtp(phoneNumber: String) {
        val cleanPhone = phoneNumber.trim().ifEmpty { "+91 98765 43210" }
        _uiState.update {
            it.copy(
                isAuthenticated = true,
                userName = "Oxam Member",
                userEmail = cleanPhone,
                authProvider = "Phone OTP"
            )
        }
    }

    fun toggleAppBlock(appId: String) {
        _uiState.update { state ->
            state.copy(
                apps = state.apps.map { app ->
                    if (app.id == appId) app.copy(isBlocked = !app.isBlocked) else app
                }
            )
        }
        syncShieldConfig(persistToStore = true)
    }

    fun setStrictLockActive(active: Boolean) {
        _uiState.update { state ->
            val nextSeconds = if (active && state.remainingFocusSeconds == 0) {
                state.focusPresetMinutes * 60
            } else {
                state.remainingFocusSeconds
            }
            state.copy(
                isStrictLockActive = active,
                remainingFocusSeconds = nextSeconds,
                temporaryUnlockActive = if (active) false else state.temporaryUnlockActive
            )
        }
        syncShieldConfig(persistToStore = true)
    }

    fun selectFocusPreset(minutes: Int) {
        _uiState.update {
            it.copy(
                focusPresetMinutes = minutes,
                remainingFocusSeconds = minutes * 60,
                isStrictLockActive = true,
                temporaryUnlockActive = false
            )
        }
        syncShieldConfig(persistToStore = true)
    }

    fun onEmergencyUnlockClicked(): Boolean {
        val current = _uiState.value
        if (current.unlocksRemaining <= 0 && !current.isProActive) {
            return false
        }
        startCooldownTimer()
        return true
    }

    private fun startCooldownTimer() {
        cooldownTimerJob?.cancel()
        val initialWait = if (_uiState.value.isProActive) 3 else 10
        _uiState.update {
            it.copy(
                showEmergencySheet = true,
                emergencyCooldownSeconds = initialWait
            )
        }
        cooldownTimerJob = viewModelScope.launch {
            while (_uiState.value.emergencyCooldownSeconds > 0) {
                delay(1000L)
                _uiState.update { state ->
                    state.copy(
                        emergencyCooldownSeconds = (state.emergencyCooldownSeconds - 1).coerceAtLeast(0)
                    )
                }
            }
        }
    }

    fun dismissEmergencySheet() {
        cooldownTimerJob?.cancel()
        _uiState.update {
            it.copy(
                showEmergencySheet = false,
                emergencyCooldownSeconds = 0
            )
        }
    }

    fun confirmEmergencyUnlock() {
        cooldownTimerJob?.cancel()
        _uiState.update { state ->
            val newUsed = if (state.isProActive) {
                state.emergencyUnlocksUsedToday
            } else {
                (state.emergencyUnlocksUsedToday + 1).coerceAtMost(state.dailyUnlockQuota)
            }
            state.copy(
                showEmergencySheet = false,
                emergencyCooldownSeconds = 0,
                emergencyUnlocksUsedToday = newUsed,
                temporaryUnlockActive = true,
                temporaryUnlockSecondsLeft = 5 * 60
            )
        }
        syncShieldConfig(persistToStore = true)
        startTempUnlockTicker()
    }

    private fun startTempUnlockTicker() {
        tempUnlockTimerJob?.cancel()
        tempUnlockTimerJob = viewModelScope.launch {
            while (_uiState.value.temporaryUnlockActive && _uiState.value.temporaryUnlockSecondsLeft > 0) {
                delay(1000L)
                _uiState.update { state ->
                    val next = state.temporaryUnlockSecondsLeft - 1
                    if (next <= 0) {
                        state.copy(temporaryUnlockActive = false, temporaryUnlockSecondsLeft = 0)
                    } else {
                        state.copy(temporaryUnlockSecondsLeft = next)
                    }
                }
                syncShieldConfig(persistToStore = false)
            }
            syncShieldConfig(persistToStore = true)
        }
    }

    fun relockImmediately() {
        tempUnlockTimerJob?.cancel()
        _uiState.update {
            it.copy(
                temporaryUnlockActive = false,
                temporaryUnlockSecondsLeft = 0,
                isStrictLockActive = true
            )
        }
        syncShieldConfig(persistToStore = true)
    }

    fun selectSubscriptionPlan(plan: SubscriptionPlan) {
        _uiState.update { it.copy(selectedPlan = plan) }
        appContext?.let { persistCurrentState(it) }
    }

    fun activateProSubscription() {
        _uiState.update {
            it.copy(
                isProActive = true,
                showEmergencySheet = false,
                emergencyCooldownSeconds = 0
            )
        }
        appContext?.let { persistCurrentState(it) }
    }

    fun logout() {
        cooldownTimerJob?.cancel()
        tempUnlockTimerJob?.cancel()
        _uiState.update {
            OxamUiState(
                accessibilityGranted = it.accessibilityGranted,
                usageAccessGranted = it.usageAccessGranted,
                deviceAdminActive = it.deviceAdminActive,
                batteryOptimizationIgnored = it.batteryOptimizationIgnored,
                notificationPermissionGranted = it.notificationPermissionGranted,
                isServiceConnected = it.isServiceConnected,
                apps = defaultBlockedApps()
            )
        }
        syncShieldConfig(persistToStore = true)
    }

    override fun onCleared() {
        super.onCleared()
        focusTimerJob?.cancel()
        cooldownTimerJob?.cancel()
        tempUnlockTimerJob?.cancel()
    }
}
