package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.StrictLockBlockActivity
import com.example.security.OxamSecureStore
import com.example.session.FailureReason
import com.example.session.ProtectionSessionManager
import com.example.session.RecoveryManager
import java.util.concurrent.ConcurrentHashMap

/**
 * Core reel/shorts blocking engine and multi-layer anti-bypass monitor.
 *
 * Hardened for Android 9 (API 28) through Android 17 (API 37):
 * 1. Pre-filters package names and throttles noisy content events BEFORE querying `rootInActiveWindow`.
 * 2. Recycles child [AccessibilityNodeInfo] instances on API < 34 to prevent Binder/memory leaks.
 * 3. Publishes honest operational telemetry and heartbeats to [OxamShieldRepository] & [ProtectionSessionManager].
 * 4. Notifies [RecoveryManager] on unexpected [onUnbind] or [onDestroy] while a live session is active.
 */
class OxamAccessibilityService : AccessibilityService() {

    private var lastBlockTimestamp = 0L
    private var lastAntiBypassTimestamp = 0L
    private var lastShadeCollapseTimestamp = 0L
    private val lastContentScanByPackage = ConcurrentHashMap<String, Long>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        OxamSecureStore.restoreIntoRepository(applicationContext)
        OxamShieldRepository.setServiceConnected(
            connected = true,
            operational = true
        )
        OxamShieldRepository.setDeviceAdminActive(
            OxamDevicePolicyHelper.isDeviceAdminActive(applicationContext)
        )
        ProtectionSessionManager.onAccessibilityServiceConnected(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        // Never block Oxam's own UI
        if (pkg == packageName) return

        val nowElapsed = SystemClock.elapsedRealtime()
        OxamShieldRepository.recordServiceHeartbeat(nowElapsed)

        val config = OxamShieldRepository.config.value
        val isFocusEnforced = config.isFocusModeActive && config.focusModeSecondsRemaining > 0
        val isStrictEnforced = isFocusEnforced || (config.isStrictLockActive && !config.temporaryUnlockActive)
        val isTargetBlockedApp = pkg in config.blockedPackages
        val isSystemUiWatch = isStrictEnforced && pkg == SYSTEM_UI_PACKAGE
        val isSettingsWatch = isStrictEnforced && pkg in SETTINGS_AND_INSTALLER_PACKAGES

        // Fast-exit before touching Binder/rootInActiveWindow for unrelated packages
        if (!isTargetBlockedApp && !isSystemUiWatch && !isSettingsWatch) {
            return
        }

        // 0. Focus Mode Full-App Lockout (all blocked apps are strictly inaccessible until timer completes)
        if (shouldBlockEntireAppInFocusMode(config, pkg)) {
            triggerFocusModeAppBlock(pkg)
            return
        }

        // 0b. Active Session App Guard for user-added custom apps (non-selective short-form apps)
        if (shouldBlockCustomAppDuringSession(config, pkg)) {
            triggerCustomAppProtectionBlock(pkg)
            return
        }

        // Throttle high-frequency TYPE_WINDOW_CONTENT_CHANGED scans while never delaying window switches
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            val prev = lastContentScanByPackage[pkg] ?: 0L
            if (nowElapsed - prev < CONTENT_EVENT_THROTTLE_MS) {
                return
            }
            lastContentScanByPackage[pkg] = nowElapsed
        }

        val rootNode = rootInActiveWindow ?: event.source ?: return

        // 1. Notification Shade & Quick Settings Tamper Interception (com.android.systemui)
        if (isSystemUiWatch) {
            if (detectQuickSettingsTamper(rootNode)) {
                triggerNotificationShadeCollapse()
                return
            }
        }

        // 2. Settings, Device Admin Deactivation & Uninstall Anti-Bypass Guard
        if (isSettingsWatch) {
            if (detectBypassAttempt(rootNode, pkg)) {
                triggerAntiBypassIntercept(
                    reason = if (isFocusEnforced) {
                        "Settings, Force Stop, and Uninstall screens are strictly locked during Focus Mode."
                    } else {
                        "Blocked Settings / Device Admin tamper during Strict Lock"
                    },
                    focusModeLocked = isFocusEnforced
                )
                return
            }
        }

        // 3. Reel / Shorts Blocking Engine
        if (config.temporaryUnlockActive) return
        if (!isTargetBlockedApp) return

        val matchedReason = detectShortFormVideoInterface(rootNode, pkg)
        if (matchedReason != null) {
            triggerReelBlock(pkg, matchedReason)
        }
    }

    override fun onInterrupt() {
        OxamShieldRepository.setServiceConnected(
            connected = true,
            operational = false,
            disconnectReason = "Accessibility service interrupted by system"
        )
    }

    override fun onUnbind(intent: Intent?): Boolean {
        val hadLiveSession = ProtectionSessionManager.session.value.isLiveSession
        OxamShieldRepository.setServiceConnected(
            connected = false,
            operational = false,
            disconnectReason = "Accessibility service unbound",
            unexpected = hadLiveSession
        )
        if (hadLiveSession) {
            RecoveryManager.diagnoseAndRecover(
                context = applicationContext,
                reason = FailureReason.ACCESSIBILITY_DISCONNECTED
            )
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        val hadLiveSession = ProtectionSessionManager.session.value.isLiveSession
        OxamShieldRepository.setServiceConnected(
            connected = false,
            operational = false,
            disconnectReason = "Accessibility service destroyed",
            unexpected = hadLiveSession
        )
        if (hadLiveSession) {
            ProtectionSessionManager.markDegraded(
                context = applicationContext,
                reason = FailureReason.ACCESSIBILITY_DISCONNECTED
            )
        }
        super.onDestroy()
    }

    private fun triggerReelBlock(pkg: String, reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastBlockTimestamp < BLOCK_DEBOUNCE_MS) return
        lastBlockTimestamp = now

        OxamShieldRepository.recordReelBlocked(pkg, reason)
        val backed = performGlobalAction(GLOBAL_ACTION_BACK)
        if (!backed) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun triggerNotificationShadeCollapse() {
        val now = System.currentTimeMillis()
        if (now - lastShadeCollapseTimestamp < SHADE_COLLAPSE_DEBOUNCE_MS) return
        lastShadeCollapseTimestamp = now

        runCatching { OxamSecureStore.incrementAntiBypassCount(applicationContext) }
        OxamShieldRepository.recordAntiBypassIntercept(
            reason = "Quick Settings tamper blocked",
            packageName = SYSTEM_UI_PACKAGE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dismissed = performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            if (!dismissed) {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    internal fun shouldBlockEntireAppInFocusMode(
        config: ShieldEngineConfig,
        pkg: String
    ): Boolean {
        return config.isFocusModeActive &&
            config.focusModeSecondsRemaining > 0 &&
            pkg in config.blockedPackages
    }

    internal fun shouldBlockCustomAppDuringSession(
        config: ShieldEngineConfig,
        pkg: String
    ): Boolean {
        return config.isStrictLockActive &&
            !config.temporaryUnlockActive &&
            pkg in config.blockedPackages &&
            pkg !in SELECTIVE_SHORTFORM_PACKAGES
    }

    private fun triggerCustomAppProtectionBlock(pkg: String) {
        val now = System.currentTimeMillis()
        if (now - lastBlockTimestamp < BLOCK_DEBOUNCE_MS) return
        lastBlockTimestamp = now

        val appLabel = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        OxamShieldRepository.recordReelBlocked(pkg, "Protected App Blocked ($appLabel)")
        performGlobalAction(GLOBAL_ACTION_HOME)

        val blockIntent = Intent(this, StrictLockBlockActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(StrictLockBlockActivity.EXTRA_FOCUS_MODE_LOCKED, false)
            putExtra(
                StrictLockBlockActivity.EXTRA_REASON,
                "$appLabel is protected during your active Oxam focus session."
            )
        }
        runCatching { startActivity(blockIntent) }
    }

    private fun triggerFocusModeAppBlock(pkg: String) {
        val now = System.currentTimeMillis()
        if (now - lastBlockTimestamp < BLOCK_DEBOUNCE_MS) return
        lastBlockTimestamp = now

        val appLabel = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        OxamShieldRepository.recordReelBlocked(pkg, "Focus Mode Locked ($appLabel)")
        performGlobalAction(GLOBAL_ACTION_HOME)

        val blockIntent = Intent(this, StrictLockBlockActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(StrictLockBlockActivity.EXTRA_FOCUS_MODE_LOCKED, true)
            putExtra(
                StrictLockBlockActivity.EXTRA_REASON,
                "$appLabel is strictly locked while Focus Mode is active. No overrides are permitted until the timer finishes."
            )
        }
        runCatching { startActivity(blockIntent) }
    }

    private fun triggerAntiBypassIntercept(
        reason: String,
        focusModeLocked: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        if (now - lastAntiBypassTimestamp < ANTIBYPASS_DEBOUNCE_MS) return
        lastAntiBypassTimestamp = now

        runCatching { OxamSecureStore.incrementAntiBypassCount(applicationContext) }
        OxamShieldRepository.recordAntiBypassIntercept(reason)
        performGlobalAction(GLOBAL_ACTION_BACK)

        val blockIntent = Intent(this, StrictLockBlockActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(StrictLockBlockActivity.EXTRA_REASON, reason)
            putExtra(StrictLockBlockActivity.EXTRA_FOCUS_MODE_LOCKED, focusModeLocked)
        }
        runCatching { startActivity(blockIntent) }
    }

    internal data class SystemUiNodeSnapshot(
        val viewId: String,
        val text: String,
        val contentDescription: String,
        val isClickable: Boolean
    )

    internal fun detectQuickSettingsTamper(rootNode: AccessibilityNodeInfo): Boolean {
        val snapshots = mutableListOf<SystemUiNodeSnapshot>()
        scanNodes(rootNode, depth = 0) { node ->
            snapshots.add(
                SystemUiNodeSnapshot(
                    viewId = node.viewIdResourceName?.lowercase().orEmpty(),
                    text = node.text?.toString()?.lowercase().orEmpty(),
                    contentDescription = node.contentDescription?.toString()?.lowercase().orEmpty(),
                    isClickable = node.isClickable
                )
            )
            null
        }
        return evaluateQuickSettingsTamper(snapshots)
    }

    internal fun evaluateQuickSettingsTamper(nodes: List<SystemUiNodeSnapshot>): Boolean {
        var qsContainerDetected = false
        val matchedControls = mutableSetOf<String>()

        for (node in nodes) {
            val combined = "${node.text} ${node.contentDescription}".trim()

            if (QS_CONTAINER_VIEW_IDS.any { node.viewId.contains(it) }) {
                qsContainerDetected = true
            }

            val hitControl = QS_SENSITIVE_CONTROLS.firstOrNull { token ->
                combined.contains(token)
            }
            if (hitControl != null) {
                val isTileOrButton = QS_TILE_VIEW_IDS.any { node.viewId.contains(it) } ||
                    node.viewId.contains("settings_button") ||
                    node.viewId.contains("pm_button") ||
                    node.isClickable
                if (isTileOrButton || qsContainerDetected) {
                    matchedControls.add(hitControl)
                }
            }

            if ((qsContainerDetected && matchedControls.isNotEmpty()) || matchedControls.size >= 2) {
                return true
            }
        }
        return false
    }

    internal fun detectShortFormVideoInterface(
        rootNode: AccessibilityNodeInfo,
        pkg: String
    ): String? {
        if (pkg == ShieldEngineConfig.PACKAGE_TIKTOK || pkg == ShieldEngineConfig.PACKAGE_TIKTOK_ALT) {
            return "TikTok Feed"
        }

        val targetKeywords = when (pkg) {
            ShieldEngineConfig.PACKAGE_INSTAGRAM -> INSTAGRAM_KEYWORDS
            ShieldEngineConfig.PACKAGE_YOUTUBE -> YOUTUBE_KEYWORDS
            ShieldEngineConfig.PACKAGE_SNAPCHAT -> SNAPCHAT_KEYWORDS
            else -> GENERIC_SHORTFORM_KEYWORDS
        }

        val targetViewIds = when (pkg) {
            ShieldEngineConfig.PACKAGE_INSTAGRAM -> INSTAGRAM_VIEW_IDS
            ShieldEngineConfig.PACKAGE_YOUTUBE -> YOUTUBE_VIEW_IDS
            ShieldEngineConfig.PACKAGE_SNAPCHAT -> SNAPCHAT_VIEW_IDS
            else -> emptySet()
        }

        return scanNodes(rootNode, depth = 0) { node ->
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.toString()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()

            if (targetViewIds.any { idToken -> viewId.contains(idToken) }) {
                return@scanNodes "ViewId:$viewId"
            }

            val matchesKeyword = targetKeywords.firstOrNull { kw ->
                text == kw || desc == kw || text.contains(kw) || desc.contains(kw)
            }

            if (matchesKeyword != null) {
                val isTabLike = viewId.contains("tab") || viewId.contains("pivot") || viewId.contains("nav")
                val isActionIndicator = text.contains("watch more") ||
                    text.contains("original audio") ||
                    desc.contains("reel") ||
                    desc.contains("short") ||
                    desc.contains("spotlight")

                if (!isTabLike || node.isSelected || isActionIndicator) {
                    return@scanNodes "Node:$matchesKeyword"
                }
            }
            null
        }
    }

    internal fun detectBypassAttempt(
        rootNode: AccessibilityNodeInfo,
        pkg: String
    ): Boolean {
        var foundOxamMention = false
        var foundTamperKeyword = false

        scanNodes(rootNode, depth = 0) { node ->
            val combined = buildString {
                node.text?.let { append(it).append(' ') }
                node.contentDescription?.let { append(it) }
            }.lowercase()

            if (combined.contains("oxam")) {
                foundOxamMention = true
            }
            if (TAMPER_KEYWORDS.any { combined.contains(it) }) {
                foundTamperKeyword = true
            }
            if (foundOxamMention && foundTamperKeyword) {
                return@scanNodes "bypass"
            }
            null
        }

        if (pkg in INSTALLER_PACKAGES && foundOxamMention) {
            return true
        }
        return foundOxamMention && foundTamperKeyword
    }

    private fun scanNodes(
        node: AccessibilityNodeInfo?,
        depth: Int,
        maxDepth: Int = 18,
        predicate: (AccessibilityNodeInfo) -> String?
    ): String? {
        if (node == null || depth > maxDepth) return null

        val match = predicate(node)
        if (match != null) return match

        val count = node.childCount
        for (i in 0 until count) {
            val child = node.getChild(i) ?: continue
            val childMatch = scanNodes(child, depth + 1, maxDepth, predicate)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                runCatching { child.recycle() }
            }
            if (childMatch != null) return childMatch
        }
        return null
    }

    companion object {
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val BLOCK_DEBOUNCE_MS = 900L
        private const val ANTIBYPASS_DEBOUNCE_MS = 1200L
        private const val SHADE_COLLAPSE_DEBOUNCE_MS = 850L
        private const val CONTENT_EVENT_THROTTLE_MS = 150L

        private val SELECTIVE_SHORTFORM_PACKAGES = setOf(
            ShieldEngineConfig.PACKAGE_INSTAGRAM,
            ShieldEngineConfig.PACKAGE_YOUTUBE,
            ShieldEngineConfig.PACKAGE_SNAPCHAT
        )

        private val INSTALLER_PACKAGES = setOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller"
        )

        private val SETTINGS_AND_INSTALLER_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.settings",
            "com.miui.securitycenter"
        ) + INSTALLER_PACKAGES

        private val QS_CONTAINER_VIEW_IDS = setOf(
            "quick_settings",
            "qs_panel",
            "quick_qs_panel",
            "qs_container",
            "expanded_qs"
        )

        private val QS_TILE_VIEW_IDS = setOf(
            "qs_tile",
            "tile_label",
            "tile_page",
            "qs_footer"
        )

        private val QS_SENSITIVE_CONTROLS = listOf(
            "wi-fi",
            "wifi",
            "internet",
            "mobile data",
            "cellular",
            "airplane mode",
            "aeroplane mode",
            "open settings",
            "settings",
            "power off",
            "restart"
        )

        private val INSTAGRAM_KEYWORDS = listOf("reels", "reel", "clips")
        private val YOUTUBE_KEYWORDS = listOf("shorts", "youtube shorts")
        private val SNAPCHAT_KEYWORDS = listOf("spotlight")
        private val GENERIC_SHORTFORM_KEYWORDS = listOf("reels", "shorts", "spotlight")

        private val INSTAGRAM_VIEW_IDS = setOf(
            "clips_viewer",
            "reel_viewer",
            "clips_video_container",
            "clips_ufi"
        )
        private val YOUTUBE_VIEW_IDS = setOf(
            "reel_watch_player",
            "reel_player_page_container",
            "shorts_player"
        )
        private val SNAPCHAT_VIEW_IDS = setOf(
            "spotlight_player",
            "spotlight_feed"
        )

        private val TAMPER_KEYWORDS = listOf(
            "force stop",
            "uninstall",
            "deactivate",
            "device admin",
            "device administrator",
            "admin app",
            "accessibility",
            "use oxam",
            "usage access",
            "permit usage",
            "app info",
            "disable"
        )
    }
}
