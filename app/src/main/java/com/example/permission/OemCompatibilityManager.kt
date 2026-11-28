package com.example.permission

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

object OemCompatibilityManager {

    fun detectOemFamily(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        brand: String = Build.BRAND.orEmpty()
    ): OemFamily {
        val m = manufacturer.trim().lowercase()
        val b = brand.trim().lowercase()
        return when {
            m.contains("samsung") || b.contains("samsung") -> OemFamily.SAMSUNG
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") ||
                b.contains("xiaomi") || b.contains("redmi") || b.contains("poco") -> OemFamily.XIAOMI_HYPEROS
            m.contains("oneplus") || b.contains("oneplus") -> OemFamily.ONEPLUS_OXYGENOS
            m.contains("oppo") || b.contains("oppo") -> OemFamily.OPPO_COLOROS
            m.contains("realme") || b.contains("realme") -> OemFamily.REALME_UI
            m.contains("vivo") || m.contains("iqoo") || b.contains("vivo") -> OemFamily.VIVO_FUNTOUCH
            m.contains("motorola") || b.contains("motorola") || b.contains("moto") -> OemFamily.MOTOROLA
            m.contains("google") || b.contains("google") -> OemFamily.GOOGLE_PIXEL
            else -> OemFamily.GENERIC_AOSP
        }
    }

    fun getGuidance(
        oemFamily: OemFamily,
        apiLevel: Int = Build.VERSION.SDK_INT,
        isSideloaded: Boolean = false
    ): OemGuidance {
        return when (oemFamily) {
            OemFamily.SAMSUNG -> OemGuidance(
                oemFamily = oemFamily,
                backgroundKillRisk = "Moderate–High (Sleeping Apps & Deep Sleeping Apps in Device Care)",
                autostartSupported = false,
                securityAppRestrictionNote = if (apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isSideloaded) {
                    "Samsung Auto Blocker (One UI 6+) may block sideloaded installs or Restricted Settings. Check Settings → Security and privacy → Auto Blocker if 'Allow restricted settings' is missing."
                } else {
                    "Ensure Oxam is added to 'Never sleeping apps' under Settings → Device care → Battery."
                },
                manualSteps = listOf(
                    "Open Settings → Apps → Oxam → Battery → select Unrestricted.",
                    "Open Settings → Device care → Battery → Background usage limits → Never sleeping apps → add Oxam.",
                    "If Accessibility says restricted: Settings → Apps → Oxam → ⋮ (top right) → Allow restricted settings."
                )
            )

            OemFamily.XIAOMI_HYPEROS -> OemGuidance(
                oemFamily = oemFamily,
                backgroundKillRisk = "Very High (MIUI/HyperOS Security Center kills background accessibility services)",
                autostartSupported = true,
                securityAppRestrictionNote = "Xiaomi Security Center requires Autostart enabled and Battery Saver set to 'No restrictions'. Enabling Accessibility shows a 10-second security confirmation prompt.",
                manualSteps = listOf(
                    "Open Security app (or Settings → Apps → Permissions) → Background autostart → enable Oxam.",
                    "Open Settings → Apps → Manage apps → Oxam → Battery saver → select No restrictions.",
                    "If Accessibility is restricted: Settings → Apps → Manage apps → Oxam → ⋮ → Allow restricted settings."
                )
            )

            OemFamily.ONEPLUS_OXYGENOS -> OemGuidance(
                oemFamily = oemFamily,
                backgroundKillRisk = "High (Battery optimization & App auto-launch limits)",
                autostartSupported = true,
                securityAppRestrictionNote = "OxygenOS 13+ applies both AOSP Restricted Settings and aggressive background freezing.",
                manualSteps = listOf(
                    "Open Settings → Apps → App management → Oxam → Battery usage → enable Allow background activity.",
                    "In the same Battery usage screen, enable Allow auto-launch if visible.",
                    "For Restricted Settings: tap ⋮ in Oxam App Info → Allow restricted settings."
                )
            )

            OemFamily.OPPO_COLOROS, OemFamily.REALME_UI -> OemGuidance(
                oemFamily = oemFamily,
                backgroundKillRisk = "High (ColorOS/Realme UI aggressive background app killer)",
                autostartSupported = true,
                securityAppRestrictionNote = "ColorOS / Realme UI may suspend Accessibility Services unless Auto-launch and Allow background activity are enabled.",
                manualSteps = listOf(
                    "Open Settings → Apps → App management → Oxam → Battery usage → Allow background activity & Allow auto-launch.",
                    "Lock Oxam in the Recent Apps switcher (tap ⋮ on Oxam card → Lock).",
                    "For Restricted Settings: App Info → ⋮ → Allow restricted settings."
                )
            )

            OemFamily.VIVO_FUNTOUCH -> OemGuidance(
                oemFamily = oemFamily,
                backgroundKillRisk = "High (High background power consumption toggle)",
                autostartSupported = true,
                securityAppRestrictionNote = "Funtouch OS / OriginOS requires 'High background power consumption' to keep Accessibility and timers alive.",
                manualSteps = listOf(
                    "Open Settings → Battery → Background power consumption management → Oxam → select High background power consumption.",
                    "Open iManager → App manager → Autostart → enable Oxam.",
                    "For Restricted Settings: Settings → Apps → Oxam → ⋮ → Allow restricted settings."
                )
            )

            OemFamily.MOTOROLA -> OemGuidance(
                oemFamily = oemFamily,
                backgroundKillRisk = "Low–Moderate (Adaptive Battery / App Standby)",
                autostartSupported = false,
                securityAppRestrictionNote = "Motorola closely follows stock AOSP Restricted Settings on Android 13+.",
                manualSteps = listOf(
                    "Open Settings → Apps → Oxam → App battery usage → Unrestricted.",
                    "For Restricted Settings: Settings → Apps → Oxam → ⋮ → Allow restricted settings."
                )
            )

            OemFamily.GOOGLE_PIXEL, OemFamily.GENERIC_AOSP -> OemGuidance(
                oemFamily = oemFamily,
                backgroundKillRisk = "Low (Standard Android App Standby & Doze)",
                autostartSupported = false,
                securityAppRestrictionNote = if (apiLevel >= 36) {
                    "On Android 16+, check Settings → Security & privacy → Advanced Protection if sideloaded Accessibility permissions are locked by system policy."
                } else {
                    null
                },
                manualSteps = listOf(
                    "Open Settings → Apps → Oxam → App battery usage → Allow background usage → Unrestricted.",
                    "If Accessibility is blocked: Settings → Apps → Oxam → ⋮ (top right) → Allow restricted settings."
                )
            )
        }
    }

    /**
     * Resolves an OEM-specific background/autostart settings screen safely using [PackageManager].
     * Never hardcodes an unverified launch; falls back to App Info or general battery settings.
     */
    fun buildOemBackgroundSettingsIntent(
        context: Context,
        oemFamily: OemFamily = detectOemFamily()
    ): Intent {
        val candidates = when (oemFamily) {
            OemFamily.XIAOMI_HYPEROS -> listOf(
                ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                ComponentName("com.miui.securitycenter", "com.miui.powercenter.PowerSettings")
            )
            OemFamily.OPPO_COLOROS, OemFamily.REALME_UI -> listOf(
                ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity")
            )
            OemFamily.ONEPLUS_OXYGENOS -> listOf(
                ComponentName("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
                ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity")
            )
            OemFamily.VIVO_FUNTOUCH -> listOf(
                ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")
            )
            OemFamily.SAMSUNG -> listOf(
                ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
                ComponentName("com.samsung.android.sm", "com.samsung.android.sm.battery.ui.BatteryActivity")
            )
            else -> emptyList()
        }

        for (component in candidates) {
            val intent = Intent().apply {
                setComponent(component)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (isResolvable(context, intent)) {
                return intent
            }
        }

        val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (isResolvable(context, appDetails)) return appDetails

        return Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun isResolvable(context: Context, intent: Intent): Boolean {
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0L)) != null
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, 0) != null
            }
        }.getOrDefault(false)
    }
}
