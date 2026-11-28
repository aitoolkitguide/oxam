package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.security.OxamSecureStore
import com.example.session.FailureReason
import com.example.session.ProtectionSessionManager
import com.example.session.ProtectionSessionState
import com.example.session.RecoveryManager

/**
 * Direct-Boot-aware receiver that safely handles [Intent.ACTION_LOCKED_BOOT_COMPLETED]
 * (using Device Protected storage only) and reconciles active protection sessions,
 * timers, and policies upon [Intent.ACTION_BOOT_COMPLETED] and [Intent.ACTION_MY_PACKAGE_REPLACED].
 */
class OxamBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val nowWall = System.currentTimeMillis()

        // During Direct Boot (before user unlocks screen), Credential-Encrypted storage
        // (EncryptedSharedPreferences) is unavailable. Record a pending restore marker in
        // Device Protected Storage and defer full reconciliation until ACTION_BOOT_COMPLETED.
        if (action == Intent.ACTION_LOCKED_BOOT_COMPLETED || !OxamSecureStore.isUserUnlocked(context)) {
            OxamSecureStore.markDirectBootPendingRestore(context, nowWall)
            return
        }

        OxamSecureStore.consumeDirectBootPendingRestore(context)

        val restored = OxamSecureStore.restoreIntoRepository(
            context = context,
            markBootRestored = true,
            nowMillis = nowWall
        )

        val reconciled = ProtectionSessionManager.reconcileFromStore(
            context = context,
            nowWallClockMs = nowWall,
            isPostReboot = action == Intent.ACTION_BOOT_COMPLETED
        )

        if (reconciled.state == ProtectionSessionState.DEGRADED ||
            reconciled.state == ProtectionSessionState.PREPARING
        ) {
            RecoveryManager.diagnoseAndRecover(
                context = context,
                reason = if (action == Intent.ACTION_BOOT_COMPLETED) {
                    FailureReason.DEVICE_REBOOTED
                } else {
                    FailureReason.APP_PROCESS_KILLED
                },
                nowWallClockMs = nowWall
            )
        }

        OxamDevicePolicyHelper.syncUninstallPolicy(
            context = context,
            blockUninstall = (restored.isStrictLockActive || reconciled.isLiveSession) &&
                !restored.temporaryUnlockActive
        )
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }
}
