package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.AnalyticsRange
import com.example.model.AppDiscoveryState
import com.example.model.AppKind
import com.example.model.BlockedApp
import com.example.model.InstalledAppCandidate
import com.example.model.OxamUiState
import com.example.model.ProtectionDurationConfig
import com.example.model.SubscriptionPlan
import com.example.model.defaultBlockedApps
import com.example.model.isEveningSummaryWindow
import com.example.permission.SmartPermissionManager
import com.example.platform.app_discovery.InstalledAppDiscoveryManager
import com.example.security.OxamSecureStore
import com.example.service.OxamDevicePolicyHelper
import com.example.service.OxamNotificationHelper
import com.example.service.OxamPermissionChecker
import com.example.service.OxamShieldRepository
import com.example.service.ShieldEngineConfig
import com.example.session.ProtectionSessionManager
import com.example.session.ProtectionSessionSnapshot
import com.example.session.ProtectionSessionState
import com.example.session.RecoveryManager
import com.example.session.RecoveryOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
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
    private var lastToggleElapsedRealtimeMs: Long = 0L

    init {
        startFocusTicker()
        observeShieldTelemetry()
        observeSessionUpdates()
        observeRecoveryReports()
        syncShieldConfig(persistToStore = false)
    }

    /**
     * Hydrates encrypted protection timers, blocked app rules, session state,
     * and version-aware permission diagnostics on cold launch.
     */
    fun initializeSession(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        hydrateFromSecureStore(ctx)

        viewModelScope.launch {
            val permSnapshot = SmartPermissionManager.inspect(ctx)
            val reconciled = ProtectionSessionManager.reconcileFromStore(
                context = ctx,
                permissionOverride = permSnapshot
            )
            if (reconciled.state == ProtectionSessionState.DEGRADED ||
                reconciled.state == ProtectionSessionState.PREPARING
            ) {
                RecoveryManager.diagnoseAndRecover(
                    context = ctx,
                    reason = reconciled.failureReason,
                    permissionOverride = permSnapshot
                )
            }

            applySnapshotAndSession(ctx, permSnapshot, ProtectionSessionManager.session.value)
            syncShieldConfig(persistToStore = false)
        }
    }

    fun hydrateFromSecureStore(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val snapshot = OxamSecureStore.restoreIntoRepository(ctx)
        val permSnapshot = SmartPermissionManager.inspect(ctx)
        val session = ProtectionSessionManager.reconcileFromStore(
            context = ctx,
            permissionOverride = permSnapshot
        )

        val persistedApps = OxamSecureStore.readProtectedApps(ctx)
        val history = OxamSecureStore.readSessionHistory(ctx)

        if (snapshot.hasPersistedConfig) {
            val restoredPlan = runCatching {
                SubscriptionPlan.valueOf(snapshot.selectedPlanName)
            }.getOrDefault(SubscriptionPlan.YEARLY)
            val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

            val effectiveActive = session.state == ProtectionSessionState.ACTIVE &&
                permSnapshot.accessibilityGranted &&
                permSnapshot.accessibilityHealth.serviceOperational

            val effectiveElapsed = if (session.elapsedProtectionSeconds > 0 || session.isLiveSession) {
                session.elapsedProtectionSeconds
            } else {
                snapshot.elapsedProtectionSeconds
            }

            val hydratedApps = (persistedApps ?: _uiState.value.apps).map { app ->
                val installed = if (app.kind == AppKind.CUSTOM) {
                    app.packageNames.any { InstalledAppDiscoveryManager.isPackageInstalledAndSupported(ctx, it) }
                } else {
                    true
                }
                val blocked = if (persistedApps != null) {
                    app.isBlocked
                } else {
                    app.packageNames.any { it in snapshot.blockedPackages }
                }
                app.copy(isBlocked = blocked, isInstalledOnDevice = installed)
            }

            _uiState.update { state ->
                state.copy(
                    accessibilityGranted = permSnapshot.accessibilityGranted,
                    usageAccessGranted = permSnapshot.usageAccessGranted,
                    deviceAdminActive = permSnapshot.deviceAdminActive,
                    batteryOptimizationIgnored = permSnapshot.batteryOptimizationIgnored,
                    notificationPermissionGranted = permSnapshot.notificationPermissionGranted,
                    isServiceConnected = permSnapshot.accessibilityHealth.serviceBoundAndConnected,
                    isServiceOperational = permSnapshot.accessibilityHealth.serviceOperational,
                    permissionSnapshot = permSnapshot,
                    sessionSnapshot = session,
                    sessionHistory = history,
                    selectedDurationMinutes = snapshot.selectedDurationMinutes,
                    deviceManagementMode = OxamDevicePolicyHelper.getManagementMode(ctx),
                    uninstallLimitationNotice = OxamDevicePolicyHelper.getUninstallLimitationNotice(ctx),
                    isProtectionActive = effectiveActive,
                    elapsedProtectionSeconds = effectiveElapsed,
                    isStrictLockActive = effectiveActive || snapshot.isFocusModeActive,
                    focusPresetMinutes = snapshot.focusPresetMinutes,
                    remainingFocusSeconds = snapshot.remainingFocusSeconds,
                    temporaryUnlockActive = snapshot.temporaryUnlockActive,
                    temporaryUnlockSecondsLeft = snapshot.temporaryUnlockSecondsLeft,
                    emergencyUnlocksUsedToday = snapshot.emergencyUnlocksUsedToday,
                    isProActive = snapshot.isProActive,
                    selectedPlan = restoredPlan,
                    dailyLimitMinutes = snapshot.dailyLimitMinutes,
                    limitAlertsEnabled = snapshot.limitAlertsEnabled,
                    accessibilityTooltipDismissed = snapshot.accessibilityTooltipDismissed || permSnapshot.accessibilityGranted,
                    dailySummaryAlreadyShownToday = snapshot.lastDailySummaryDateKey == todayKey,
                    isFocusModeActive = snapshot.isFocusModeActive,
                    focusModeDurationMinutes = snapshot.focusModeDurationMinutes,
                    focusModeSecondsRemaining = snapshot.focusModeSecondsRemaining,
                    antiBypassInterceptCount = maxOf(state.antiBypassInterceptCount, snapshot.antiBypassInterceptCount),
                    lastBootRestoredAtMillis = snapshot.lastBootRestoredAtMillis,
                    apps = hydratedApps
                )
            }
            if (snapshot.temporaryUnlockActive && snapshot.temporaryUnlockSecondsLeft > 0) {
                startTempUnlockTicker()
            }
        } else {
            _uiState.update { it.copy(sessionHistory = history) }
            refreshSystemPermissions(ctx)
            persistCurrentState(ctx)
        }
        syncShieldConfig(persistToStore = false)
    }

    /**
     * UI-only interaction for the Google Sign-In button.
     * Displays a clear temporary notification ("Google Sign-In integration will be available soon.")
     * without pretending login succeeded or storing fake credentials.
     * Ready for Supabase Auth integration in the subsequent phase.
     */
    fun onGoogleSignInClicked() {
        _uiState.update {
            it.copy(
                authNoticeMessage = "Google Sign-In integration will be available soon."
            )
        }
    }

    fun dismissAuthNotice() {
        _uiState.update { it.copy(authNoticeMessage = null) }
    }

    fun selectDurationMinutes(context: Context, minutes: Int): String? {
        val current = _uiState.value
        if (current.isProtectionActive || current.sessionSnapshot.isLiveSession) {
            return "Cannot change duration while a protection session is running."
        }
        if (minutes < ProtectionDurationConfig.MIN_CUSTOM_MINUTES ||
            minutes > ProtectionDurationConfig.MAX_CUSTOM_MINUTES
        ) {
            return "Duration must be between ${ProtectionDurationConfig.MIN_CUSTOM_MINUTES} min and 12 hours."
        }
        val ctx = context.applicationContext ?: context
        appContext = ctx
        _uiState.update {
            it.copy(
                selectedDurationMinutes = minutes,
                focusPresetMinutes = minutes,
                remainingFocusSeconds = minutes * 60,
                protectionFeedbackMessage = null
            )
        }
        OxamSecureStore.saveSelectedDurationMinutes(ctx, minutes)
        syncShieldConfig(persistToStore = true)
        return null
    }

    /**
     * UI entry point for turning Protection ON or OFF on the Home Screen.
     * Validates mandatory permissions (Accessibility + Usage Access), selected apps,
     * duration > 0, and respects existing Emergency Unlock / Strict Mode policies on stop.
     */
    fun onProtectionToggleFromUi(context: Context) {
        val current = _uiState.value
        if (!current.isProtectionActive && !current.sessionSnapshot.isLiveSession) {
            toggleProtection(
                context = context,
                requireUsageAccess = true
            )
        } else {
            requestStopProtection(context)
        }
    }

    fun requestStopProtection(context: Context) {
        val current = _uiState.value
        if (current.isOverrideLocked) {
            _uiState.update {
                it.copy(protectionFeedbackMessage = "Focus Mode lock is active until the timer completes.")
            }
            return
        }
        if (current.isProtectionActive && current.isStrictLockActive && !current.temporaryUnlockActive) {
            val allowed = onEmergencyUnlockClicked()
            if (!allowed) {
                _uiState.update {
                    it.copy(
                        protectionFeedbackMessage = "Daily emergency unlock limit reached (${current.dailyUnlockQuota}/${current.dailyUnlockQuota}). Wait for your session timer to complete."
                    )
                }
            }
            return
        }
        toggleProtection(context = context, requireUsageAccess = false)
    }

    fun confirmEndSessionViaPolicy(context: Context) {
        if (_uiState.value.isOverrideLocked) return
        cooldownTimerJob?.cancel()
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val cancelled = ProtectionSessionManager.cancelSession(ctx)
        val permSnapshot = SmartPermissionManager.inspect(ctx)
        val activePackages = _uiState.value.apps.filter { it.isBlocked }.flatMap { it.packageNames }.toSet()
        OxamSecureStore.saveProtectionTimerState(
            context = ctx,
            isProtectionActive = false,
            elapsedProtectionSeconds = cancelled.elapsedProtectionSeconds,
            blockedPackages = activePackages
        )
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
                accessibilityGranted = permSnapshot.accessibilityGranted,
                usageAccessGranted = permSnapshot.usageAccessGranted,
                permissionSnapshot = permSnapshot,
                sessionSnapshot = cancelled,
                sessionHistory = OxamSecureStore.readSessionHistory(ctx),
                isProtectionActive = false,
                elapsedProtectionSeconds = cancelled.elapsedProtectionSeconds,
                isStrictLockActive = false,
                protectionFeedbackMessage = null
            )
        }
        persistCurrentState(ctx)
        syncShieldConfig(persistToStore = false)
    }

    fun toggleProtection(
        context: Context,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallClockMs: Long = System.currentTimeMillis(),
        requireUsageAccess: Boolean = false
    ) {
        if (nowElapsedMs - lastToggleElapsedRealtimeMs < 250L && lastToggleElapsedRealtimeMs > 0L) {
            return
        }
        lastToggleElapsedRealtimeMs = nowElapsedMs

        val ctx = context.applicationContext ?: context
        appContext = ctx
        val permSnapshot = SmartPermissionManager.inspect(ctx)
        val current = _uiState.value
        val activePackages = current.apps
            .filter { it.isBlocked && it.isInstalledOnDevice }
            .flatMap { it.packageNames }
            .toSet()

        if (!current.isProtectionActive && !current.sessionSnapshot.isLiveSession) {
            if (current.selectedDurationMinutes <= 0) {
                _uiState.update {
                    it.copy(protectionFeedbackMessage = "Select a valid protection duration before starting.")
                }
                return
            }
            if (activePackages.isEmpty()) {
                _uiState.update {
                    it.copy(protectionFeedbackMessage = "Select at least one app in My Apps before starting protection.")
                }
                return
            }

            val started = ProtectionSessionManager.startSession(
                context = ctx,
                targetDurationSeconds = current.selectedDurationMinutes * 60,
                requireUsageAccess = requireUsageAccess,
                nowElapsedMs = nowElapsedMs,
                nowWallClockMs = nowWallClockMs,
                permissionOverride = permSnapshot
            )

            if (started.state == ProtectionSessionState.IDLE) {
                val report = RecoveryManager.diagnoseAndRecover(
                    context = ctx,
                    reason = started.failureReason,
                    nowElapsedMs = nowElapsedMs,
                    nowWallClockMs = nowWallClockMs,
                    permissionOverride = permSnapshot
                )
                _uiState.update {
                    it.copy(
                        accessibilityGranted = permSnapshot.accessibilityGranted,
                        usageAccessGranted = permSnapshot.usageAccessGranted,
                        deviceAdminActive = permSnapshot.deviceAdminActive,
                        batteryOptimizationIgnored = permSnapshot.batteryOptimizationIgnored,
                        notificationPermissionGranted = permSnapshot.notificationPermissionGranted,
                        isServiceConnected = permSnapshot.accessibilityHealth.serviceBoundAndConnected,
                        isServiceOperational = permSnapshot.accessibilityHealth.serviceOperational,
                        permissionSnapshot = permSnapshot,
                        sessionSnapshot = started,
                        recoveryReport = report,
                        showRestrictedSettingsGuide = permSnapshot.restrictedSettingsSuspected,
                        isProtectionActive = false,
                        isStrictLockActive = false,
                        protectionFeedbackMessage = report.userExplanation
                    )
                }
                syncShieldConfig(persistToStore = false)
                return
            }

            val isActiveNow = started.state == ProtectionSessionState.ACTIVE
            OxamSecureStore.saveProtectionTimerState(
                context = ctx,
                isProtectionActive = isActiveNow,
                elapsedProtectionSeconds = started.elapsedProtectionSeconds,
                blockedPackages = activePackages,
                nowMillis = nowWallClockMs
            )
            _uiState.update {
                it.copy(
                    accessibilityGranted = permSnapshot.accessibilityGranted,
                    usageAccessGranted = permSnapshot.usageAccessGranted,
                    deviceAdminActive = permSnapshot.deviceAdminActive,
                    batteryOptimizationIgnored = permSnapshot.batteryOptimizationIgnored,
                    notificationPermissionGranted = permSnapshot.notificationPermissionGranted,
                    isServiceConnected = permSnapshot.accessibilityHealth.serviceBoundAndConnected,
                    isServiceOperational = permSnapshot.accessibilityHealth.serviceOperational,
                    permissionSnapshot = permSnapshot,
                    sessionSnapshot = started,
                    isProtectionActive = isActiveNow,
                    isStrictLockActive = isActiveNow,
                    temporaryUnlockActive = false,
                    showRestrictedSettingsGuide = false,
                    protectionFeedbackMessage = if (started.state == ProtectionSessionState.PREPARING) {
                        started.degradedReason
                    } else {
                        null
                    }
                )
            }
            syncShieldConfig(persistToStore = false)
        } else {
            val cancelled = ProtectionSessionManager.cancelSession(
                context = ctx,
                nowElapsedMs = nowElapsedMs,
                nowWallClockMs = nowWallClockMs
            )
            val frozenElapsed = cancelled.elapsedProtectionSeconds
            OxamSecureStore.saveProtectionTimerState(
                context = ctx,
                isProtectionActive = false,
                elapsedProtectionSeconds = frozenElapsed,
                blockedPackages = activePackages,
                nowMillis = nowWallClockMs
            )
            _uiState.update {
                it.copy(
                    accessibilityGranted = permSnapshot.accessibilityGranted,
                    usageAccessGranted = permSnapshot.usageAccessGranted,
                    deviceAdminActive = permSnapshot.deviceAdminActive,
                    batteryOptimizationIgnored = permSnapshot.batteryOptimizationIgnored,
                    notificationPermissionGranted = permSnapshot.notificationPermissionGranted,
                    isServiceConnected = permSnapshot.accessibilityHealth.serviceBoundAndConnected,
                    isServiceOperational = permSnapshot.accessibilityHealth.serviceOperational,
                    permissionSnapshot = permSnapshot,
                    sessionSnapshot = cancelled,
                    sessionHistory = OxamSecureStore.readSessionHistory(ctx),
                    isProtectionActive = false,
                    elapsedProtectionSeconds = frozenElapsed,
                    isStrictLockActive = it.isOverrideLocked,
                    protectionFeedbackMessage = null
                )
            }
            syncShieldConfig(persistToStore = false)
        }
    }

    fun resetProtectionTimer(context: Context) {
        if (_uiState.value.isProtectionActive || _uiState.value.sessionSnapshot.isLiveSession) return
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val idle = ProtectionSessionManager.resetToIdle(ctx)
        val activePackages = _uiState.value.apps.filter { it.isBlocked }.flatMap { it.packageNames }.toSet()
        OxamSecureStore.saveProtectionTimerState(
            context = ctx,
            isProtectionActive = false,
            elapsedProtectionSeconds = 0,
            blockedPackages = activePackages
        )
        _uiState.update {
            it.copy(
                sessionSnapshot = idle,
                elapsedProtectionSeconds = 0,
                protectionFeedbackMessage = null
            )
        }
    }

    fun clearProtectionFeedback() {
        _uiState.update { it.copy(protectionFeedbackMessage = null) }
    }

    fun openRestrictedSettingsGuide() {
        _uiState.update { it.copy(showRestrictedSettingsGuide = true) }
    }

    fun dismissRestrictedSettingsGuide() {
        _uiState.update { it.copy(showRestrictedSettingsGuide = false) }
    }

    fun runRecoveryCheck(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val permSnapshot = SmartPermissionManager.inspect(ctx)
        val report = RecoveryManager.diagnoseAndRecover(
            context = ctx,
            permissionOverride = permSnapshot
        )
        val session = ProtectionSessionManager.session.value
        applySnapshotAndSession(ctx, permSnapshot, session)
        _uiState.update { state ->
            state.copy(
                recoveryReport = report,
                showRestrictedSettingsGuide = permSnapshot.restrictedSettingsSuspected &&
                    !permSnapshot.accessibilityGranted,
                protectionFeedbackMessage = if (report.outcome != RecoveryOutcome.RECOVERED) {
                    report.userExplanation
                } else {
                    null
                }
            )
        }
    }

    private fun observeSessionUpdates() {
        viewModelScope.launch {
            ProtectionSessionManager.session.collect { session ->
                val history = appContext?.let { OxamSecureStore.readSessionHistory(it) }
                _uiState.update { state ->
                    val active = session.state == ProtectionSessionState.ACTIVE && state.accessibilityGranted
                    val nextElapsed = if (session.isLiveSession || session.elapsedProtectionSeconds > 0) {
                        session.elapsedProtectionSeconds
                    } else {
                        state.elapsedProtectionSeconds
                    }
                    state.copy(
                        sessionSnapshot = session,
                        sessionHistory = history ?: state.sessionHistory,
                        isProtectionActive = active,
                        isStrictLockActive = active || state.isOverrideLocked,
                        elapsedProtectionSeconds = nextElapsed,
                        protectionFeedbackMessage = when (session.state) {
                            ProtectionSessionState.DEGRADED,
                            ProtectionSessionState.RECOVERING,
                            ProtectionSessionState.PREPARING -> session.degradedReason ?: state.protectionFeedbackMessage
                            ProtectionSessionState.ACTIVE -> null
                            ProtectionSessionState.COMPLETED -> "Protection session completed."
                            else -> state.protectionFeedbackMessage
                        }
                    )
                }
            }
        }
    }

    private fun observeRecoveryReports() {
        viewModelScope.launch {
            RecoveryManager.lastReport.collect { report ->
                _uiState.update { it.copy(recoveryReport = report) }
            }
        }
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
                        isServiceOperational = telemetry.isServiceOperational,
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

        val protectionEnforced = state.isProtectionActive || state.isStrictLockActive || state.isOverrideLocked

        OxamShieldRepository.updateConfig(
            isStrictLockActive = protectionEnforced,
            temporaryUnlockActive = if (state.isOverrideLocked) false else state.temporaryUnlockActive,
            remainingFocusSeconds = state.remainingFocusSeconds,
            blockedPackages = activePackages,
            isFocusModeActive = state.isFocusModeActive && state.focusModeSecondsRemaining > 0,
            focusModeSecondsRemaining = state.focusModeSecondsRemaining
        )

        val ctx = appContext
        if (persistToStore && ctx != null) {
            persistCurrentState(ctx)
        }
        if (ctx != null) {
            OxamDevicePolicyHelper.syncUninstallPolicy(
                context = ctx,
                blockUninstall = state.isOverrideLocked || (protectionEnforced && !state.temporaryUnlockActive)
            )
        }
    }

    private fun persistCurrentState(context: Context) {
        val state = _uiState.value
        val activePackages = state.apps
            .filter { it.isBlocked }
            .flatMap { it.packageNames }
            .toSet()

        OxamSecureStore.saveSelectedDurationMinutes(context, state.selectedDurationMinutes)
        OxamSecureStore.saveProtectedApps(context, state.apps)
        OxamSecureStore.saveProtectionTimerState(
            context = context,
            isProtectionActive = state.isProtectionActive,
            elapsedProtectionSeconds = state.elapsedProtectionSeconds,
            blockedPackages = activePackages
        )
        OxamSecureStore.saveStrictLockState(
            context = context,
            isStrictLockActive = state.isStrictLockActive || state.isProtectionActive,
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
        OxamSecureStore.saveFocusModeState(
            context = context,
            isFocusModeActive = state.isFocusModeActive,
            focusModeDurationMinutes = state.focusModeDurationMinutes,
            focusModeSecondsRemaining = state.focusModeSecondsRemaining
        )
    }

    private fun startFocusTicker() {
        focusTimerJob?.cancel()
        focusTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val ctx = appContext
                val sessionSnapshot = if (ctx != null && ProtectionSessionManager.session.value.isLiveSession) {
                    ProtectionSessionManager.tick(ctx)
                } else {
                    ProtectionSessionManager.session.value
                }

                var completedFocusModeNow = false
                _uiState.update { state ->
                    val nextElapsed = if (sessionSnapshot.state == ProtectionSessionState.ACTIVE) {
                        sessionSnapshot.elapsedProtectionSeconds
                    } else {
                        state.elapsedProtectionSeconds
                    }

                    val nextStrictSeconds = if (state.isStrictLockActive && !state.temporaryUnlockActive && state.remainingFocusSeconds > 0) {
                        state.remainingFocusSeconds - 1
                    } else {
                        state.remainingFocusSeconds
                    }
                    val nextFocusModeSeconds: Int
                    val nextFocusModeActive: Boolean
                    if (state.isFocusModeActive && state.focusModeSecondsRemaining > 0) {
                        val decremented = state.focusModeSecondsRemaining - 1
                        if (decremented <= 0) {
                            nextFocusModeSeconds = 0
                            nextFocusModeActive = false
                            completedFocusModeNow = true
                        } else {
                            nextFocusModeSeconds = decremented
                            nextFocusModeActive = true
                        }
                    } else {
                        nextFocusModeSeconds = 0
                        nextFocusModeActive = false
                    }
                    state.copy(
                        sessionSnapshot = sessionSnapshot,
                        elapsedProtectionSeconds = nextElapsed,
                        remainingFocusSeconds = nextStrictSeconds,
                        isFocusModeActive = nextFocusModeActive,
                        focusModeSecondsRemaining = nextFocusModeSeconds
                    )
                }
                if (completedFocusModeNow) {
                    syncShieldConfig(persistToStore = true)
                }
            }
        }
    }

    fun refreshSystemPermissions(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val permSnapshot = SmartPermissionManager.inspect(ctx)
        val usageMap = if (permSnapshot.usageAccessGranted) {
            OxamPermissionChecker.queryTodayTargetUsageMinutes(ctx)
        } else {
            emptyMap()
        }
        OxamShieldRepository.setDeviceAdminActive(permSnapshot.deviceAdminActive)

        var sessionChanged = false
        val currentSession = ProtectionSessionManager.session.value
        if (currentSession.isLiveSession) {
            if (!permSnapshot.accessibilityGranted || permSnapshot.accessibilityHealth.disconnectedUnexpectedly) {
                RecoveryManager.diagnoseAndRecover(
                    context = ctx,
                    permissionOverride = permSnapshot
                )
                sessionChanged = true
            } else if ((currentSession.state == ProtectionSessionState.PREPARING ||
                    currentSession.state == ProtectionSessionState.DEGRADED ||
                    currentSession.state == ProtectionSessionState.RECOVERING) &&
                permSnapshot.accessibilityHealth.serviceOperational
            ) {
                ProtectionSessionManager.onAccessibilityServiceConnected(ctx)
                sessionChanged = true
            }
        }

        applySnapshotAndSession(
            ctx = ctx,
            permSnapshot = permSnapshot,
            session = ProtectionSessionManager.session.value,
            usageMap = usageMap
        )

        if (sessionChanged) {
            syncShieldConfig(persistToStore = true)
        }
    }

    private fun applySnapshotAndSession(
        ctx: Context,
        permSnapshot: com.example.permission.PermissionSnapshot,
        session: ProtectionSessionSnapshot,
        usageMap: Map<String, Int> = emptyMap()
    ) {
        val active = session.state == ProtectionSessionState.ACTIVE && permSnapshot.accessibilityGranted
        _uiState.update { state ->
            state.copy(
                isAuthChecking = false,
                accessibilityGranted = permSnapshot.accessibilityGranted,
                usageAccessGranted = permSnapshot.usageAccessGranted,
                deviceAdminActive = permSnapshot.deviceAdminActive,
                batteryOptimizationIgnored = permSnapshot.batteryOptimizationIgnored,
                notificationPermissionGranted = permSnapshot.notificationPermissionGranted,
                isServiceConnected = permSnapshot.accessibilityHealth.serviceBoundAndConnected,
                isServiceOperational = permSnapshot.accessibilityHealth.serviceOperational,
                permissionSnapshot = permSnapshot,
                sessionSnapshot = session,
                deviceManagementMode = OxamDevicePolicyHelper.getManagementMode(ctx),
                uninstallLimitationNotice = OxamDevicePolicyHelper.getUninstallLimitationNotice(ctx),
                isProtectionActive = active,
                isStrictLockActive = active || state.isOverrideLocked,
                elapsedProtectionSeconds = if (session.isLiveSession || session.elapsedProtectionSeconds > 0) {
                    session.elapsedProtectionSeconds
                } else {
                    state.elapsedProtectionSeconds
                },
                showRestrictedSettingsGuide = if (permSnapshot.accessibilityGranted) {
                    false
                } else {
                    state.showRestrictedSettingsGuide
                },
                protectionFeedbackMessage = when {
                    session.state == ProtectionSessionState.DEGRADED ||
                        session.state == ProtectionSessionState.RECOVERING ||
                        session.state == ProtectionSessionState.PREPARING -> session.degradedReason
                    active -> null
                    else -> state.protectionFeedbackMessage
                },
                accessibilityTooltipDismissed = state.accessibilityTooltipDismissed || permSnapshot.accessibilityGranted,
                apps = if (usageMap.isEmpty()) {
                    state.apps
                } else {
                    state.apps.map { app ->
                        val realMinutes = app.packageNames.sumOf { usageMap[it] ?: 0 }
                        app.copy(liveUsageMinutes = realMinutes)
                    }
                }
            )
        }
    }

    fun advanceAccessibilityTooltip(context: Context) {
        val currentStep = _uiState.value.accessibilityTooltipStep
        if (currentStep < 2) {
            _uiState.update { it.copy(accessibilityTooltipStep = currentStep + 1) }
        } else {
            dismissAccessibilityTooltip(context)
        }
    }

    fun dismissAccessibilityTooltip(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        _uiState.update {
            it.copy(
                accessibilityTooltipDismissed = true,
                accessibilityTooltipStep = 0
            )
        }
        OxamSecureStore.saveAccessibilityTooltipDismissed(ctx, dismissed = true)
    }

    fun reopenAccessibilityTooltip(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        _uiState.update {
            it.copy(
                accessibilityTooltipDismissed = false,
                accessibilityTooltipStep = 0
            )
        }
        OxamSecureStore.saveAccessibilityTooltipDismissed(ctx, dismissed = false)
    }

    fun evaluateEveningSummaryIfNeeded(
        context: Context,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (!isEveningSummaryWindow(hourOfDay)) return
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        val snapshot = OxamSecureStore.readSnapshot(ctx, nowMillis)
        if (snapshot.lastDailySummaryDateKey != todayKey && !_uiState.value.dailySummaryAlreadyShownToday) {
            _uiState.update { it.copy(showDailySummaryModal = true) }
        }
    }

    fun openDailySummaryModal() {
        _uiState.update { it.copy(showDailySummaryModal = true) }
    }

    fun dismissDailySummaryModal(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        OxamSecureStore.markDailySummaryShownToday(ctx, nowMillis)
        _uiState.update {
            it.copy(
                showDailySummaryModal = false,
                dailySummaryAlreadyShownToday = true
            )
        }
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

    fun openAppInfoForRestrictedSettings(context: Context) {
        OxamPermissionChecker.openAppDetailsForRestrictedSettings(context)
    }

    fun openUsageAccessSettings(context: Context) {
        OxamPermissionChecker.openUsageAccessSettings(context)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        OxamPermissionChecker.openBatteryOptimizationSettings(context)
    }

    fun openOemBackgroundSettings(context: Context) {
        OxamPermissionChecker.openOemBackgroundSettings(context)
    }

    fun buildDeviceAdminIntent(context: Context): Intent {
        return OxamDevicePolicyHelper.buildAddDeviceAdminIntent(context)
    }

    fun selectFocusModeDuration(minutes: Int) {
        if (_uiState.value.isOverrideLocked) return
        val clamped = minutes.coerceIn(5, 240)
        _uiState.update { it.copy(focusModeDurationMinutes = clamped) }
        appContext?.let { persistCurrentState(it) }
    }

    fun startFocusMode(durationMinutes: Int = _uiState.value.focusModeDurationMinutes) {
        if (_uiState.value.isOverrideLocked) return
        val clamped = durationMinutes.coerceIn(5, 240)
        cooldownTimerJob?.cancel()
        tempUnlockTimerJob?.cancel()
        _uiState.update {
            it.copy(
                isFocusModeActive = true,
                focusModeDurationMinutes = clamped,
                focusModeSecondsRemaining = clamped * 60,
                isStrictLockActive = true,
                temporaryUnlockActive = false,
                temporaryUnlockSecondsLeft = 0,
                showEmergencySheet = false,
                emergencyCooldownSeconds = 0
            )
        }
        syncShieldConfig(persistToStore = true)
    }

    fun loadInstalledApps(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val existingPackages = _uiState.value.apps.flatMap { it.packageNames }.toSet()
        _uiState.update {
            it.copy(
                appDiscoveryState = it.appDiscoveryState.copy(isLoading = true, errorMessage = null)
            )
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                InstalledAppDiscoveryManager.discoverLaunchableApps(ctx, existingPackages)
            }
            _uiState.update { it.copy(appDiscoveryState = result) }
        }
    }

    fun addSelectedInstalledApps(
        context: Context,
        candidates: List<InstalledAppCandidate>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (candidates.isEmpty()) return
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val current = _uiState.value
        val existingPackages = current.apps.flatMap { it.packageNames }.toMutableSet()
        val addedApps = mutableListOf<BlockedApp>()
        val failedNames = mutableListOf<String>()
        var duplicateCount = 0

        for (candidate in candidates) {
            val pkg = candidate.packageName.trim()
            if (pkg.isBlank()) continue
            if (pkg in existingPackages) {
                duplicateCount += 1
                continue
            }
            if (!candidate.isSupported ||
                !InstalledAppDiscoveryManager.isPackageInstalledAndSupported(ctx, pkg)
            ) {
                failedNames.add(candidate.appName)
                continue
            }
            existingPackages.add(pkg)
            val resolvedKind = when (pkg) {
                ShieldEngineConfig.PACKAGE_INSTAGRAM -> AppKind.INSTAGRAM
                ShieldEngineConfig.PACKAGE_YOUTUBE -> AppKind.YOUTUBE
                ShieldEngineConfig.PACKAGE_SNAPCHAT -> AppKind.SNAPCHAT
                ShieldEngineConfig.PACKAGE_TIKTOK,
                ShieldEngineConfig.PACKAGE_TIKTOK_ALT -> AppKind.TIKTOK
                else -> AppKind.CUSTOM
            }
            val targetLabel = when (resolvedKind) {
                AppKind.INSTAGRAM -> "Reels & Explore Video"
                AppKind.YOUTUBE -> "Shorts Tab & Player"
                AppKind.SNAPCHAT -> "Spotlight Feed"
                AppKind.TIKTOK -> "For You & Short Feed"
                AppKind.CUSTOM -> "App Guard during Active Protection"
            }
            addedApps.add(
                BlockedApp(
                    id = pkg,
                    name = candidate.appName,
                    packageNames = setOf(pkg),
                    blockedTargetLabel = targetLabel,
                    blockedCountToday = 0,
                    minutesSavedToday = 0,
                    isBlocked = true,
                    kind = resolvedKind,
                    category = candidate.category,
                    addedAtMillis = nowMillis,
                    isInstalledOnDevice = true
                )
            )
        }

        val updatedApps = current.apps + addedApps
        OxamSecureStore.saveProtectedApps(ctx, updatedApps)

        val engineSynced = if (current.isProtectionActive && !current.isServiceOperational) {
            false
        } else {
            true
        }

        val feedback = buildString {
            if (addedApps.isNotEmpty()) {
                val noun = if (addedApps.size == 1) "app" else "apps"
                if (current.isProtectionActive && engineSynced) {
                    append("Added ${addedApps.size} $noun and synced with active protection.")
                } else if (current.isProtectionActive) {
                    append("Added ${addedApps.size} $noun, but protection service is offline — restore service to enforce.")
                } else {
                    append("Added ${addedApps.size} $noun to My Apps (turn Protection ON to enforce).")
                }
            }
            if (failedNames.isNotEmpty()) {
                if (isNotEmpty()) append(" ")
                append("Could not add: ${failedNames.joinToString(", ")} (uninstalled or unsupported).")
            }
            if (addedApps.isEmpty() && failedNames.isEmpty() && duplicateCount > 0) {
                append("Selected apps are already in My Apps.")
            }
        }

        _uiState.update { state ->
            state.copy(
                apps = updatedApps,
                myAppsFeedbackMessage = feedback.ifBlank { null },
                appDiscoveryState = state.appDiscoveryState.copy(
                    candidates = state.appDiscoveryState.candidates.map { c ->
                        if (c.packageName in existingPackages) c.copy(alreadyAdded = true) else c
                    }
                )
            )
        }
        syncShieldConfig(persistToStore = true)
    }

    fun removeProtectedApp(context: Context, appId: String): Boolean {
        val current = _uiState.value
        val targetApp = current.apps.firstOrNull { it.id == appId } ?: return false
        val activeStrictSession = current.isOverrideLocked ||
            (current.isProtectionActive && current.isStrictLockActive && !current.temporaryUnlockActive)
        if (activeStrictSession && targetApp.isBlocked) {
            _uiState.update {
                it.copy(
                    myAppsFeedbackMessage = "Turn off Protection or complete Focus Mode before removing ${targetApp.name}."
                )
            }
            return false
        }
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val updatedApps = current.apps.filterNot { it.id == appId }
        val removedPackages = targetApp.packageNames
        OxamSecureStore.saveProtectedApps(ctx, updatedApps)
        _uiState.update { state ->
            state.copy(
                apps = updatedApps,
                myAppsFeedbackMessage = "Removed ${targetApp.name} from My Apps.",
                appDiscoveryState = state.appDiscoveryState.copy(
                    candidates = state.appDiscoveryState.candidates.map { c ->
                        if (c.packageName in removedPackages) c.copy(alreadyAdded = false) else c
                    }
                )
            )
        }
        syncShieldConfig(persistToStore = true)
        return true
    }

    fun clearMyAppsFeedback() {
        _uiState.update { it.copy(myAppsFeedbackMessage = null) }
    }

    fun toggleAppBlock(appId: String) {
        val current = _uiState.value
        val targetApp = current.apps.firstOrNull { it.id == appId } ?: return
        val activeStrictSession = current.isOverrideLocked ||
            (current.isProtectionActive && current.isStrictLockActive && !current.temporaryUnlockActive)
        if (activeStrictSession && targetApp.isBlocked) {
            _uiState.update {
                it.copy(
                    myAppsFeedbackMessage = "Active session policy prevents disabling ${targetApp.name} while protection is locked."
                )
            }
            return
        }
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
        if (_uiState.value.isOverrideLocked && !active) {
            return
        }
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
        if (current.isOverrideLocked) {
            return false
        }
        if (current.unlocksRemaining <= 0 && !current.isProActive) {
            return false
        }
        startCooldownTimer()
        return true
    }

    private fun startCooldownTimer() {
        if (_uiState.value.isOverrideLocked) return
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
        if (_uiState.value.isOverrideLocked) return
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

    fun signOut(context: Context, onComplete: () -> Unit = {}) {
        if (_uiState.value.isOverrideLocked) return
        val ctx = context.applicationContext ?: context
        appContext = ctx
        cooldownTimerJob?.cancel()
        tempUnlockTimerJob?.cancel()

        viewModelScope.launch {
            ProtectionSessionManager.resetToIdle(ctx)
            val permSnapshot = SmartPermissionManager.inspect(ctx)
            val savedApps = OxamSecureStore.readProtectedApps(ctx) ?: _uiState.value.apps
            val savedHistory = OxamSecureStore.readSessionHistory(ctx)
            _uiState.update {
                OxamUiState(
                    isAuthChecking = false,
                    isAuthenticated = false,
                    accessibilityGranted = permSnapshot.accessibilityGranted,
                    usageAccessGranted = permSnapshot.usageAccessGranted,
                    deviceAdminActive = permSnapshot.deviceAdminActive,
                    batteryOptimizationIgnored = permSnapshot.batteryOptimizationIgnored,
                    notificationPermissionGranted = permSnapshot.notificationPermissionGranted,
                    isServiceConnected = it.isServiceConnected,
                    isServiceOperational = it.isServiceOperational,
                    permissionSnapshot = permSnapshot,
                    sessionHistory = savedHistory,
                    selectedDurationMinutes = it.selectedDurationMinutes,
                    deviceManagementMode = OxamDevicePolicyHelper.getManagementMode(ctx),
                    uninstallLimitationNotice = OxamDevicePolicyHelper.getUninstallLimitationNotice(ctx),
                    apps = savedApps
                )
            }
            syncShieldConfig(persistToStore = true)
            onComplete()
        }
    }

    override fun onCleared() {
        super.onCleared()
        focusTimerJob?.cancel()
        cooldownTimerJob?.cancel()
        tempUnlockTimerJob?.cancel()
    }
}
