package com.example.service

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.R
import com.example.StrictLockBlockActivity
import com.example.security.OxamSecureStore

/**
 * Device Policy Controller (DPC) [DeviceAdminReceiver] that prevents silent app uninstallation
 * and intercepts attempts to revoke Device Administrator privileges while Strict Lock is active.
 */
class OxamDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        OxamShieldRepository.setDeviceAdminActive(true)
        OxamDevicePolicyHelper.syncUninstallPolicy(
            context = context,
            blockUninstall = OxamShieldRepository.config.value.let {
                (it.isFocusModeActive && it.focusModeSecondsRemaining > 0) ||
                    (it.isStrictLockActive && !it.temporaryUnlockActive)
            }
        )
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val persisted = OxamSecureStore.restoreIntoRepository(context)
        val activeConfig = OxamShieldRepository.config.value
        val focusModeRunning = (persisted.hasPersistedConfig && persisted.isFocusModeActive && persisted.focusModeSecondsRemaining > 0) ||
            (activeConfig.isFocusModeActive && activeConfig.focusModeSecondsRemaining > 0)
        val strictLockRunning = focusModeRunning ||
            (persisted.hasPersistedConfig && persisted.isStrictLockActive && !persisted.temporaryUnlockActive) ||
            (activeConfig.isStrictLockActive && !activeConfig.temporaryUnlockActive)

        if (strictLockRunning) {
            OxamSecureStore.incrementAntiBypassCount(context)
            OxamShieldRepository.recordAntiBypassIntercept(
                if (focusModeRunning) {
                    "Blocked Device Admin removal during Focus Mode"
                } else {
                    "Blocked Device Admin removal during Strict Lock"
                }
            )

            val blockIntent = Intent(context, StrictLockBlockActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(StrictLockBlockActivity.EXTRA_FOCUS_MODE_LOCKED, focusModeRunning)
                putExtra(
                    StrictLockBlockActivity.EXTRA_REASON,
                    if (focusModeRunning) {
                        "Device Administrator cannot be disabled while Focus Mode timer is running."
                    } else {
                        "Device Administrator cannot be disabled while Strict Lock is active."
                    }
                )
            }
            runCatching { context.startActivity(blockIntent) }
            return context.getString(R.string.device_admin_disable_warning)
        }

        return "Disabling Oxam Anti-Uninstall Guard allows uninstallation."
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        OxamShieldRepository.setDeviceAdminActive(false)
    }
}

object OxamDevicePolicyHelper {

    fun getAdminComponent(context: Context): ComponentName =
        ComponentName(context, OxamDeviceAdminReceiver::class.java)

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return runCatching { dpm.isAdminActive(getAdminComponent(context)) }.getOrDefault(false)
    }

    fun isDeviceOwner(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return runCatching { dpm.isDeviceOwnerApp(context.packageName) }.getOrDefault(false)
    }

    fun buildAddDeviceAdminIntent(context: Context): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, getAdminComponent(context))
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                context.getString(R.string.device_admin_description)
            )
        }
    }

    /**
     * Enforces hard DPC-level uninstall blocking when provisioned as Device Owner,
     * and keeps standard Device Admin anti-uninstall status synchronized.
     */
    fun syncUninstallPolicy(context: Context, blockUninstall: Boolean): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        val admin = getAdminComponent(context)
        val adminActive = runCatching { dpm.isAdminActive(admin) }.getOrDefault(false)
        OxamShieldRepository.setDeviceAdminActive(adminActive)

        if (adminActive && isDeviceOwner(context)) {
            runCatching {
                dpm.setUninstallBlocked(admin, context.packageName, blockUninstall)
            }
            return true
        }
        return adminActive
    }
}
