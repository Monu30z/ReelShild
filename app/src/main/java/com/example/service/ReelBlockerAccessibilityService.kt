package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.MainActivity
import com.example.SocialAppBlockedActivity
import com.example.data.AppDatabase
import com.example.data.ReelShieldRepository
import com.example.data.ShieldPreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ReelSignature(
    val platformId: String,
    val packageNames: Set<String>,
    val viewIdMarkers: List<String>,
    val contentMarkers: List<String>
)

class ReelBlockerAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: ReelShieldRepository
    private lateinit var preferencesManager: ShieldPreferencesManager
    private var lastBlockTimeMillis: Long = 0L

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(applicationContext)
        preferencesManager = ShieldPreferencesManager(applicationContext)
        repository = ReelShieldRepository(db.reelShieldDao(), preferencesManager)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isServiceRunning.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val currentEvent = event ?: return
        val pkg = currentEvent.packageName?.toString() ?: return
        if (pkg == applicationContext.packageName) return

        val now = System.currentTimeMillis()
        if (now - lastBlockTimeMillis < COOLDOWN_BETWEEN_BLOCKS_MS) return

        val rootNode = rootInActiveWindow ?: currentEvent.source ?: return

        // 1. Anti-Uninstall / Anti-Force-Stop / Anti-Disable guard during an active Focus Task or locked schedule
        if (pkg in SYSTEM_PROTECTION_PACKAGES) {
            val config = preferencesManager.loadConfig()
            val taskTimerActive = config.isTaskTimerActive(now)
            val lockMayBeActive = taskTimerActive || config.hasActiveLockedScheduleFlag
            if (lockMayBeActive && config.preventUninstallOnTask) {
                val tamperReason = detectReelShieldTamperScreen(rootNode, applicationContext.packageName)
                if (tamperReason != null) {
                    serviceScope.launch {
                        val isStillLocked = preferencesManager.loadConfig().isTaskTimerActive() ||
                            repository.isStrictScheduleLockedNow()
                        if (isStillLocked) {
                            lastBlockTimeMillis = System.currentTimeMillis()
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            repository.recordTaskLockGuardEvent(
                                actionLabel = "Blocked $tamperReason while Task Lock is active",
                                triggerHint = pkg
                            )
                            if (preferencesManager.loadConfig().isHapticFeedbackEnabled) {
                                triggerGentleHapticPulse(applicationContext)
                            }
                            // Re-surface ReelShield if Prevent Closing is also enabled
                            if (preferencesManager.loadConfig().preventCloseOnTask) {
                                bringReelShieldToFront(applicationContext)
                            }
                        }
                    }
                    return
                }
            }
            return
        }

        // 2. Social media short-form reel & home screen interception
        val signature = SUPPORTED_SIGNATURES.firstOrNull { pkg in it.packageNames } ?: return

        // 2a. Full home screen lock when a Focus Task timer or strict-locked schedule is active
        val currentConfig = preferencesManager.loadConfig()
        val taskLockMayBeActive = currentConfig.isTaskTimerActive(now) ||
            currentConfig.hasActiveLockedScheduleFlag
        if (currentConfig.blockSocialHomeOnTask && taskLockMayBeActive) {
            serviceScope.launch {
                val launchDecision = repository.evaluateSocialAppLaunch(
                    platformId = signature.platformId,
                    packageName = pkg,
                    recordIfBlocked = true
                )
                if (launchDecision.shouldBlock) {
                    lastBlockTimeMillis = System.currentTimeMillis()
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    if (preferencesManager.loadConfig().isHapticFeedbackEnabled) {
                        triggerGentleHapticPulse(applicationContext)
                    }
                    launchSocialBlockedScreen(
                        context = applicationContext,
                        platformId = launchDecision.platformId,
                        appName = launchDecision.platformName,
                        reason = launchDecision.reason
                    )
                }
            }
            return
        }

        // 2b. Normal short-form vertical reel interception
        val matchedMarker = detectReelViewMarker(rootNode, signature) ?: return
        val isScrollEvent = currentEvent.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED

        serviceScope.launch {
            val decision = repository.evaluateReelScrollEvent(
                platformId = signature.platformId,
                triggerNodeHint = "$pkg:id/$matchedMarker",
                isScrollAction = isScrollEvent,
                recordIfBlocked = true
            )
            if (decision.shouldBlock) {
                lastBlockTimeMillis = System.currentTimeMillis()
                performGlobalAction(GLOBAL_ACTION_BACK)
                if (preferencesManager.loadConfig().isHapticFeedbackEnabled) {
                    triggerGentleHapticPulse(applicationContext)
                }
            }
        }
    }

    /**
     * Checks whether a system Settings / Package Installer screen is specifically targeting
     * ReelShield with destructive actions (Uninstall, Force Stop, Deactivate Admin, Clear Data,
     * or turning off Accessibility protection). Unrelated Settings pages are never blocked.
     */
    private fun detectReelShieldTamperScreen(
        root: AccessibilityNodeInfo,
        ownPackageName: String
    ): String? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspectedCount = 0
        var mentionsReelShield = false
        var matchedAction: String? = null

        while (queue.isNotEmpty() && inspectedCount < MAX_TAMPER_NODES_TO_INSPECT) {
            val node = queue.removeFirst()
            inspectedCount++

            val text = node.text?.toString() ?: ""
            val desc = node.contentDescription?.toString() ?: ""
            val combined = "$text $desc".lowercase()

            if (combined.contains("reelshield") ||
                combined.contains(ownPackageName.lowercase()) ||
                combined.contains("reel shield")
            ) {
                mentionsReelShield = true
            }

            if (matchedAction == null) {
                for ((keyword, label) in TAMPER_ACTION_KEYWORDS) {
                    if (combined.contains(keyword)) {
                        matchedAction = label
                        break
                    }
                }
            }

            if (mentionsReelShield && matchedAction != null) {
                return matchedAction
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }

        return if (mentionsReelShield && matchedAction != null) matchedAction else null
    }

    private fun bringReelShieldToFront(context: Context) {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // Safe fallback if system restricts background activity launch
        }
    }

    private fun launchSocialBlockedScreen(
        context: Context,
        platformId: String,
        appName: String,
        reason: String
    ) {
        try {
            val intent = SocialAppBlockedActivity.createIntent(
                context = context,
                platformId = platformId,
                appName = appName,
                reason = reason
            )
            context.startActivity(intent)
        } catch (_: Exception) {
            // Fallback to returning to ReelShield if launching dedicated activity is blocked
            bringReelShieldToFront(context)
        }
    }

    private fun detectReelViewMarker(
        root: AccessibilityNodeInfo,
        signature: ReelSignature
    ): String? {
        // 1. Check known view resource IDs for short-form vertical players
        for (marker in signature.viewIdMarkers) {
            val fullId = "${root.packageName}:id/$marker"
            val matches = try {
                root.findAccessibilityNodeInfosByViewId(fullId)
            } catch (_: Exception) {
                emptyList()
            }
            if (!matches.isNullOrEmpty()) {
                return marker
            }
        }

        // 2. Fallback traversal for viewIdResourceName substring or selected Reels/Shorts tab
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspectedCount = 0

        while (queue.isNotEmpty() && inspectedCount < MAX_NODES_TO_INSPECT) {
            val node = queue.removeFirst()
            inspectedCount++

            val resName = node.viewIdResourceName ?: ""
            if (resName.isNotEmpty()) {
                val matchedId = signature.viewIdMarkers.firstOrNull {
                    resName.contains(it, ignoreCase = true)
                }
                if (matchedId != null) return matchedId
            }

            val contentDesc = node.contentDescription?.toString() ?: ""
            if (node.isSelected && contentDesc.isNotEmpty()) {
                val matchedContent = signature.contentMarkers.firstOrNull {
                    contentDesc.equals(it, ignoreCase = true)
                }
                if (matchedContent != null) return "selected_tab_${matchedContent.lowercase()}"
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }

        return null
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        _isServiceRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val COOLDOWN_BETWEEN_BLOCKS_MS = 1200L
        private const val MAX_NODES_TO_INSPECT = 85
        private const val MAX_TAMPER_NODES_TO_INSPECT = 120

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        val SYSTEM_PROTECTION_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.settings",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.miui.securitycenter",
            "com.coloros.safecenter",
            "com.oplus.safecenter",
            "com.vivo.permissionmanager",
            "com.huawei.systemmanager"
        )

        private val TAMPER_ACTION_KEYWORDS = listOf(
            "uninstall" to "Uninstall Attempt",
            "force stop" to "Force Stop Attempt",
            "deactivate" to "Deactivate Admin Attempt",
            "clear storage" to "Clear Data Attempt",
            "clear data" to "Clear Data Attempt",
            "remove admin" to "Remove Admin Attempt",
            "use reelshield" to "Disable Service Attempt",
            "stop app" to "App Stop Attempt"
        )

        val SUPPORTED_SIGNATURES = listOf(
            ReelSignature(
                platformId = "instagram_reels",
                packageNames = setOf("com.instagram.android"),
                viewIdMarkers = listOf(
                    "clips_viewer_view_pager",
                    "reel_viewer_root",
                    "clips_video_container",
                    "clips_tab"
                ),
                contentMarkers = listOf("Reels", "Reel")
            ),
            ReelSignature(
                platformId = "youtube_shorts",
                packageNames = setOf("com.google.android.youtube"),
                viewIdMarkers = listOf(
                    "reel_recycler",
                    "reel_watch_fragment_root",
                    "reel_player_page_container",
                    "shorts_player"
                ),
                contentMarkers = listOf("Shorts")
            ),
            ReelSignature(
                platformId = "tiktok",
                packageNames = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
                viewIdMarkers = listOf(
                    "viewpager",
                    "feed_tab",
                    "vertical_view_pager"
                ),
                contentMarkers = listOf("For You", "Following")
            ),
            ReelSignature(
                platformId = "facebook_reels",
                packageNames = setOf("com.facebook.katana"),
                viewIdMarkers = listOf(
                    "fb_shorts_viewer",
                    "reels_viewer",
                    "fb_shorts_video_player"
                ),
                contentMarkers = listOf("Reels")
            ),
            ReelSignature(
                platformId = "snapchat_spotlight",
                packageNames = setOf("com.snapchat.android"),
                viewIdMarkers = listOf(
                    "spotlight_view",
                    "spotlight_feed_container"
                ),
                contentMarkers = listOf("Spotlight")
            ),
            ReelSignature(
                platformId = "reddit_watch",
                packageNames = setOf("com.reddit.frontpage"),
                viewIdMarkers = listOf(
                    "video_pager",
                    "watch_feed_pager"
                ),
                contentMarkers = listOf("Watch")
            )
        )

        fun isAccessibilityServiceEnabled(context: Context): Boolean {
            if (_isServiceRunning.value) return true
            val expectedComponentName = ComponentName(
                context,
                ReelBlockerAccessibilityService::class.java
            ).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.split(':').any {
                it.equals(expectedComponentName, ignoreCase = true)
            }
        }

        fun triggerGentleHapticPulse(context: Context) {
            try {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val manager =
                        context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    manager?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vibrator?.hasVibrator() == true) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(
                            VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(45L)
                    }
                }
            } catch (_: Exception) {
                // Ignore vibration failure in headless/test environments
            }
        }
    }
}
