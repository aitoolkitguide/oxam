package com.example.clock

import androidx.compose.runtime.Immutable
import com.example.model.OxamUiState
import com.example.model.ServiceStatus
import com.example.session.SessionLifecycleState

enum class ClockStyleId(
    val id: String,
    val number: String,
    val displayName: String,
    val description: String,
    val category: String
) {
    SIGNATURE(
        id = "signature",
        number = "01",
        displayName = "Signature",
        description = "Large luxury editorial typography with precision second accent.",
        category = "Editorial"
    ),
    MINIMAL(
        id = "minimal",
        number = "02",
        displayName = "Minimal",
        description = "Clean, understated digital countdown with calm proportions.",
        category = "Minimal"
    ),
    RADIAL(
        id = "radial",
        number = "03",
        displayName = "Radial",
        description = "Circular progress ring surrounding the active countdown.",
        category = "Dial"
    ),
    DARK_LUXE(
        id = "dark_luxe",
        number = "04",
        displayName = "Dark Luxe",
        description = "Deep piano black surface with white numerals and red accent.",
        category = "Luxe"
    ),
    FLIP_CLOCK(
        id = "flip_clock",
        number = "05",
        displayName = "Flip Clock",
        description = "Animated mechanical split-flap digits for changing units.",
        category = "Mechanical"
    ),
    ORBIT(
        id = "orbit",
        number = "06",
        displayName = "Orbit",
        description = "Multiple softly animated orbital rings around the timer core.",
        category = "Kinetic"
    ),
    CHRONOGRAPH(
        id = "chronograph",
        number = "07",
        displayName = "Chronograph",
        description = "Precision instrument bezel with 60-tick calibration ring.",
        category = "Instrument"
    ),
    DIGITAL_LED(
        id = "digital_led",
        number = "08",
        displayName = "Digital LED",
        description = "Authentic seven-segment geometric digital readout.",
        category = "Digital"
    ),
    GLASS_DIAL(
        id = "glass_dial",
        number = "09",
        displayName = "Glass Dial",
        description = "Subtle translucent circular dial with specular rim depth.",
        category = "Dial"
    ),
    CLAY_CLOCK(
        id = "clay_clock",
        number = "10",
        displayName = "Clay Clock",
        description = "Tactile 3D claymorphism timer with sculpted elevation.",
        category = "Sculpted"
    ),
    SPLIT_TIMER(
        id = "split_timer",
        number = "11",
        displayName = "Split Timer",
        description = "Hours, minutes, and seconds in elevated tactile pedestals.",
        category = "Architectural"
    ),
    GRADIENT_ARC(
        id = "gradient_arc",
        number = "12",
        displayName = "Gradient Arc",
        description = "Sweeping progress arc with smooth tonal progression.",
        category = "Dial"
    ),
    SWISS_MINIMAL(
        id = "swiss_minimal",
        number = "13",
        displayName = "Swiss Minimal",
        description = "Watch-inspired precision typography and railway index marks.",
        category = "Horology"
    ),
    PULSE(
        id = "pulse",
        number = "14",
        displayName = "Pulse",
        description = "Gentle breathing aura synchronized to active protection.",
        category = "Kinetic"
    ),
    MATRIX(
        id = "matrix",
        number = "15",
        displayName = "Matrix",
        description = "Structured dot-matrix digital grid with crisp telemetry.",
        category = "Digital"
    ),
    AURORA(
        id = "aurora",
        number = "16",
        displayName = "Aurora",
        description = "Subtle luminous motion with restrained Mavly atmosphere.",
        category = "Atmospheric"
    ),
    ANALOG(
        id = "analog",
        number = "17",
        displayName = "Analog",
        description = "Moving watch hands synchronized to actual remaining time.",
        category = "Horology"
    ),
    MONO(
        id = "mono",
        number = "18",
        displayName = "Mono",
        description = "Monospaced engineering typography with frame alignment.",
        category = "Editorial"
    ),
    ORBIT_PRO(
        id = "orbit_pro",
        number = "19",
        displayName = "Orbit Pro",
        description = "Three concentric progress rings for hours, minutes, seconds.",
        category = "Instrument"
    ),
    EXECUTIVE(
        id = "executive",
        number = "20",
        displayName = "Executive",
        description = "Refined luxury dashboard instrument with status telemetry.",
        category = "Luxe"
    );

    companion object {
        val DEFAULT: ClockStyleId = SIGNATURE

        fun fromId(rawId: String?): ClockStyleId {
            if (rawId.isNullOrBlank()) return DEFAULT
            val normalized = rawId.trim()
            return entries.firstOrNull {
                it.id.equals(normalized, ignoreCase = true) ||
                    it.name.equals(normalized, ignoreCase = true)
            } ?: DEFAULT
        }
    }
}

enum class ClockRenderMode {
    HERO,
    LIVE_PREVIEW,
    GALLERY_THUMBNAIL
}

@Immutable
data class ClockTimerState(
    val remainingSeconds: Long,
    val totalSeconds: Long,
    val sessionStartTimeMillis: Long? = null,
    val targetEndTimeMillis: Long? = null,
    val isProtectionActive: Boolean = false,
    val isDegraded: Boolean = false,
    val isPreparing: Boolean = false,
    val isStrictMode: Boolean = false,
    val statusLabel: String = "READY"
) {
    val safeTotalSeconds: Long
        get() = totalSeconds.coerceAtLeast(1L)

    val safeRemainingSeconds: Long
        get() = remainingSeconds.coerceIn(0L, safeTotalSeconds)

    /**
     * Fraction completed (0f at start -> 1f when remainingSeconds == 0).
     * When idle/OFF, returns 0f so dials appear fresh and ready.
     */
    val progressFraction: Float
        get() {
            if (!isProtectionActive && !isDegraded) return 0f
            val elapsed = (safeTotalSeconds - safeRemainingSeconds).coerceAtLeast(0L)
            return (elapsed.toFloat() / safeTotalSeconds.toFloat()).coerceIn(0f, 1f)
        }

    /**
     * Remaining fraction (1f at start -> 0f at end).
     */
    val remainingFraction: Float
        get() {
            if (!isProtectionActive && !isDegraded) return 1f
            return (safeRemainingSeconds.toFloat() / safeTotalSeconds.toFloat()).coerceIn(0f, 1f)
        }

    val hours: Long
        get() = safeRemainingSeconds / 3600L

    val minutes: Long
        get() = (safeRemainingSeconds % 3600L) / 60L

    val seconds: Long
        get() = safeRemainingSeconds % 60L

    val formattedHms: String
        get() = String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)

    val progressPercentInt: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}

fun OxamUiState.toClockTimerState(): ClockTimerState {
    val session = activeSession
    val isOngoing = session.isActiveOrOngoing
    val isDegraded = session.sessionStatus == SessionLifecycleState.DEGRADED ||
        (session.sessionStatus == SessionLifecycleState.ACTIVE && serviceState.serviceStatus != ServiceStatus.CONNECTED)
    val isActive = isOngoing && session.sessionStatus != SessionLifecycleState.PREPARING
    val totalSecs = if (isOngoing) {
        (session.durationMinutes * 60L).coerceAtLeast(60L)
    } else {
        (durationConfig.selectedMinutes * 60L).coerceAtLeast(60L)
    }
    val remainingSecs = if (isOngoing) {
        protectionRemainingSeconds.coerceIn(0L, totalSecs)
    } else {
        totalSecs
    }
    val label = when {
        session.sessionStatus == SessionLifecycleState.PREPARING -> "VERIFYING"
        isDegraded -> "DEGRADED"
        session.sessionStatus == SessionLifecycleState.RECOVERING -> "RECOVERING"
        isActive -> "ACTIVE"
        else -> "READY"
    }
    return ClockTimerState(
        remainingSeconds = remainingSecs,
        totalSeconds = totalSecs,
        sessionStartTimeMillis = session.startTime,
        targetEndTimeMillis = session.targetEndTime,
        isProtectionActive = isActive && !isDegraded,
        isDegraded = isDegraded,
        isPreparing = session.sessionStatus == SessionLifecycleState.PREPARING,
        isStrictMode = if (isOngoing) session.strictModeEnabled else strictModePreferred,
        statusLabel = label
    )
}
