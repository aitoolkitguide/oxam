package com.example.diagnostics

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.example.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticCategory(val label: String) {
    CRASH("Crash"),
    PERMISSION_FAILURE("Permission"),
    SERVICE_FAILURE("Service"),
    STORAGE_RECOVERY("Storage"),
    APP_DISCOVERY("App Discovery"),
    NAVIGATION("Navigation"),
    INSTALL_COMPAT("Compatibility")
}

enum class DiagnosticSeverity(val label: String) {
    CRITICAL("CRITICAL"),
    HIGH("HIGH"),
    MEDIUM("MEDIUM"),
    INFO("INFO")
}

data class DiagnosticEvent(
    val id: String,
    val timestampMillis: Long,
    val category: DiagnosticCategory,
    val severity: DiagnosticSeverity,
    val source: String,
    val message: String,
    val detail: String? = null
)

data class DeviceCompatibilitySummary(
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val minSdk: Int,
    val targetSdk: Int,
    val androidRelease: String,
    val sdkInt: Int,
    val manufacturer: String,
    val model: String,
    val supportedAbis: List<String>,
    val installOrigin: String
)

/**
 * Privacy-conscious local diagnostic store.
 * Records crash traces, permission navigation fallbacks, FGS failures, and storage recoveries
 * strictly on-device with zero PII and zero external uploads.
 */
object CrashDiagnosticsManager {

    private const val PREFS_NAME = "oxam_diagnostics_prefs"
    private const val KEY_EVENTS_JSON = "diagnostic_events_v1"
    private const val MAX_EVENTS = 50
    private const val MAX_DETAIL_CHARS = 1800

    private val lock = Any()

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun recordUncaughtException(
        context: Context,
        threadName: String,
        throwable: Throwable
    ) {
        val stack = StringWriter().use { sw ->
            PrintWriter(sw).use { pw -> throwable.printStackTrace(pw) }
            sw.toString()
        }
        recordEventInternal(
            context = context,
            category = DiagnosticCategory.CRASH,
            severity = DiagnosticSeverity.CRITICAL,
            source = "Thread[$threadName]",
            message = "${throwable::class.java.simpleName}: ${throwable.message ?: "Uncaught exception"}",
            detail = stack.take(MAX_DETAIL_CHARS),
            commitSynchronously = true
        )
    }

    fun recordEvent(
        context: Context,
        category: DiagnosticCategory,
        severity: DiagnosticSeverity,
        source: String,
        message: String,
        throwable: Throwable? = null,
        detail: String? = null
    ) {
        val combinedDetail = when {
            throwable != null -> {
                val trace = StringWriter().use { sw ->
                    PrintWriter(sw).use { pw -> throwable.printStackTrace(pw) }
                    sw.toString()
                }
                if (detail.isNullOrBlank()) trace else "$detail\n$trace"
            }
            else -> detail
        }?.take(MAX_DETAIL_CHARS)

        recordEventInternal(
            context = context,
            category = category,
            severity = severity,
            source = source,
            message = message,
            detail = combinedDetail,
            commitSynchronously = false
        )
    }

    private fun recordEventInternal(
        context: Context,
        category: DiagnosticCategory,
        severity: DiagnosticSeverity,
        source: String,
        message: String,
        detail: String?,
        commitSynchronously: Boolean
    ) {
        runCatching {
            synchronized(lock) {
                val now = System.currentTimeMillis()
                val existing = readEventsLocked(context)
                // Deduplicate identical spam within 4 seconds
                val latest = existing.firstOrNull()
                if (latest != null &&
                    latest.category == category &&
                    latest.source == source &&
                    latest.message == message &&
                    (now - latest.timestampMillis) < 4_000L
                ) {
                    return
                }
                val entry = DiagnosticEvent(
                    id = "${now}_${category.name}",
                    timestampMillis = now,
                    category = category,
                    severity = severity,
                    source = source.take(80),
                    message = message.take(400),
                    detail = detail
                )
                val updated = (listOf(entry) + existing).take(MAX_EVENTS)
                val array = JSONArray()
                updated.forEach { ev ->
                    array.put(
                        JSONObject().apply {
                            put("id", ev.id)
                            put("timestampMillis", ev.timestampMillis)
                            put("category", ev.category.name)
                            put("severity", ev.severity.name)
                            put("source", ev.source)
                            put("message", ev.message)
                            put("detail", ev.detail ?: "")
                        }
                    )
                }
                val editor = prefs(context).edit().putString(KEY_EVENTS_JSON, array.toString())
                if (commitSynchronously) {
                    editor.commit()
                } else {
                    editor.apply()
                }
            }
        }
    }

    fun readEvents(context: Context): List<DiagnosticEvent> {
        return synchronized(lock) {
            readEventsLocked(context)
        }
    }

    fun clearEvents(context: Context) {
        runCatching {
            synchronized(lock) {
                prefs(context).edit().remove(KEY_EVENTS_JSON).apply()
            }
        }
    }

    fun buildCompatibilitySummary(context: Context): DeviceCompatibilitySummary {
        val appInfo = context.applicationInfo
        val targetSdk = appInfo?.targetSdkVersion ?: Build.VERSION.SDK_INT
        val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            appInfo?.minSdkVersion ?: 28
        } else {
            28
        }
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()

        val installOriginLabel = when (installer) {
            "com.android.vending" -> "Google Play"
            null -> "Sideload / Direct APK"
            else -> installer
        }

        return DeviceCompatibilitySummary(
            packageName = context.packageName,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            minSdk = minSdk,
            targetSdk = targetSdk,
            androidRelease = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER ?: "Unknown",
            model = Build.MODEL ?: "Unknown",
            supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty(),
            installOrigin = installOriginLabel
        )
    }

    fun formatReportText(context: Context): String {
        val summary = buildCompatibilitySummary(context)
        val events = readEvents(context)
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

        return buildString {
            appendLine("=== OXAM LOCAL DIAGNOSTIC REPORT ===")
            appendLine("App: ${summary.packageName} v${summary.versionName} (${summary.versionCode})")
            appendLine("SDK: min=${summary.minSdk}, target=${summary.targetSdk}, deviceSdk=${summary.sdkInt} (Android ${summary.androidRelease})")
            appendLine("Device: ${summary.manufacturer} ${summary.model}")
            appendLine("ABIs: ${summary.supportedAbis.joinToString(", ")}")
            appendLine("Install Source: ${summary.installOrigin}")
            appendLine("Events Recorded: ${events.size}")
            appendLine()
            if (events.isEmpty()) {
                appendLine("No errors or crash events recorded.")
            } else {
                events.forEach { ev ->
                    appendLine("[${dateFmt.format(Date(ev.timestampMillis))}] [${ev.severity.label}] [${ev.category.label}] ${ev.source}")
                    appendLine("  ${ev.message}")
                    if (!ev.detail.isNullOrBlank()) {
                        appendLine("  Detail: ${ev.detail.take(400)}")
                    }
                    appendLine()
                }
            }
        }
    }

    private fun readEventsLocked(context: Context): List<DiagnosticEvent> {
        val raw = runCatching { prefs(context).getString(KEY_EVENTS_JSON, null) }.getOrNull()
            ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val list = ArrayList<DiagnosticEvent>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val cat = runCatching {
                    DiagnosticCategory.valueOf(obj.optString("category", DiagnosticCategory.CRASH.name))
                }.getOrDefault(DiagnosticCategory.CRASH)
                val sev = runCatching {
                    DiagnosticSeverity.valueOf(obj.optString("severity", DiagnosticSeverity.MEDIUM.name))
                }.getOrDefault(DiagnosticSeverity.MEDIUM)
                list.add(
                    DiagnosticEvent(
                        id = obj.optString("id", "${i}"),
                        timestampMillis = obj.optLong("timestampMillis", 0L),
                        category = cat,
                        severity = sev,
                        source = obj.optString("source", "Oxam"),
                        message = obj.optString("message", ""),
                        detail = obj.optString("detail", "").takeIf { it.isNotBlank() }
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }
}
