package com.example.platform.app_discovery

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.diagnostics.CrashDiagnosticsManager
import com.example.diagnostics.DiagnosticCategory
import com.example.diagnostics.DiagnosticSeverity
import com.example.model.InstalledAppCandidate

object InstalledAppDiscoveryManager {

    private const val MAX_ICON_PX = 96

    private val essentialSystemPackages = setOf(
        "com.android.settings",
        "com.android.systemui",
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.vending"
    )

    private val iconCache = object : LruCache<String, ImageBitmap>(120) {}

    fun discoverLaunchableApps(
        context: Context,
        existingPackages: Set<String>
    ): List<InstalledAppCandidate> {
        val pm = context.packageManager ?: return emptyList()
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val homeLauncherPackage = resolveDefaultHomePackage(pm)

        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }
        }.getOrElse { err ->
            CrashDiagnosticsManager.recordEvent(
                context = context,
                category = DiagnosticCategory.APP_DISCOVERY,
                severity = DiagnosticSeverity.HIGH,
                source = "InstalledAppDiscoveryManager.discoverLaunchableApps",
                message = "PackageManager queryIntentActivities failed: ${err.message}",
                throwable = err
            )
            return emptyList()
        }

        val seen = HashSet<String>()
        val candidates = ArrayList<InstalledAppCandidate>(resolved.size)

        for (info in resolved) {
            runCatching {
                val activityInfo = info.activityInfo ?: return@runCatching
                val pkg = activityInfo.packageName ?: return@runCatching
                if (!seen.add(pkg)) return@runCatching
                if (pkg == context.packageName) return@runCatching
                if (pkg == homeLauncherPackage) return@runCatching
                if (pkg in essentialSystemPackages) return@runCatching

                val appInfo = activityInfo.applicationInfo
                val label = runCatching { info.loadLabel(pm)?.toString()?.trim() }.getOrNull()
                    .takeUnless { it.isNullOrBlank() } ?: pkg
                val isSystem = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val category = if (appInfo != null) resolveCategoryLabel(appInfo) else "App"

                candidates.add(
                    InstalledAppCandidate(
                        packageName = pkg,
                        appName = label,
                        categoryLabel = category,
                        isSystemApp = isSystem,
                        alreadyAdded = pkg in existingPackages,
                        isSelectable = true,
                        unavailableReason = null
                    )
                )
            }
        }

        return candidates.sortedWith(
            compareBy<InstalledAppCandidate> { it.alreadyAdded }
                .thenBy { it.isSystemApp }
                .thenBy { it.appName.lowercase() }
        )
    }

    fun isPackageInstalledAndLaunchable(context: Context, packageName: String): Boolean {
        if (packageName == context.packageName || packageName in essentialSystemPackages) {
            return false
        }
        val pm = context.packageManager ?: return false
        return runCatching {
            val launchIntent = pm.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                true
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(packageName, 0)
                }
                true
            }
        }.getOrDefault(false)
    }

    fun resolveAppMetadata(context: Context, packageName: String): Pair<String, String>? {
        if (!isPackageInstalledAndLaunchable(context, packageName)) return null
        val pm = context.packageManager ?: return null
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            val label = pm.getApplicationLabel(appInfo).toString().trim().ifBlank { packageName }
            val category = resolveCategoryLabel(appInfo)
            label to category
        }.getOrNull()
    }

    fun loadAppIconBitmap(context: Context, packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return try {
            val drawable = runCatching {
                context.packageManager.getApplicationIcon(packageName)
            }.getOrNull() ?: return null

            val bitmap = drawableToBitmap(drawable) ?: return null
            if (bitmap.isRecycled) return null
            val imageBitmap = bitmap.asImageBitmap()
            iconCache.put(packageName, imageBitmap)
            imageBitmap
        } catch (oom: OutOfMemoryError) {
            iconCache.evictAll()
            CrashDiagnosticsManager.recordEvent(
                context = context,
                category = DiagnosticCategory.APP_DISCOVERY,
                severity = DiagnosticSeverity.HIGH,
                source = "InstalledAppDiscoveryManager.loadAppIconBitmap",
                message = "OutOfMemoryError loading icon for $packageName; cleared icon cache",
                throwable = oom
            )
            null
        } catch (t: Throwable) {
            null
        }
    }

    fun clearIconCache() {
        iconCache.evictAll()
    }

    private fun resolveDefaultHomePackage(pm: PackageManager): String? {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull()
        return info?.activityInfo?.packageName
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap? {
        if (drawable is BitmapDrawable) {
            val src = drawable.bitmap
            if (src == null || src.isRecycled) return null
            if (src.width <= MAX_ICON_PX && src.height <= MAX_ICON_PX) {
                return src
            }
            return runCatching {
                val scale = minOf(MAX_ICON_PX.toFloat() / src.width, MAX_ICON_PX.toFloat() / src.height)
                val targetW = (src.width * scale).toInt().coerceAtLeast(1)
                val targetH = (src.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(src, targetW, targetH, true)
            }.getOrNull()
        }
        val width = (drawable.intrinsicWidth.takeIf { it > 0 } ?: MAX_ICON_PX).coerceAtMost(MAX_ICON_PX)
        val height = (drawable.intrinsicHeight.takeIf { it > 0 } ?: MAX_ICON_PX).coerceAtMost(MAX_ICON_PX)
        return runCatching {
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp
        }.getOrNull()
    }

    fun resolveCategoryLabel(appInfo: ApplicationInfo): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return when (appInfo.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> "Social"
                ApplicationInfo.CATEGORY_VIDEO -> "Video"
                ApplicationInfo.CATEGORY_GAME -> "Game"
                ApplicationInfo.CATEGORY_NEWS -> "News"
                ApplicationInfo.CATEGORY_AUDIO -> "Audio"
                ApplicationInfo.CATEGORY_IMAGE -> "Media"
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
                else -> "App"
            }
        }
        return "App"
    }
}
