package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.StrictLockBlockActivity
import com.example.security.OxamSecureStore
import com.example.session.ProtectionSessionManager

class OxamAccessibilityService : AccessibilityService() {

    private var lastInterceptTimestampMillis = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        val store = OxamSecureStore(applicationContext)
        store.restoreIntoRepository()
        OxamShieldRepository.setServiceConnected(true)
        ProtectionSessionManager.reconcileFromStore(applicationContext, store)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        OxamShieldRepository.recordServiceHeartbeat()
        val config = OxamShieldRepository.config.value
        if (!config.isBlockingEnforced) {
            return
        }

        // Only process content-changed events when a short-form-only app is in foreground
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            pkg !in config.shortFormBlockedPackages
        ) {
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastInterceptTimestampMillis < INTERCEPT_DEBOUNCE_MILLIS) {
            return
        }

        // Strict Mode settings tamper guard
        if (config.strictModeEnabled && pkg == SETTINGS_PACKAGE) {
            val root = rootInActiveWindow
            if (root != null && containsOxamAdminTamperText(root)) {
                lastInterceptTimestampMillis = now
                OxamShieldRepository.recordAntiBypassIntercept("Strict Mode blocked Settings modification attempt")
                launchBlockOverlay(pkg, "Strict Mode is protecting your active focus session.")
                return
            }
        }

        // Full App Block check
        if (pkg in config.fullBlockedPackages) {
            lastInterceptTimestampMillis = now
            val appName = resolveFriendlyAppName(pkg)
            OxamShieldRepository.recordBlockedAttempt(
                packageName = pkg,
                appName = appName,
                surfaceLabel = "Blocked App",
                wasStrictModeBlock = config.strictModeEnabled
            )
            launchBlockOverlay(pkg, "$appName is temporarily blocked by Oxam until your focus session ends.")
            return
        }

        // Short-form reel/shorts/spotlight check
        if (pkg in config.shortFormBlockedPackages) {
            val root = rootInActiveWindow ?: return
            val detectedSurface = detectShortFormSurface(pkg, root)
            if (detectedSurface != null) {
                lastInterceptTimestampMillis = now
                val appName = resolveFriendlyAppName(pkg)
                OxamShieldRepository.recordBlockedAttempt(
                    packageName = pkg,
                    appName = appName,
                    surfaceLabel = detectedSurface,
                    wasStrictModeBlock = config.strictModeEnabled
                )
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        OxamShieldRepository.markServiceDisconnected("Accessibility service unbound by Android.")
        return super.onUnbind(intent)
    }

    override fun onInterrupt() {
        OxamShieldRepository.markServiceDisconnected("Accessibility service interrupted.")
    }

    override fun onDestroy() {
        OxamShieldRepository.markServiceDisconnected("Accessibility service stopped.")
        super.onDestroy()
    }

    private fun detectShortFormSurface(packageName: String, root: AccessibilityNodeInfo): String? {
        val indicators = when (packageName) {
            "com.instagram.android" -> listOf("reels_viewer", "clips_viewer", "reel_viewer", "clips_tab")
            "com.google.android.youtube" -> listOf("reel_watch", "shorts_player", "reel_recycler", "shorts")
            "com.snapchat.android" -> listOf("spotlight", "opera_page")
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> listOf("viewpager", "feed_view", "for you")
            else -> emptyList()
        }
        if (indicators.isEmpty()) return null

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 64) {
            val node = queue.removeFirst()
            visited++
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            val text = node.text?.toString()?.lowercase().orEmpty()
            for (token in indicators) {
                if (viewId.contains(token) || (token == "shorts" && desc.contains("shorts") && node.isSelected)) {
                    return when (packageName) {
                        "com.instagram.android" -> "Reels"
                        "com.google.android.youtube" -> "Shorts"
                        "com.snapchat.android" -> "Spotlight"
                        else -> "Short Video"
                    }
                }
                if (packageName.contains("musically") && text == "for you" && node.isSelected) {
                    return "For You"
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun containsOxamAdminTamperText(root: AccessibilityNodeInfo): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 48) {
            val node = queue.removeFirst()
            visited++
            val text = node.text?.toString()?.lowercase().orEmpty()
            if (text.contains("oxam") && (text.contains("force stop") || text.contains("uninstall") || text.contains("deactivate"))) {
                return true
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    private fun launchBlockOverlay(pkg: String, reason: String) {
        val intent = Intent(this, StrictLockBlockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(StrictLockBlockActivity.EXTRA_BLOCKED_PACKAGE, pkg)
            putExtra(StrictLockBlockActivity.EXTRA_BLOCK_REASON, reason)
        }
        runCatching { startActivity(intent) }
    }

    private fun resolveFriendlyAppName(packageName: String): String {
        val storeMatch = OxamSecureStore(applicationContext).readProtectedApps()
            .firstOrNull { it.packageName == packageName }?.appName
        if (!storeMatch.isNullOrBlank()) return storeMatch
        return packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    companion object {
        private const val INTERCEPT_DEBOUNCE_MILLIS = 1_200L
        private const val SETTINGS_PACKAGE = "com.android.settings"
    }
}
