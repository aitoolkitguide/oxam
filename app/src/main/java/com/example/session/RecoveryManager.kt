package com.example.session

import android.content.Context
import com.example.security.OxamSecureStore
import com.example.service.OxamNotificationHelper
import com.example.service.OxamShieldRepository

object RecoveryManager {

    const val DEFAULT_COOLDOWN_SECONDS = 45L
    const val COMMITMENT_PHRASE = "I choose intentional focus right now"
    const val EMERGENCY_CODE = "OXAM-UNLOCK"

    fun startCooldown(
        context: Context,
        store: OxamSecureStore,
        nowMillis: Long = System.currentTimeMillis()
    ): RecoveryResult {
        val current = store.readProtectionSession()
        if (!current.isActiveOrOngoing) {
            return RecoveryResult.Unlocked("No active session to unlock.")
        }
        val until = nowMillis + DEFAULT_COOLDOWN_SECONDS * 1000L
        val updated = current.copy(
            sessionStatus = SessionLifecycleState.RECOVERING,
            cooldownUntilMillis = until,
            lastReconciledAtMillis = nowMillis
        )
        store.saveProtectionSession(updated)
        if (store.readSnapshot().statusNotificationsEnabled) {
            OxamNotificationHelper.postSessionStatusNotification(
                context = context,
                notificationId = 2042,
                title = "Recovery Cooldown Started",
                body = "Wait ${DEFAULT_COOLDOWN_SECONDS}s before ending your Strict Mode focus session."
            )
        }
        return RecoveryResult.CooldownStarted(until)
    }

    fun completeCooldownIfElapsed(
        context: Context,
        store: OxamSecureStore,
        nowMillis: Long = System.currentTimeMillis()
    ): RecoveryResult {
        val current = store.readProtectionSession()
        val until = current.cooldownUntilMillis
            ?: return RecoveryResult.Rejected("Start the mindful cooldown timer first.")
        if (nowMillis < until) {
            val remaining = ((until - nowMillis) / 1000L).coerceAtLeast(1L)
            return RecoveryResult.Rejected("Cooldown active: ${remaining}s remaining.")
        }
        ProtectionSessionManager.cancelSession(context, store, nowMillis)
        return RecoveryResult.Unlocked("Cooldown complete. Focus session cancelled.")
    }

    fun verifyTypedCommitment(
        context: Context,
        store: OxamSecureStore,
        input: String
    ): RecoveryResult {
        return if (input.trim().equals(COMMITMENT_PHRASE, ignoreCase = true)) {
            ProtectionSessionManager.cancelSession(context, store)
            RecoveryResult.Unlocked("Commitment verified. Focus session cancelled.")
        } else {
            OxamShieldRepository.recordAntiBypassIntercept("Recovery phrase mismatch")
            RecoveryResult.Rejected("Type the exact commitment phrase to unlock.")
        }
    }

    fun verifyEmergencyCode(
        context: Context,
        store: OxamSecureStore,
        input: String
    ): RecoveryResult {
        return if (input.trim().equals(EMERGENCY_CODE, ignoreCase = true)) {
            ProtectionSessionManager.cancelSession(context, store)
            RecoveryResult.Unlocked("Emergency unlock confirmed.")
        } else {
            OxamShieldRepository.recordAntiBypassIntercept("Invalid emergency unlock code")
            RecoveryResult.Rejected("Enter $EMERGENCY_CODE to confirm emergency unlock.")
        }
    }
}
