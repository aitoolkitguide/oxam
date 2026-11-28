package com.example.platform.app_discovery

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.os.Build
import com.example.model.AppDiscoveryState
import com.example.model.InstalledAppCandidate

/**
 * Discovers launchable installed applications via Android [PackageManager] while complying with
 * Android 11+ (API 30+) package visibility rules (`<queries>` for `MAIN`/`LAUNCHER`) and
 * Google Play policies (no `QUERY_ALL_PACKAGES`).
 */
object InstalledAppDiscoveryManager {

    private val CRITICAL_EXCLUDED_PACKAGES = setOf(
        "com.android.systemui",
        "com.android.settings",
        "com.samsung.android.settings",
        "com.miui.securitycenter",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.messaging",
        "com.google.android.apps.messaging",
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.android.vending"
    )

    fun discoverLaunchableApps(
        context: Context,
        alreadyProtectedPackages: Set<String>
    ): AppDiscoveryState {
        return try {
            val pm = context.packageManager
                ?: return AppDiscoveryState(
                    isLoading = false,
                    errorMessage = "PackageManager is unavailable on this device."
                )

            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = queryActivitiesCompat(pm, launcherIntent)
            val homePackages = queryHomeLauncherPackages(pm)

            val uniqueByPackage = LinkedHashMap<String, ResolveInfo>()
            for (info in resolveInfos) {
                val pkg = info.activityInfo?.packageName?.trim().orEmpty()
                if (pkg.isBlank()) continue
                if (pkg == context.packageName) continue
                if (pkg in CRITICAL_EXCLUDED_PACKAGES) continue
                if (pkg in homePackages) continue
                if (!uniqueByPackage.containsKey(pkg)) {
                    uniqueByPackage[pkg] = info
                }
            }

            val candidates = uniqueByPackage.entries.mapNotNull { (pkg, info) ->
                val appInfo = info.activityInfo?.applicationInfo
                val isCriticalSystem = isCriticalSystemApp(pkg, appInfo)
                if (isCriticalSystem) {
                    return@mapNotNull null
                }

                val label = runCatching {
                    info.loadLabel(pm)?.toString()?.trim()
                }.getOrNull().orEmpty().ifBlank {
                    runCatching { appInfo?.loadLabel(pm)?.toString()?.trim() }
                        .getOrNull().orEmpty().ifBlank { pkg }
                }

                val category = resolveCategoryLabel(appInfo)
                val isEnabled = appInfo?.enabled ?: true
                val isSupported = isEnabled && pkg.isNotBlank()
                val unsupportedReason = if (!isEnabled) "App is currently disabled on device" else null
                val isSystemApp = appInfo != null &&
                    ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) &&
                    ((appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0)

                InstalledAppCandidate(
                    packageName = pkg,
                    appName = label,
                    category = category,
                    isSystemApp = isSystemApp,
                    isSupported = isSupported,
                    unsupportedReason = unsupportedReason,
                    alreadyAdded = pkg in alreadyProtectedPackages
                )
            }.sortedWith(
                compareBy<InstalledAppCandidate> { it.alreadyAdded }
                    .thenBy { !it.isSupported }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.appName }
            )

            val visibilityNotice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                "Showing launcher-visible apps under Android package visibility rules."
            } else {
                null
            }

            AppDiscoveryState(
                isLoading = false,
                candidates = candidates,
                errorMessage = null,
                limitedVisibilityNotice = visibilityNotice
            )
        } catch (se: SecurityException) {
            AppDiscoveryState(
                isLoading = false,
                errorMessage = "App discovery was restricted by system policy (${se.message ?: "SecurityException"})."
            )
        } catch (e: Exception) {
            AppDiscoveryState(
                isLoading = false,
                errorMessage = "Unable to inspect installed applications (${e.message ?: e::class.java.simpleName})."
            )
        }
    }

    fun isPackageInstalledAndSupported(context: Context, packageName: String): Boolean {
        if (packageName.isBlank() || packageName == context.packageName) return false
        if (packageName in CRITICAL_EXCLUDED_PACKAGES) return false
        val pm = context.packageManager ?: return false
        return try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            appInfo.enabled
        } catch (_: Exception) {
            false
        }
    }

    fun loadAppIconSafely(context: Context, packageName: String): Drawable? {
        val pm = context.packageManager ?: return null
        return runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
    }

    fun resolveAppCategorySafely(context: Context, packageName: String): String {
        val pm = context.packageManager ?: return "App"
        val appInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
        }.getOrNull()
        return resolveCategoryLabel(appInfo)
    }

    private fun queryActivitiesCompat(pm: PackageManager, intent: Intent): List<ResolveInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
    }

    private fun queryHomeLauncherPackages(pm: PackageManager): Set<String> {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        return runCatching {
            queryActivitiesCompat(pm, homeIntent)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())
    }

    private fun isCriticalSystemApp(packageName: String, appInfo: ApplicationInfo?): Boolean {
        if (packageName in CRITICAL_EXCLUDED_PACKAGES) return true
        if (packageName.startsWith("com.android.providers.")) return true
        if (appInfo == null) return false
        val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        val isCoreSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        // Keep well-known consumer apps even if preinstalled (e.g., YouTube), exclude raw OS services
        return isCoreSystem && !isUpdatedSystem && packageName.startsWith("com.android.") &&
            packageName != "com.android.chrome"
    }

    fun resolveCategoryLabel(appInfo: ApplicationInfo?): String {
        if (appInfo == null) return "App"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (appInfo.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> "Social"
                ApplicationInfo.CATEGORY_VIDEO -> "Video"
                ApplicationInfo.CATEGORY_AUDIO -> "Audio"
                ApplicationInfo.CATEGORY_GAME -> "Game"
                ApplicationInfo.CATEGORY_NEWS -> "News"
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
                ApplicationInfo.CATEGORY_MAPS -> "Navigation"
                ApplicationInfo.CATEGORY_IMAGE -> "Photography"
                else -> "App"
            }
        } else {
            "App"
        }
    }
}
