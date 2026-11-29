package com.example.permission

import android.os.Build

object OemCompatibilityManager {

    fun detectOemGuidance(manufacturer: String = Build.MANUFACTURER ?: ""): OemGuidance {
        val normalized = manufacturer.trim().lowercase()
        return when {
            normalized.contains("samsung") -> OemGuidance(
                family = OemFamily.SAMSUNG,
                autostartSupported = false,
                securityAppRestrictionNote = "Exclude Oxam from Sleeping Apps under Device Care -> Battery.",
                manualSteps = listOf(
                    "Open Settings -> Battery -> Background usage limits",
                    "Add Oxam to 'Never auto sleeping apps'"
                )
            )
            normalized.contains("xiaomi") || normalized.contains("redmi") || normalized.contains("poco") -> OemGuidance(
                family = OemFamily.XIAOMI,
                autostartSupported = true,
                securityAppRestrictionNote = "MIUI/HyperOS may pause Accessibility services unless Autostart is allowed.",
                manualSteps = listOf(
                    "Open Security app -> Permissions -> Autostart -> Enable Oxam",
                    "Set Battery saver to 'No restrictions' for Oxam"
                )
            )
            normalized.contains("oppo") || normalized.contains("realme") -> OemGuidance(
                family = OemFamily.OPPO_REALME,
                autostartSupported = true,
                securityAppRestrictionNote = "Enable Auto-launch and lock Oxam in Recent Apps to prevent background kill.",
                manualSteps = listOf(
                    "Open App Info -> Battery usage -> Allow background activity",
                    "Enable Allow auto-launch"
                )
            )
            normalized.contains("oneplus") -> OemGuidance(
                family = OemFamily.ONEPLUS,
                autostartSupported = true,
                securityAppRestrictionNote = "Disable Optimize battery use for Oxam in OxygenOS.",
                manualSteps = listOf(
                    "Open App Info -> Battery usage -> Allow background activity"
                )
            )
            normalized.contains("vivo") || normalized.contains("iqoo") -> OemGuidance(
                family = OemFamily.VIVO,
                autostartSupported = true,
                securityAppRestrictionNote = "Enable High background power consumption for Oxam.",
                manualSteps = listOf(
                    "Open iManager / App Info -> Battery -> High background power consumption"
                )
            )
            normalized.contains("motorola") || normalized.contains("moto") -> OemGuidance(
                family = OemFamily.MOTOROLA,
                autostartSupported = false,
                securityAppRestrictionNote = "Set Oxam Battery usage to Unrestricted to avoid Moto background throttling.",
                manualSteps = listOf(
                    "Open Settings -> Apps -> Oxam -> App battery usage",
                    "Select Unrestricted"
                )
            )
            normalized.contains("google") -> OemGuidance(
                family = OemFamily.STOCK_GOOGLE,
                autostartSupported = false,
                securityAppRestrictionNote = "Set Oxam Battery usage to Unrestricted for reliable focus timers.",
                manualSteps = listOf(
                    "Open App Info -> App battery usage -> Unrestricted"
                )
            )
            else -> OemGuidance(
                family = OemFamily.OTHER,
                autostartSupported = false,
                securityAppRestrictionNote = "Set Oxam to Unrestricted in battery settings for uninterrupted blocking.",
                manualSteps = listOf(
                    "Open App Info -> Battery -> Unrestricted"
                )
            )
        }
    }
}
