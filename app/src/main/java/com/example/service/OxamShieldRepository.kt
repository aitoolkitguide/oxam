package com.example.service

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.model.ProtectedApp
import com.example.model.ProtectionServiceState
import com.example.model.ServiceStatus
import com.example.session.SessionLifecycleState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

enum class DeviceManagementMode(val label: String) {
    DEVICE_OWNER("Device Owner (Managed Hardening)"),
    STANDARD_DEVICE_ADMIN("Device Admin (Settings Guard)"),
    NOT_ACTIVATED("Not Activated")
}

data class ShieldEngineConfig(
    val sessionStatus: SessionLifecycleState = SessionLifecycleState.IDLE,
    val strictModeEnabled: Boolean = false,
    val selectedPackages: Set<String> = emptySet(),
    val fullBlockedPackages: Set<String> = emptySet(),
    val shortFormBlockedPackages: Set<String> = emptySet(),
    val targetEndTimeMillis: Long? = null,
    val configRevision: Long = 0L
) {
    val isBlockingEnforced: Boolean
        get() = sessionStatus == SessionLifecycleState.ACTIVE || sessionStatus == SessionLifecycleState.RECOVERING
}

data class BlockedAttemptRecord(
    val id: String,
    val packageName: String,
    val appName: String,
    val surfaceLabel: String,
    val timestampMillis: Long,
    val wasStrictModeBlock: Boolean
)

data class ShieldTelemetryState(
    val isServiceConnected: Boolean = false,
    val lastHeartbeatMillis: Long = 0L,
    val isDeviceAdminActive: Boolean = false,
    val lastBootRestoredAtMillis: Long = 0L,
    val totalBlockedAttempts: Int = 0,
    val recentAttempts: List<BlockedAttemptRecord> = emptyList(),
    val lastNotice: String? = null
)

object OxamShieldRepository {

    private val revisionCounter = AtomicLong(0L)
    private val appNamesByPackage = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val _config = MutableStateFlow(ShieldEngineConfig())
    val config: StateFlow<ShieldEngineConfig> = _config.asStateFlow()

    private val _serviceState = MutableStateFlow(ProtectionServiceState())
    val serviceState: StateFlow<ProtectionServiceState> = _serviceState.asStateFlow()

    private val _telemetry = MutableStateFlow(ShieldTelemetryState())
    val telemetry: StateFlow<ShieldTelemetryState> = _telemetry.asStateFlow()

    fun resolveAppName(packageName: String): String {
        val cached = appNamesByPackage[packageName]
        if (!cached.isNullOrBlank()) return cached
        return packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    fun synchronizeAppsAndSession(
        apps: List<ProtectedApp>,
        sessionStatus: SessionLifecycleState,
        strictModeEnabled: Boolean,
        targetEndTimeMillis: Long?
    ): Long {
        apps.forEach { app ->
            if (app.packageName.isNotBlank() && app.appName.isNotBlank()) {
                appNamesByPackage[app.packageName] = app.appName
            }
        }
        val selected = apps.filter { it.selectedStatus && it.isInstalledOnDevice }
        val selectedPkgs = selected.map { it.packageName }.toSet()
        val fullPkgs = selected.filter { it.isFullAppBlocked }.map { it.packageName }.toSet()
        val shortPkgs = selected.filter { !it.isFullAppBlocked && it.isShortFormBlockingEnabled }
            .map { it.packageName }
            .toSet()

        val revision = revisionCounter.incrementAndGet()
        _config.value = ShieldEngineConfig(
            sessionStatus = sessionStatus,
            strictModeEnabled = strictModeEnabled,
            selectedPackages = selectedPkgs,
            fullBlockedPackages = fullPkgs,
            shortFormBlockedPackages = shortPkgs,
            targetEndTimeMillis = targetEndTimeMillis,
            configRevision = revision
        )

        val now = System.currentTimeMillis()
        _serviceState.update { state ->
            val connected = state.serviceStatus == ServiceStatus.CONNECTED || _telemetry.value.isServiceConnected
            state.copy(
                synchronizedPackages = if (connected) selectedPkgs else emptySet(),
                syncVersion = revision,
                lastVerifiedAt = now
            )
        }
        return revision
    }

    fun verifyOperational(
        context: Context,
        expectedPackages: Set<String>
    ): Pair<Boolean, String?> {
        val accessibilityEnabled = OxamPermissionChecker.isAccessibilityEnabled(context)
        if (!accessibilityEnabled) {
            markServiceDisconnected("Accessibility permission is not enabled in Android Settings.")
            return false to "Accessibility Service is not enabled."
        }
        val connected = _telemetry.value.isServiceConnected
        if (!connected) {
            _serviceState.update {
                it.copy(
                    serviceStatus = ServiceStatus.DISCONNECTED,
                    lastVerifiedAt = System.currentTimeMillis(),
                    lastFailureReason = "Oxam Accessibility Service is enabled but not bound by Android yet."
                )
            }
            return false to "Oxam Accessibility Service is not running yet. Toggle it off and on in Accessibility Settings if needed."
        }
        val configPkgs = _config.value.selectedPackages
        if (!configPkgs.containsAll(expectedPackages)) {
            return false to "Selected applications are not yet synchronized with the blocking engine."
        }
        val now = System.currentTimeMillis()
        _serviceState.update {
            it.copy(
                serviceStatus = ServiceStatus.CONNECTED,
                lastVerifiedAt = now,
                lastFailureReason = null,
                synchronizedPackages = configPkgs
            )
        }
        return true to null
    }

    fun setServiceConnected(connected: Boolean, failureReason: String? = null) {
        val now = System.currentTimeMillis()
        _telemetry.update {
            it.copy(
                isServiceConnected = connected,
                lastHeartbeatMillis = if (connected) now else it.lastHeartbeatMillis
            )
        }
        _serviceState.update { state ->
            state.copy(
                serviceStatus = if (connected) ServiceStatus.CONNECTED else ServiceStatus.DISCONNECTED,
                lastConnectedAt = if (connected) now else state.lastConnectedAt,
                lastVerifiedAt = now,
                lastFailureReason = if (connected) null else (failureReason ?: "Accessibility service disconnected"),
                synchronizedPackages = if (connected) _config.value.selectedPackages else emptySet()
            )
        }
    }

    fun markServiceDisconnected(reason: String) {
        setServiceConnected(false, reason)
    }

    fun markServiceDegraded(reason: String) {
        val now = System.currentTimeMillis()
        _serviceState.update {
            it.copy(
                serviceStatus = ServiceStatus.DEGRADED,
                lastVerifiedAt = now,
                lastFailureReason = reason
            )
        }
    }

    fun recordServiceHeartbeat() {
        val now = System.currentTimeMillis()
        _telemetry.update {
            it.copy(
                isServiceConnected = true,
                lastHeartbeatMillis = now
            )
        }
        _serviceState.update { state ->
            state.copy(
                serviceStatus = ServiceStatus.CONNECTED,
                lastConnectedAt = if (state.lastConnectedAt == 0L) now else state.lastConnectedAt,
                lastVerifiedAt = now,
                lastFailureReason = null,
                synchronizedPackages = _config.value.selectedPackages
            )
        }
    }

    fun setDeviceAdminActive(active: Boolean) {
        _telemetry.update { it.copy(isDeviceAdminActive = active) }
    }

    fun setLastBootRestored(timestampMillis: Long) {
        _telemetry.update { it.copy(lastBootRestoredAtMillis = timestampMillis) }
    }

    fun recordBlockedAttempt(
        packageName: String,
        appName: String,
        surfaceLabel: String,
        wasStrictModeBlock: Boolean
    ) {
        val now = System.currentTimeMillis()
        val record = BlockedAttemptRecord(
            id = "${packageName}_$now",
            packageName = packageName,
            appName = appName,
            surfaceLabel = surfaceLabel,
            timestampMillis = now,
            wasStrictModeBlock = wasStrictModeBlock
        )
        _telemetry.update { current ->
            current.copy(
                totalBlockedAttempts = current.totalBlockedAttempts + 1,
                recentAttempts = (listOf(record) + current.recentAttempts).take(30),
                lastNotice = "Blocked $appName ($surfaceLabel)"
            )
        }
    }

    fun recordAntiBypassIntercept(reason: String) {
        _telemetry.update { current ->
            current.copy(lastNotice = reason)
        }
    }
}

object OxamDevicePolicyHelper {

    fun getAdminComponent(context: Context): ComponentName {
        return ComponentName(context, OxamDeviceAdminReceiver::class.java)
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
        return runCatching { dpm.isAdminActive(getAdminComponent(context)) }.getOrDefault(false)
    }

    fun isDeviceOwner(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
        return runCatching { dpm.isDeviceOwnerApp(context.packageName) }.getOrDefault(false)
    }

    fun getManagementMode(context: Context): DeviceManagementMode {
        return when {
            isDeviceOwner(context) -> DeviceManagementMode.DEVICE_OWNER
            isDeviceAdminActive(context) -> DeviceManagementMode.STANDARD_DEVICE_ADMIN
            else -> DeviceManagementMode.NOT_ACTIVATED
        }
    }

    fun getUninstallLimitationNotice(context: Context): String {
        return when (getManagementMode(context)) {
            DeviceManagementMode.DEVICE_OWNER ->
                "Managed Device Owner mode active."
            DeviceManagementMode.STANDARD_DEVICE_ADMIN ->
                "Optional Device Admin active: warns if disabled during Strict Mode. Standard Android apps remain removable via system settings when unlocked."
            DeviceManagementMode.NOT_ACTIVATED ->
                "Optional Device Admin not enabled. Normal consumer Android apps cannot silently block uninstallation."
        }
    }

    fun buildAddDeviceAdminIntent(context: Context): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, getAdminComponent(context))
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Optional hardening: alerts you before disabling Oxam admin while a Strict Mode focus session is active."
            )
        }
    }
}
