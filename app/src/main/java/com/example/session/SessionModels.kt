package com.example.session

enum class SessionLifecycleState(val label: String) {
    IDLE("Idle"),
    PREPARING("Preparing"),
    ACTIVE("Active"),
    DEGRADED("Degraded"),
    RECOVERING("Recovering"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    val isOngoing: Boolean
        get() = this == PREPARING || this == ACTIVE || this == DEGRADED || this == RECOVERING
}

enum class RecoveryOption(val label: String, val description: String) {
    WAIT_COOLDOWN("Mindful Cooldown", "Wait out a mandatory 45-second cooldown before ending protection."),
    TYPED_COMMITMENT("Commitment Phrase", "Type an intentional commitment phrase to end this session early."),
    EMERGENCY_CODE("Emergency Unlock", "Enter your emergency unlock code for immediate recovery.")
}

data class ProtectionSession(
    val sessionId: String = "",
    val startTime: Long? = null,
    val targetEndTime: Long? = null,
    val actualEndTime: Long? = null,
    val durationMinutes: Int = 30,
    val selectedPackages: Set<String> = emptySet(),
    val sessionStatus: SessionLifecycleState = SessionLifecycleState.IDLE,
    val strictModeEnabled: Boolean = false,
    val startElapsedRealtimeMillis: Long? = null,
    val cooldownUntilMillis: Long? = null,
    val lastReconciledAtMillis: Long = 0L,
    val startedBeforeReboot: Boolean = false,
    val failureReason: String? = null
) {
    val isActiveOrOngoing: Boolean
        get() = sessionStatus.isOngoing
}

sealed class ActivationResult {
    data class Activated(val session: ProtectionSession) : ActivationResult()
    data class Failed(
        val reason: String,
        val remediation: String,
        val requiresAccessibility: Boolean = false,
        val requiresAppSelection: Boolean = false,
        val requiresRestrictedSettings: Boolean = false
    ) : ActivationResult()
}

sealed class RecoveryResult {
    data class CooldownStarted(val untilMillis: Long) : RecoveryResult()
    data class Unlocked(val reason: String) : RecoveryResult()
    data class Rejected(val reason: String) : RecoveryResult()
}
