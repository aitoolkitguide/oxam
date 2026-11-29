package com.example.viewmodel

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.clock.ClockStyleId
import com.example.diagnostics.CrashDiagnosticsManager
import com.example.model.ActivityLoadState
import com.example.model.AppDiscoveryState
import com.example.model.AppProtectionStatus
import com.example.model.OxamUiState
import com.example.model.ProtectedApp
import com.example.model.computeActivityMetrics
import com.example.model.validateCustomDuration
import com.example.permission.OnboardingStep
import com.example.permission.PermissionId
import com.example.permission.PermissionSnapshot
import com.example.permission.SmartPermissionManager
import com.example.platform.app_discovery.InstalledAppDiscoveryManager
import com.example.security.OxamSecureStore
import com.example.service.OxamDevicePolicyHelper
import com.example.service.OxamPermissionChecker
import com.example.service.OxamShieldRepository
import com.example.service.SettingsLaunchResult
import com.example.session.ActivationResult
import com.example.session.ProtectionReadinessChecker
import com.example.session.ProtectionSessionManager
import com.example.session.RecoveryManager
import com.example.session.RecoveryOption
import com.example.session.RecoveryResult
import com.example.session.SessionLifecycleState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OxamViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val store = OxamSecureStore(appContext)

    private val _uiState = MutableStateFlow(OxamUiState())
    val uiState: StateFlow<OxamUiState> = _uiState.asStateFlow()

    init {
        hydrateInitialState()
        observeRepository()
        startTickerLoop()
    }

    private fun hydrateInitialState() {
        store.restoreIntoRepository()
        val prefs = store.readSnapshot()
        val storedApps = store.readProtectedApps()
        val history = store.readSessionHistory()
        val session = ProtectionSessionManager.reconcileFromStore(
            context = appContext,
            store = store,
            syncForegroundService = false
        )
        val remaining = ProtectionSessionManager.computeRemainingSeconds(session)
        val permissions = SmartPermissionManager.inspect(appContext, store)
        val serviceState = OxamShieldRepository.serviceState.value
        val readiness = ProtectionReadinessChecker.evaluate(
            context = appContext,
            permissionSnapshot = permissions,
            serviceState = serviceState,
            protectedApps = storedApps
        )

        val restoredStep = resolveEffectiveStep(prefs.onboardingStep, permissions)
        val events = CrashDiagnosticsManager.readEvents(appContext)
        val compat = CrashDiagnosticsManager.buildCompatibilitySummary(appContext)

        _uiState.update {
            it.copy(
                accountLabel = prefs.accountLabel,
                isSignedIn = prefs.isSignedIn,
                isGuestMode = prefs.isGuestMode,
                isPermissionOnboardingCompleted = prefs.permissionOnboardingCompleted,
                onboardingStep = restoredStep,
                hapticsEnabled = prefs.hapticFeedbackEnabled,
                hasRevokedPermissions = permissions.hasRevokedPermissions,
                revokedPermissionTitles = permissions.revokedRequiredPermissions.map { perm -> perm.id.title },
                permissionSnapshot = permissions,
                serviceState = serviceState,
                activeSession = session,
                protectionRemainingSeconds = remaining,
                protectionTotalSeconds = (session.durationMinutes * 60L).coerceAtLeast(60L),
                durationConfig = it.durationConfig.copy(
                    selectedMinutes = prefs.selectedDurationMinutes,
                    isCustomDuration = prefs.isCustomDuration,
                    customHours = prefs.customHours,
                    customMinutes = prefs.customMinutes
                ),
                strictModePreferred = prefs.strictModePreferred,
                defaultFullBlockPreferred = prefs.defaultFullBlockPreferred,
                sessionNotificationsEnabled = prefs.sessionNotificationsEnabled,
                statusNotificationsEnabled = prefs.statusNotificationsEnabled,
                protectedApps = storedApps,
                sessionHistory = history,
                activityMetrics = computeActivityMetrics(history, storedApps.count { app -> app.selectedStatus }),
                activityLoadState = ActivityLoadState.READY,
                selectedClockStyle = store.readSelectedClockStyle(),
                readinessReport = readiness,
                diagnosticEvents = events,
                compatibilitySummary = compat
            )
        }

        // Verify installed status asynchronously on IO thread to keep cold start fast & crash-free
        if (storedApps.isNotEmpty()) {
            viewModelScope.launch {
                val verifiedApps = withContext(Dispatchers.IO) {
                    storedApps.map { app ->
                        val installed = InstalledAppDiscoveryManager.isPackageInstalledAndLaunchable(
                            appContext,
                            app.packageName
                        )
                        app.copy(
                            isInstalledOnDevice = installed,
                            protectionStatus = if (!installed) AppProtectionStatus.UNAVAILABLE else app.protectionStatus
                        )
                    }
                }
                if (verifiedApps != storedApps) {
                    withContext(Dispatchers.IO) { store.saveProtectedApps(verifiedApps) }
                    val updatedReadiness = ProtectionReadinessChecker.evaluate(
                        context = appContext,
                        permissionSnapshot = _uiState.value.permissionSnapshot,
                        serviceState = OxamShieldRepository.serviceState.value,
                        protectedApps = verifiedApps
                    )
                    _uiState.update { state ->
                        state.copy(
                            protectedApps = verifiedApps,
                            activityMetrics = computeActivityMetrics(
                                state.sessionHistory,
                                verifiedApps.count { app -> app.selectedStatus }
                            ),
                            readinessReport = updatedReadiness
                        )
                    }
                }
            }
        }
    }

    private fun resolveEffectiveStep(
        storedStep: OnboardingStep,
        permissions: PermissionSnapshot
    ): OnboardingStep {
        val accGranted = permissions.statusOf(PermissionId.ACCESSIBILITY).isGranted
        val usageGranted = permissions.statusOf(PermissionId.USAGE_ACCESS).isGranted

        return when {
            storedStep == OnboardingStep.WELCOME && !accGranted -> OnboardingStep.WELCOME
            !accGranted -> {
                if (storedStep == OnboardingStep.ACCESSIBILITY_RESTRICTED && permissions.isRestrictedConfirmed) {
                    OnboardingStep.ACCESSIBILITY_RESTRICTED
                } else {
                    OnboardingStep.ACCESSIBILITY
                }
            }
            !usageGranted -> OnboardingStep.USAGE_ACCESS
            storedStep == OnboardingStep.OPTIONAL_SETUP -> OnboardingStep.OPTIONAL_SETUP
            storedStep == OnboardingStep.COMPLETE -> OnboardingStep.COMPLETE
            else -> permissions.recommendedNextStep
        }
    }

    private fun observeRepository() {
        viewModelScope.launch {
            OxamShieldRepository.serviceState.collect { serviceState ->
                _uiState.update { state ->
                    val updatedReadiness = ProtectionReadinessChecker.evaluate(
                        context = appContext,
                        permissionSnapshot = state.permissionSnapshot,
                        serviceState = serviceState,
                        protectedApps = state.protectedApps
                    )
                    state.copy(
                        serviceState = serviceState,
                        readinessReport = updatedReadiness
                    )
                }
            }
        }
    }

    private fun startTickerLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val currentState = _uiState.value
                val session = currentState.activeSession
                if (session.isActiveOrOngoing) {
                    val reconciled = withContext(Dispatchers.IO) {
                        ProtectionSessionManager.reconcileFromStore(
                            context = appContext,
                            store = store,
                            syncForegroundService = false
                        )
                    }
                    val remaining = ProtectionSessionManager.computeRemainingSeconds(reconciled)
                    val refreshedApps = if (reconciled.sessionStatus != session.sessionStatus) {
                        withContext(Dispatchers.IO) { store.readProtectedApps() }
                    } else {
                        currentState.protectedApps
                    }
                    val history = if (reconciled.sessionStatus == SessionLifecycleState.COMPLETED) {
                        withContext(Dispatchers.IO) { store.readSessionHistory() }
                    } else {
                        currentState.sessionHistory
                    }
                    val completedBanner = if (reconciled.sessionStatus == SessionLifecycleState.COMPLETED) {
                        history.firstOrNull { it.sessionId == reconciled.sessionId }
                    } else {
                        currentState.completedSessionBanner
                    }
                    val cooldownRemaining = reconciled.cooldownUntilMillis?.let {
                        ((it - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                    } ?: 0L

                    _uiState.update { state ->
                        val readiness = if (reconciled.sessionStatus != session.sessionStatus) {
                            ProtectionReadinessChecker.evaluate(
                                context = appContext,
                                permissionSnapshot = state.permissionSnapshot,
                                serviceState = OxamShieldRepository.serviceState.value,
                                protectedApps = refreshedApps
                            )
                        } else {
                            state.readinessReport
                        }
                        state.copy(
                            activeSession = reconciled,
                            protectionRemainingSeconds = remaining,
                            recoveryCooldownRemainingSeconds = cooldownRemaining,
                            protectedApps = refreshedApps,
                            sessionHistory = history,
                            activityMetrics = computeActivityMetrics(history, refreshedApps.count { it.selectedStatus }),
                            completedSessionBanner = completedBanner,
                            readinessReport = readiness
                        )
                    }
                }
            }
        }
    }

    fun refreshPermissions() {
        _uiState.update { it.copy(isVerifyingPermissions = true) }
        val snapshot = SmartPermissionManager.inspect(appContext, store)
        val refreshedApps = store.readProtectedApps().map { app ->
            val installed = InstalledAppDiscoveryManager.isPackageInstalledAndLaunchable(appContext, app.packageName)
            app.copy(
                isInstalledOnDevice = installed,
                protectionStatus = if (!installed) AppProtectionStatus.UNAVAILABLE else app.protectionStatus
            )
        }
        store.saveProtectedApps(refreshedApps)
        val session = ProtectionSessionManager.reconcileFromStore(
            context = appContext,
            store = store,
            syncForegroundService = false
        )
        val remaining = ProtectionSessionManager.computeRemainingSeconds(session)
        val serviceState = OxamShieldRepository.serviceState.value
        val readiness = ProtectionReadinessChecker.evaluate(
            context = appContext,
            permissionSnapshot = snapshot,
            serviceState = serviceState,
            protectedApps = refreshedApps
        )

        val currentStep = _uiState.value.onboardingStep
        val nextStep = advanceStepAfterVerification(currentStep, snapshot)
        store.saveOnboardingStep(nextStep)

        _uiState.update { state ->
            state.copy(
                permissionSnapshot = snapshot,
                hasRevokedPermissions = snapshot.hasRevokedPermissions,
                revokedPermissionTitles = snapshot.revokedRequiredPermissions.map { it.id.title },
                serviceState = serviceState,
                protectedApps = refreshedApps,
                activeSession = session,
                protectionRemainingSeconds = remaining,
                onboardingStep = nextStep,
                readinessReport = readiness,
                isVerifyingPermissions = false,
                diagnosticEvents = CrashDiagnosticsManager.readEvents(appContext)
            )
        }
    }

    private fun advanceStepAfterVerification(
        current: OnboardingStep,
        snapshot: PermissionSnapshot
    ): OnboardingStep {
        val accGranted = snapshot.statusOf(PermissionId.ACCESSIBILITY).isGranted
        val usageGranted = snapshot.statusOf(PermissionId.USAGE_ACCESS).isGranted

        return when (current) {
            OnboardingStep.WELCOME -> current
            OnboardingStep.CHECK_PERMISSIONS -> snapshot.recommendedNextStep
            OnboardingStep.ACCESSIBILITY, OnboardingStep.ACCESSIBILITY_RESTRICTED -> {
                when {
                    !accGranted -> current
                    !usageGranted -> OnboardingStep.USAGE_ACCESS
                    else -> OnboardingStep.OPTIONAL_SETUP
                }
            }
            OnboardingStep.USAGE_ACCESS -> {
                if (usageGranted) OnboardingStep.OPTIONAL_SETUP else current
            }
            OnboardingStep.OPTIONAL_SETUP -> OnboardingStep.OPTIONAL_SETUP
            OnboardingStep.VERIFY_ENGINE -> {
                if (!accGranted) OnboardingStep.ACCESSIBILITY else OnboardingStep.VERIFY_ENGINE
            }
            OnboardingStep.COMPLETE -> {
                if (!accGranted) OnboardingStep.ACCESSIBILITY else OnboardingStep.COMPLETE
            }
        }
    }

    fun setOnboardingStep(step: OnboardingStep) {
        store.saveOnboardingStep(step)
        _uiState.update { it.copy(onboardingStep = step) }
    }

    fun confirmRestrictedSettingsBlocked() {
        store.setRestrictedSettingsConfirmed(true)
        store.saveOnboardingStep(OnboardingStep.ACCESSIBILITY_RESTRICTED)
        refreshPermissions()
    }

    fun dismissRestrictedSettingsConfirmation() {
        store.setRestrictedSettingsConfirmed(false)
        store.saveOnboardingStep(OnboardingStep.ACCESSIBILITY)
        refreshPermissions()
    }

    fun skipOptionalOnboardingSetup() {
        setOnboardingStep(OnboardingStep.VERIFY_ENGINE)
    }

    fun completePermissionOnboarding() {
        store.savePermissionOnboardingCompleted(true)
        store.saveOnboardingStep(OnboardingStep.COMPLETE)
        _uiState.update {
            it.copy(
                isPermissionOnboardingCompleted = true,
                onboardingStep = OnboardingStep.COMPLETE
            )
        }
    }

    fun dismissSettingsNavigationNotice() {
        store.saveLastPermissionError(null)
        _uiState.update { it.copy(settingsNavigationNotice = null) }
    }

    fun updateHapticFeedbackEnabled(enabled: Boolean) {
        store.saveHapticFeedbackEnabled(enabled)
        _uiState.update { it.copy(hapticsEnabled = enabled) }
    }

    // Auth actions (Frontend placeholder for Google Sign-In, local mode supported honestly)
    fun onGoogleSignInClicked() {
        _uiState.update {
            it.copy(
                authNotice = "Google Sign-In is not connected in this local build. Use \"Continue without Account\" to enter Oxam."
            )
        }
    }

    fun dismissAuthNotice() {
        _uiState.update { it.copy(authNotice = null) }
    }

    fun continueAsGuest() {
        store.saveAuthSession(accountLabel = "Local Device Profile", isSignedIn = true, isGuestMode = true)
        _uiState.update {
            it.copy(
                accountLabel = "Local Device Profile",
                isSignedIn = true,
                isGuestMode = true,
                authNotice = null
            )
        }
    }

    fun signOut() {
        val session = _uiState.value.activeSession
        if (session.isActiveOrOngoing && session.strictModeEnabled) {
            _uiState.update {
                it.copy(statusMessage = "Cannot leave profile while Strict Mode protection is active.")
            }
            return
        }
        store.saveAuthSession(accountLabel = "Local Device Profile", isSignedIn = false, isGuestMode = false)
        _uiState.update { it.copy(isSignedIn = false, isGuestMode = false) }
    }

    // Timer configuration
    fun selectPresetDuration(minutes: Int) {
        if (_uiState.value.activeSession.isActiveOrOngoing) return
        store.saveDurationConfig(
            selectedMinutes = minutes,
            isCustomDuration = false,
            customHours = minutes / 60,
            customMinutes = minutes % 60
        )
        _uiState.update {
            it.copy(
                durationConfig = it.durationConfig.copy(
                    selectedMinutes = minutes,
                    isCustomDuration = false,
                    customValidationError = null
                ),
                protectionTotalSeconds = minutes * 60L
            )
        }
    }

    fun applyCustomDuration(hoursRaw: String, minutesRaw: String): Boolean {
        if (_uiState.value.activeSession.isActiveOrOngoing) return false
        val validation = validateCustomDuration(hoursRaw, minutesRaw)
        if (!validation.isValid) {
            _uiState.update {
                it.copy(
                    durationConfig = it.durationConfig.copy(
                        customValidationError = validation.errorMessage
                    )
                )
            }
            return false
        }
        val total = validation.totalMinutes
        val hrs = total / 60
        val mins = total % 60
        store.saveDurationConfig(
            selectedMinutes = total,
            isCustomDuration = true,
            customHours = hrs,
            customMinutes = mins
        )
        _uiState.update {
            it.copy(
                durationConfig = it.durationConfig.copy(
                    selectedMinutes = total,
                    isCustomDuration = true,
                    customHours = hrs,
                    customMinutes = mins,
                    customValidationError = null
                ),
                protectionTotalSeconds = total * 60L
            )
        }
        return true
    }

    fun clearCustomDurationError() {
        _uiState.update {
            it.copy(durationConfig = it.durationConfig.copy(customValidationError = null))
        }
    }

    fun toggleStrictModePreferred(enabled: Boolean) {
        if (_uiState.value.activeSession.isActiveOrOngoing && _uiState.value.activeSession.strictModeEnabled) {
            _uiState.update { it.copy(statusMessage = "Strict Mode cannot be disabled while a strict session is running.") }
            return
        }
        store.saveStrictModePreferred(enabled)
        _uiState.update { it.copy(strictModePreferred = enabled) }
    }

    fun saveSelectedClockStyle(style: ClockStyleId) {
        store.saveSelectedClockStyle(style)
        _uiState.update {
            it.copy(
                selectedClockStyle = style,
                statusMessage = "${style.displayName} saved as your clock."
            )
        }
    }

    // Activation & stop
    fun activateProtection() {
        val state = _uiState.value
        _uiState.update {
            it.copy(
                activeSession = it.activeSession.copy(sessionStatus = SessionLifecycleState.PREPARING),
                activationFailureMessage = null,
                activationRemediation = null,
                activationNeedsAccessibility = false,
                activationNeedsRestrictedSettings = false
            )
        }

        val result = ProtectionSessionManager.activateSession(
            context = appContext,
            store = store,
            durationMinutes = state.durationConfig.selectedMinutes,
            apps = state.protectedApps,
            strictModeEnabled = state.strictModePreferred
        )

        when (result) {
            is ActivationResult.Activated -> {
                val updatedApps = store.readProtectedApps()
                val svcState = OxamShieldRepository.serviceState.value
                _uiState.update {
                    it.copy(
                        activeSession = result.session,
                        protectionRemainingSeconds = ProtectionSessionManager.computeRemainingSeconds(result.session),
                        protectionTotalSeconds = result.session.durationMinutes * 60L,
                        protectedApps = updatedApps,
                        serviceState = svcState,
                        completedSessionBanner = null,
                        statusMessage = "Protection active for ${result.session.durationMinutes} min.",
                        readinessReport = ProtectionReadinessChecker.evaluate(
                            appContext,
                            it.permissionSnapshot,
                            svcState,
                            updatedApps
                        )
                    )
                }
            }
            is ActivationResult.Failed -> {
                val restoredSession = store.readProtectionSession()
                val refreshedSnapshot = SmartPermissionManager.inspect(appContext, store)
                val svcState = OxamShieldRepository.serviceState.value
                _uiState.update {
                    it.copy(
                        activeSession = restoredSession,
                        activationFailureMessage = result.reason,
                        activationRemediation = result.remediation,
                        activationNeedsAccessibility = result.requiresAccessibility,
                        activationNeedsRestrictedSettings = result.requiresRestrictedSettings,
                        permissionSnapshot = refreshedSnapshot,
                        serviceState = svcState,
                        readinessReport = ProtectionReadinessChecker.evaluate(
                            appContext,
                            refreshedSnapshot,
                            svcState,
                            it.protectedApps
                        )
                    )
                }
            }
        }
    }

    fun stopProtection() {
        val state = _uiState.value
        val session = state.activeSession
        if (!session.isActiveOrOngoing) return

        if (session.strictModeEnabled && session.sessionStatus != SessionLifecycleState.DEGRADED) {
            _uiState.update {
                it.copy(
                    selectedRecoveryOption = RecoveryOption.WAIT_COOLDOWN,
                    recoveryChallengePrompt = RecoveryManager.COMMITMENT_PHRASE,
                    lastRecoveryResult = null
                )
            }
            return
        }

        val cancelled = ProtectionSessionManager.cancelSession(appContext, store)
        val refreshedApps = store.readProtectedApps()
        val history = store.readSessionHistory()
        val svcState = OxamShieldRepository.serviceState.value
        _uiState.update {
            it.copy(
                activeSession = cancelled,
                protectionRemainingSeconds = 0L,
                protectedApps = refreshedApps,
                sessionHistory = history,
                activityMetrics = computeActivityMetrics(history, refreshedApps.count { app -> app.selectedStatus }),
                serviceState = svcState,
                statusMessage = "Protection session ended.",
                readinessReport = ProtectionReadinessChecker.evaluate(
                    appContext,
                    it.permissionSnapshot,
                    svcState,
                    refreshedApps
                )
            )
        }
    }

    fun dismissActivationFailure() {
        _uiState.update {
            it.copy(
                activationFailureMessage = null,
                activationRemediation = null,
                activationNeedsAccessibility = false,
                activationNeedsRestrictedSettings = false
            )
        }
    }

    fun dismissCompletedBanner() {
        _uiState.update { it.copy(completedSessionBanner = null) }
    }

    // My Apps & Discovery
    fun updateMyAppsSearchQuery(query: String) {
        _uiState.update { it.copy(myAppsSearchQuery = query) }
    }

    fun loadInstalledApps() {
        _uiState.update {
            it.copy(
                appDiscoveryState = AppDiscoveryState.LOADING,
                appDiscoveryError = null,
                selectedDiscoveryPackages = emptySet()
            )
        }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val existing = _uiState.value.protectedApps.map { it.packageName }.toSet()
                    InstalledAppDiscoveryManager.discoverLaunchableApps(appContext, existing)
                }
            }
            result.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        installedApps = list,
                        appDiscoveryState = if (list.isEmpty()) AppDiscoveryState.EMPTY else AppDiscoveryState.READY
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        installedApps = emptyList(),
                        appDiscoveryState = AppDiscoveryState.ERROR,
                        appDiscoveryError = err.message ?: "Unable to query installed applications."
                    )
                }
            }
        }
    }

    fun toggleDiscoveryPackage(packageName: String) {
        _uiState.update { state ->
            val candidate = state.installedApps.find { it.packageName == packageName }
            if (candidate == null || candidate.alreadyAdded || !candidate.isSelectable) {
                return@update state
            }
            val updated = if (packageName in state.selectedDiscoveryPackages) {
                state.selectedDiscoveryPackages - packageName
            } else {
                state.selectedDiscoveryPackages + packageName
            }
            state.copy(selectedDiscoveryPackages = updated)
        }
    }

    fun clearDiscoverySelection() {
        _uiState.update { it.copy(selectedDiscoveryPackages = emptySet()) }
    }

    fun confirmAddSelectedApps(): Boolean {
        val state = _uiState.value
        val selectedPkgs = state.selectedDiscoveryPackages
        if (selectedPkgs.isEmpty()) return false

        val existingPkgs = state.protectedApps.map { it.packageName }.toSet()
        val now = System.currentTimeMillis()
        val newApps = ArrayList<ProtectedApp>()

        for (pkg in selectedPkgs) {
            if (pkg in existingPkgs) continue
            val metadata = InstalledAppDiscoveryManager.resolveAppMetadata(appContext, pkg) ?: continue
            val isSessionActive = state.activeSession.sessionStatus == SessionLifecycleState.ACTIVE
            newApps.add(
                ProtectedApp(
                    packageName = pkg,
                    appName = metadata.first,
                    category = metadata.second,
                    addedAt = now,
                    selectedStatus = true,
                    protectionStatus = if (isSessionActive) AppProtectionStatus.PENDING_SYNC else AppProtectionStatus.PAUSED,
                    isFullAppBlocked = state.defaultFullBlockPreferred,
                    isShortFormBlockingEnabled = true,
                    isInstalledOnDevice = true
                )
            )
        }

        if (newApps.isEmpty()) {
            _uiState.update {
                it.copy(statusMessage = "Selected applications are already added or no longer available.")
            }
            return false
        }

        val combined = state.protectedApps + newApps
        val finalApps = synchronizeAndVerifyAppsIfActive(combined)
        store.saveProtectedApps(finalApps)
        val svcState = OxamShieldRepository.serviceState.value

        _uiState.update { s ->
            val addedSet = finalApps.map { it.packageName }.toSet()
            s.copy(
                protectedApps = finalApps,
                selectedDiscoveryPackages = emptySet(),
                installedApps = s.installedApps.map { cand ->
                    if (cand.packageName in addedSet) cand.copy(alreadyAdded = true) else cand
                },
                activityMetrics = computeActivityMetrics(s.sessionHistory, finalApps.count { it.selectedStatus }),
                serviceState = svcState,
                readinessReport = ProtectionReadinessChecker.evaluate(
                    appContext,
                    s.permissionSnapshot,
                    svcState,
                    finalApps
                ),
                statusMessage = "Added ${newApps.size} application${if (newApps.size == 1) "" else "s"} to My Apps."
            )
        }
        return true
    }

    fun toggleAppSelected(packageName: String) {
        val state = _uiState.value
        if (state.activeSession.isActiveOrOngoing && state.activeSession.strictModeEnabled) {
            _uiState.update {
                it.copy(statusMessage = "Strict Mode is active. App selection is locked until the session ends.")
            }
            return
        }
        val updated = state.protectedApps.map { app ->
            if (app.packageName == packageName) {
                app.copy(selectedStatus = !app.selectedStatus)
            } else {
                app
            }
        }
        val synced = synchronizeAndVerifyAppsIfActive(updated)
        store.saveProtectedApps(synced)
        val svcState = OxamShieldRepository.serviceState.value
        _uiState.update {
            it.copy(
                protectedApps = synced,
                activityMetrics = computeActivityMetrics(it.sessionHistory, synced.count { app -> app.selectedStatus }),
                serviceState = svcState,
                readinessReport = ProtectionReadinessChecker.evaluate(
                    appContext,
                    it.permissionSnapshot,
                    svcState,
                    synced
                )
            )
        }
    }

    fun removeProtectedApp(packageName: String) {
        val state = _uiState.value
        if (state.activeSession.isActiveOrOngoing) {
            _uiState.update {
                it.copy(statusMessage = "Applications cannot be removed during an active protection session.")
            }
            return
        }
        val updated = state.protectedApps.filterNot { it.packageName == packageName }
        store.saveProtectedApps(updated)
        OxamShieldRepository.synchronizeAppsAndSession(
            apps = updated,
            sessionStatus = state.activeSession.sessionStatus,
            strictModeEnabled = false,
            targetEndTimeMillis = null
        )
        val svcState = OxamShieldRepository.serviceState.value
        _uiState.update {
            it.copy(
                protectedApps = updated,
                activityMetrics = computeActivityMetrics(it.sessionHistory, updated.count { app -> app.selectedStatus }),
                readinessReport = ProtectionReadinessChecker.evaluate(
                    appContext,
                    it.permissionSnapshot,
                    svcState,
                    updated
                ),
                statusMessage = "Removed app from My Apps."
            )
        }
    }

    private fun synchronizeAndVerifyAppsIfActive(apps: List<ProtectedApp>): List<ProtectedApp> {
        val session = _uiState.value.activeSession
        if (!session.isActiveOrOngoing) {
            OxamShieldRepository.synchronizeAppsAndSession(
                apps = apps,
                sessionStatus = session.sessionStatus,
                strictModeEnabled = session.strictModeEnabled,
                targetEndTimeMillis = session.targetEndTime
            )
            return apps.map { app ->
                app.copy(
                    protectionStatus = if (!app.isInstalledOnDevice) AppProtectionStatus.UNAVAILABLE else AppProtectionStatus.PAUSED
                )
            }
        }

        val selectedPkgs = apps.filter { it.selectedStatus && it.isInstalledOnDevice }.map { it.packageName }.toSet()
        OxamShieldRepository.synchronizeAppsAndSession(
            apps = apps,
            sessionStatus = session.sessionStatus,
            strictModeEnabled = session.strictModeEnabled,
            targetEndTimeMillis = session.targetEndTime
        )
        val (verified, _) = OxamShieldRepository.verifyOperational(appContext, selectedPkgs)
        return apps.map { app ->
            when {
                !app.isInstalledOnDevice -> app.copy(protectionStatus = AppProtectionStatus.UNAVAILABLE)
                !app.selectedStatus -> app.copy(protectionStatus = AppProtectionStatus.PAUSED)
                verified -> app.copy(protectionStatus = AppProtectionStatus.ACTIVE_PROTECTED)
                else -> app.copy(protectionStatus = AppProtectionStatus.DEGRADED)
            }
        }
    }

    // Activity history
    fun refreshActivityHistory() {
        _uiState.update { it.copy(activityLoadState = ActivityLoadState.LOADING, activityError = null) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { store.readSessionHistory() }
            }
            result.onSuccess { history ->
                _uiState.update {
                    it.copy(
                        sessionHistory = history,
                        activityMetrics = computeActivityMetrics(history, it.selectedAppsCount),
                        activityLoadState = ActivityLoadState.READY
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        activityLoadState = ActivityLoadState.ERROR,
                        activityError = err.message ?: "Failed to load session history."
                    )
                }
            }
        }
    }

    // Settings preferences & diagnostics
    fun updateNotificationPreferences(sessionEnabled: Boolean, statusEnabled: Boolean) {
        store.saveNotificationPreferences(sessionEnabled, statusEnabled)
        _uiState.update {
            it.copy(
                sessionNotificationsEnabled = sessionEnabled,
                statusNotificationsEnabled = statusEnabled
            )
        }
    }

    fun updateDefaultFullBlockPreferred(fullBlock: Boolean) {
        store.saveDefaultFullBlockPreferred(fullBlock)
        val state = _uiState.value
        val updatedApps = if (!state.activeSession.isActiveOrOngoing) {
            state.protectedApps.map { it.copy(isFullAppBlocked = fullBlock) }
        } else {
            state.protectedApps
        }
        store.saveProtectedApps(updatedApps)
        OxamShieldRepository.synchronizeAppsAndSession(
            apps = updatedApps,
            sessionStatus = state.activeSession.sessionStatus,
            strictModeEnabled = state.activeSession.strictModeEnabled,
            targetEndTimeMillis = state.activeSession.targetEndTime
        )
        _uiState.update {
            it.copy(
                defaultFullBlockPreferred = fullBlock,
                protectedApps = updatedApps
            )
        }
    }

    fun runDiagnostics() {
        refreshPermissions()
        val state = _uiState.value
        val selectedPkgs = state.protectedApps.filter { it.selectedStatus }.map { it.packageName }.toSet()
        val (operational, reason) = OxamShieldRepository.verifyOperational(appContext, selectedPkgs)
        val summary = if (operational) {
            "Diagnostics passed: Accessibility connected, permissions verified."
        } else {
            "Diagnostics check: ${reason ?: "Required permissions missing."}"
        }
        _uiState.update {
            it.copy(
                serviceState = OxamShieldRepository.serviceState.value,
                diagnosticEvents = CrashDiagnosticsManager.readEvents(appContext),
                compatibilitySummary = CrashDiagnosticsManager.buildCompatibilitySummary(appContext),
                statusMessage = summary
            )
        }
    }

    fun clearDiagnostics() {
        CrashDiagnosticsManager.clearEvents(appContext)
        _uiState.update {
            it.copy(
                diagnosticEvents = emptyList(),
                statusMessage = "Local diagnostic logs cleared."
            )
        }
    }

    fun exportDiagnosticReportText(): String {
        return CrashDiagnosticsManager.formatReportText(appContext)
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    // Recovery flows
    fun selectRecoveryOption(option: RecoveryOption?) {
        _uiState.update {
            it.copy(
                selectedRecoveryOption = option,
                recoveryChallengePrompt = RecoveryManager.COMMITMENT_PHRASE,
                lastRecoveryResult = null
            )
        }
    }

    fun openRecoveryFromSettings() {
        if (!_uiState.value.activeSession.isActiveOrOngoing) {
            _uiState.update { it.copy(statusMessage = "No active protection session to recover.") }
            return
        }
        selectRecoveryOption(RecoveryOption.WAIT_COOLDOWN)
    }

    fun startRecoveryCooldown() {
        val result = RecoveryManager.startCooldown(appContext, store)
        val session = store.readProtectionSession()
        _uiState.update {
            it.copy(
                activeSession = session,
                recoveryCooldownRemainingSeconds = RecoveryManager.DEFAULT_COOLDOWN_SECONDS,
                lastRecoveryResult = result
            )
        }
    }

    fun completeRecoveryCooldown() {
        val result = RecoveryManager.completeCooldownIfElapsed(appContext, store)
        handleRecoveryResult(result)
    }

    fun submitRecoveryChallenge(input: String) {
        val result = RecoveryManager.verifyTypedCommitment(appContext, store, input)
        handleRecoveryResult(result)
    }

    fun submitEmergencyCode(input: String) {
        val result = RecoveryManager.verifyEmergencyCode(appContext, store, input)
        handleRecoveryResult(result)
    }

    private fun handleRecoveryResult(result: RecoveryResult) {
        val session = store.readProtectionSession()
        val unlocked = result is RecoveryResult.Unlocked
        val refreshedApps = store.readProtectedApps()
        val history = if (unlocked) store.readSessionHistory() else _uiState.value.sessionHistory

        _uiState.update { state ->
            state.copy(
                activeSession = session,
                protectionRemainingSeconds = if (unlocked) 0L else state.protectionRemainingSeconds,
                protectedApps = refreshedApps,
                sessionHistory = history,
                activityMetrics = computeActivityMetrics(history, refreshedApps.count { it.selectedStatus }),
                selectedRecoveryOption = if (unlocked) null else state.selectedRecoveryOption,
                lastRecoveryResult = result,
                statusMessage = if (unlocked) result.reason else state.statusMessage
            )
        }
    }

    // Safe System Settings Launchers (track REQUESTED before leaving app; report fallback/errors cleanly)
    fun openAccessibilitySettings() {
        store.recordAccessibilitySettingsOpened()
        store.markPermissionRequested(PermissionId.ACCESSIBILITY)
        val result = OxamPermissionChecker.openAccessibilitySettingsWithResult(appContext)
        handleSettingsLaunch(result, "Accessibility Settings", trackPermissionError = true)
    }

    fun openRestrictedSettings() {
        store.setRestrictedSettingsConfirmed(true)
        store.markPermissionRequested(PermissionId.ACCESSIBILITY)
        val result = OxamPermissionChecker.openAppDetailsForRestrictedSettingsWithResult(appContext)
        handleSettingsLaunch(result, "App Info", trackPermissionError = true)
    }

    fun openUsageAccessSettings() {
        store.markPermissionRequested(PermissionId.USAGE_ACCESS)
        handleSettingsLaunch(
            OxamPermissionChecker.openUsageAccessSettingsWithResult(appContext),
            "Usage Access Settings"
        )
    }

    fun openOverlaySettings() {
        store.markPermissionRequested(PermissionId.OVERLAY)
        OxamPermissionChecker.openOverlaySettings(appContext)
    }

    fun openBatteryOptimizationSettings() {
        store.markPermissionRequested(PermissionId.BATTERY_OPTIMIZATION)
        handleSettingsLaunch(
            OxamPermissionChecker.openBatteryOptimizationSettingsWithResult(appContext),
            "Battery Settings"
        )
    }

    fun markNotificationsRequested() {
        store.markPermissionRequested(PermissionId.NOTIFICATIONS)
    }

    fun openNotificationSettings() {
        store.markPermissionRequested(PermissionId.NOTIFICATIONS)
        handleSettingsLaunch(
            OxamPermissionChecker.openNotificationSettingsWithResult(appContext),
            "Notification Settings"
        )
    }

    fun openOemBackgroundSettings() {
        handleSettingsLaunch(
            OxamPermissionChecker.openOemBackgroundSettingsWithResult(appContext),
            "Background Power Settings"
        )
    }

    private fun handleSettingsLaunch(
        result: SettingsLaunchResult,
        targetLabel: String,
        trackPermissionError: Boolean = false
    ) {
        val notice = when {
            !result.launched -> result.errorReason
                ?: "Couldn't open $targetLabel directly. Open Android Settings manually and search for Oxam."
            result.usedFallback -> "Opened ${result.resolvedDescription ?: "Settings"} — follow the steps shown to locate Oxam."
            else -> null
        }
        if (trackPermissionError) {
            store.saveLastPermissionError(if (!result.launched) notice else null)
        }
        val refreshedSnapshot = if (trackPermissionError && !result.launched) {
            SmartPermissionManager.inspect(appContext, store)
        } else {
            _uiState.value.permissionSnapshot
        }
        _uiState.update {
            it.copy(
                permissionSnapshot = refreshedSnapshot,
                settingsNavigationNotice = notice,
                diagnosticEvents = CrashDiagnosticsManager.readEvents(appContext)
            )
        }
    }

    fun buildDeviceAdminIntent(): Intent {
        store.markPermissionRequested(PermissionId.DEVICE_ADMIN)
        return OxamDevicePolicyHelper.buildAddDeviceAdminIntent(appContext)
    }

    fun getUninstallProtectionNotice(): String {
        return OxamDevicePolicyHelper.getUninstallLimitationNotice(appContext)
    }
}
