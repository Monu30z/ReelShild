package com.example.data

import kotlinx.coroutines.flow.Flow
import java.util.Calendar

data class InterceptionDecision(
    val shouldBlock: Boolean,
    val platformId: String,
    val platformName: String,
    val reason: String,
    val triggerNodeHint: String,
    val currentSwipeCount: Int,
    val maxSwipesAllowed: Int,
    val estimatedMinutesSaved: Int = 4
)

class ReelShieldRepository(
    private val dao: ReelShieldDao,
    val preferencesManager: ShieldPreferencesManager
) {
    val platformRules: Flow<List<PlatformRuleEntity>> = dao.observePlatformRules()
    val focusSchedules: Flow<List<FocusScheduleEntity>> = dao.observeFocusSchedules()
    val blockEvents: Flow<List<BlockEventEntity>> = dao.observeBlockEvents()

    // In-memory session swipe counters per platformId
    private val sessionSwipeCounts = mutableMapOf<String, Int>()

    suspend fun ensureSeedData() {
        val existingRules = dao.getAllPlatformRulesOnce()
        if (existingRules.isEmpty()) {
            val defaultRules = listOf(
                PlatformRuleEntity(
                    platformId = "instagram_reels",
                    platformName = "Instagram Reels",
                    packageName = "com.instagram.android",
                    featureLabel = "Reels Tab & Clips Vertical Pager",
                    keepsSafeDescription = "Keeps Direct Messages, Stories, Profile & Photo Feed accessible",
                    isEnabled = true,
                    blockMode = BlockMode.INSTANT_BLOCK.name,
                    maxSwipesPerSession = 5,
                    dailyTimeLimitMinutes = 15,
                    blockedCountTotal = 14
                ),
                PlatformRuleEntity(
                    platformId = "youtube_shorts",
                    platformName = "YouTube Shorts",
                    packageName = "com.google.android.youtube",
                    featureLabel = "Shorts Vertical Player & Shelf",
                    keepsSafeDescription = "Keeps long-form educational videos, subscriptions & search intact",
                    isEnabled = true,
                    blockMode = BlockMode.INSTANT_BLOCK.name,
                    maxSwipesPerSession = 3,
                    dailyTimeLimitMinutes = 10,
                    blockedCountTotal = 11
                ),
                PlatformRuleEntity(
                    platformId = "tiktok",
                    platformName = "TikTok For You",
                    packageName = "com.zhiliaoapp.musically",
                    featureLabel = "For You & Following Endless Scroll",
                    keepsSafeDescription = "Blocks endless vertical swipe loop or enforces strict swipe quota",
                    isEnabled = true,
                    blockMode = BlockMode.SCROLL_QUOTA.name,
                    maxSwipesPerSession = 5,
                    dailyTimeLimitMinutes = 15,
                    blockedCountTotal = 9
                ),
                PlatformRuleEntity(
                    platformId = "facebook_reels",
                    platformName = "Facebook Reels",
                    packageName = "com.facebook.katana",
                    featureLabel = "FB Shorts & Reels Carousel",
                    keepsSafeDescription = "Keeps Groups, Marketplace & Messenger unaffected",
                    isEnabled = true,
                    blockMode = BlockMode.INSTANT_BLOCK.name,
                    maxSwipesPerSession = 4,
                    dailyTimeLimitMinutes = 10,
                    blockedCountTotal = 5
                ),
                PlatformRuleEntity(
                    platformId = "snapchat_spotlight",
                    platformName = "Snapchat Spotlight",
                    packageName = "com.snapchat.android",
                    featureLabel = "Spotlight Vertical Feed Tab",
                    keepsSafeDescription = "Keeps direct Snaps, Chat & Camera completely usable",
                    isEnabled = true,
                    blockMode = BlockMode.SCHEDULE_ONLY.name,
                    maxSwipesPerSession = 5,
                    dailyTimeLimitMinutes = 10,
                    blockedCountTotal = 3
                ),
                PlatformRuleEntity(
                    platformId = "reddit_watch",
                    platformName = "Reddit Watch Feed",
                    packageName = "com.reddit.frontpage",
                    featureLabel = "Vertical Video Watch Pager",
                    keepsSafeDescription = "Keeps text threads, subreddits & discussions open",
                    isEnabled = false,
                    blockMode = BlockMode.SCROLL_QUOTA.name,
                    maxSwipesPerSession = 6,
                    dailyTimeLimitMinutes = 15,
                    blockedCountTotal = 2
                )
            )
            dao.insertPlatformRules(defaultRules)
        }

        val existingSchedules = dao.getAllSchedulesOnce()
        if (existingSchedules.isEmpty()) {
            dao.insertSchedule(
                FocusScheduleEntity(
                    title = "Deep Work Morning",
                    startHour = 9,
                    startMinute = 0,
                    endHour = 17,
                    endMinute = 0,
                    daysCsv = "Mon,Tue,Wed,Thu,Fri",
                    isEnabled = true,
                    isStrictLocked = true
                )
            )
            dao.insertSchedule(
                FocusScheduleEntity(
                    title = "Night Sleep Guard",
                    startHour = 22,
                    startMinute = 30,
                    endHour = 7,
                    endMinute = 0,
                    daysCsv = "Mon,Tue,Wed,Thu,Fri,Sat,Sun",
                    isEnabled = true,
                    isStrictLocked = true
                )
            )

            val now = System.currentTimeMillis()
            dao.insertBlockEvent(
                BlockEventEntity(
                    platformId = "instagram_reels",
                    platformName = "Instagram Reels",
                    actionTaken = "Auto-Exited Reels Tab (Instant Exit)",
                    triggerNodeHint = "com.instagram.android:id/clips_viewer_view_pager",
                    minutesSavedEstimate = 5,
                    timestamp = now - 35 * 60_000L
                )
            )
            dao.insertBlockEvent(
                BlockEventEntity(
                    platformId = "youtube_shorts",
                    platformName = "YouTube Shorts",
                    actionTaken = "Intercepted Shorts Player Entry",
                    triggerNodeHint = "com.google.android.youtube:id/reel_watch_fragment_root",
                    minutesSavedEstimate = 4,
                    timestamp = now - 110 * 60_000L
                )
            )
            dao.insertBlockEvent(
                BlockEventEntity(
                    platformId = "tiktok",
                    platformName = "TikTok For You",
                    actionTaken = "Scroll Quota Reached (5/5 vertical swipes)",
                    triggerNodeHint = "com.zhiliaoapp.musically:id/viewpager",
                    minutesSavedEstimate = 6,
                    timestamp = now - 210 * 60_000L
                )
            )
        }
    }

    suspend fun togglePlatformEnabled(rule: PlatformRuleEntity, enabled: Boolean) {
        dao.updatePlatformRule(rule.copy(isEnabled = enabled))
    }

    suspend fun updatePlatformMode(
        rule: PlatformRuleEntity,
        mode: BlockMode,
        maxSwipes: Int
    ) {
        val coercedSwipes = maxSwipes.coerceIn(1, 25)
        dao.updatePlatformRule(
            rule.copy(
                blockMode = mode.name,
                maxSwipesPerSession = coercedSwipes
            )
        )
        sessionSwipeCounts[rule.platformId] = 0
    }

    suspend fun addFocusSchedule(
        title: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysCsv: String,
        isStrictLocked: Boolean
    ) {
        dao.insertSchedule(
            FocusScheduleEntity(
                title = title.trim().ifEmpty { "Focus Block" },
                startHour = startHour.coerceIn(0, 23),
                startMinute = startMinute.coerceIn(0, 59),
                endHour = endHour.coerceIn(0, 23),
                endMinute = endMinute.coerceIn(0, 59),
                daysCsv = daysCsv.ifEmpty { "Mon,Tue,Wed,Thu,Fri" },
                isEnabled = true,
                isStrictLocked = isStrictLocked
            )
        )
    }

    suspend fun toggleScheduleEnabled(schedule: FocusScheduleEntity, enabled: Boolean) {
        dao.updateSchedule(schedule.copy(isEnabled = enabled))
    }

    suspend fun deleteSchedule(scheduleId: Int) {
        dao.deleteScheduleById(scheduleId)
    }

    suspend fun clearBlockHistory() {
        dao.clearAllBlockEvents()
    }

    fun resetSessionSwipes(platformId: String) {
        sessionSwipeCounts[platformId] = 0
    }

    fun getSessionSwipeCount(platformId: String): Int {
        return sessionSwipeCounts[platformId] ?: 0
    }

    suspend fun isStrictScheduleLockedNow(): Boolean {
        val calendar = Calendar.getInstance()
        val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
        val currentMinute = calendar.get(Calendar.MINUTE)
        return dao.getAllSchedulesOnce().any {
            it.isEnabled && it.isStrictLocked && it.isCurrentlyActive(currentHour, currentMinute)
        }
    }

    suspend fun recordTaskLockGuardEvent(actionLabel: String, triggerHint: String) {
        dao.insertBlockEvent(
            BlockEventEntity(
                platformId = TASK_LOCK_GUARD_ID,
                platformName = "Task Lock Guard",
                actionTaken = actionLabel,
                triggerNodeHint = triggerHint,
                minutesSavedEstimate = 10,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    /**
     * Evaluates whether opening a social media application's home screen should be completely
     * blocked until the active Focus Task or strict-locked Quiet Hours window finishes.
     */
    suspend fun evaluateSocialAppLaunch(
        platformId: String,
        packageName: String,
        recordIfBlocked: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): InterceptionDecision {
        val config = preferencesManager.loadConfig()
        val rule = dao.getPlatformRuleById(platformId)
            ?: return InterceptionDecision(
                shouldBlock = false,
                platformId = platformId,
                platformName = platformId,
                reason = "Unmonitored social app",
                triggerNodeHint = packageName,
                currentSwipeCount = 0,
                maxSwipesAllowed = 0
            )

        if (!config.blockSocialHomeOnTask) {
            return InterceptionDecision(
                shouldBlock = false,
                platformId = rule.platformId,
                platformName = rule.platformName,
                reason = "Home screen lock disabled during tasks",
                triggerNodeHint = packageName,
                currentSwipeCount = 0,
                maxSwipesAllowed = rule.maxSwipesPerSession
            )
        }

        if (!rule.isEnabled) {
            return InterceptionDecision(
                shouldBlock = false,
                platformId = rule.platformId,
                platformName = rule.platformName,
                reason = "${rule.platformName} protection is toggled off",
                triggerNodeHint = packageName,
                currentSwipeCount = 0,
                maxSwipesAllowed = rule.maxSwipesPerSession
            )
        }

        val taskActive = config.isTaskTimerActive(nowMillis)
        val calendar = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val activeLockedSchedule = dao.getAllSchedulesOnce().firstOrNull {
            it.isEnabled &&
                it.isStrictLocked &&
                it.isCurrentlyActive(
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE)
                )
        }

        if (!taskActive && activeLockedSchedule == null) {
            return InterceptionDecision(
                shouldBlock = false,
                platformId = rule.platformId,
                platformName = rule.platformName,
                reason = "No active Focus Task or locked schedule",
                triggerNodeHint = packageName,
                currentSwipeCount = 0,
                maxSwipesAllowed = rule.maxSwipesPerSession
            )
        }

        val reason = if (taskActive) {
            val taskName = config.activeTaskTitle.ifBlank { "Focus Task" }
            val minsLeft = (config.remainingTaskSeconds(nowMillis) + 59) / 60
            "Blocked ${rule.platformName} home screen until \"$taskName\" finishes (${minsLeft}m left)"
        } else {
            "Blocked ${rule.platformName} home screen during \"${activeLockedSchedule?.title}\" (${activeLockedSchedule?.formattedTimeRange()})"
        }

        if (recordIfBlocked) {
            dao.incrementPlatformBlockedCount(rule.platformId)
            dao.insertBlockEvent(
                BlockEventEntity(
                    platformId = rule.platformId,
                    platformName = rule.platformName,
                    actionTaken = reason,
                    triggerNodeHint = "$packageName (Home Screen Lock)",
                    minutesSavedEstimate = 8,
                    timestamp = nowMillis
                )
            )
        }

        return InterceptionDecision(
            shouldBlock = true,
            platformId = rule.platformId,
            platformName = rule.platformName,
            reason = reason,
            triggerNodeHint = packageName,
            currentSwipeCount = 0,
            maxSwipesAllowed = 0,
            estimatedMinutesSaved = 8
        )
    }

    companion object {
        const val TASK_LOCK_GUARD_ID = "task_lock_guard"
    }

    /**
     * Core interception evaluator used both by [com.example.service.ReelBlockerAccessibilityService]
     * for live system-wide social media packages and by the in-app Test Lab Sandbox.
     */
    suspend fun evaluateReelScrollEvent(
        platformId: String,
        triggerNodeHint: String,
        isScrollAction: Boolean,
        recordIfBlocked: Boolean = true
    ): InterceptionDecision {
        val config = preferencesManager.loadConfig()
        val rule = dao.getPlatformRuleById(platformId)
            ?: return InterceptionDecision(
                shouldBlock = false,
                platformId = platformId,
                platformName = platformId,
                reason = "Unmonitored platform",
                triggerNodeHint = triggerNodeHint,
                currentSwipeCount = 0,
                maxSwipesAllowed = 5
            )

        if (!config.isMasterShieldEnabled) {
            return InterceptionDecision(
                shouldBlock = false,
                platformId = rule.platformId,
                platformName = rule.platformName,
                reason = "Master Scroll Shield is disabled",
                triggerNodeHint = triggerNodeHint,
                currentSwipeCount = sessionSwipeCounts[platformId] ?: 0,
                maxSwipesAllowed = rule.maxSwipesPerSession
            )
        }

        if (config.isCurrentlyPaused()) {
            return InterceptionDecision(
                shouldBlock = false,
                platformId = rule.platformId,
                platformName = rule.platformName,
                reason = "Shield paused for mindful break (${config.remainingPauseSeconds()}s left)",
                triggerNodeHint = triggerNodeHint,
                currentSwipeCount = sessionSwipeCounts[platformId] ?: 0,
                maxSwipesAllowed = rule.maxSwipesPerSession
            )
        }

        if (!rule.isEnabled) {
            return InterceptionDecision(
                shouldBlock = false,
                platformId = rule.platformId,
                platformName = rule.platformName,
                reason = "${rule.platformName} protection is toggled off",
                triggerNodeHint = triggerNodeHint,
                currentSwipeCount = sessionSwipeCounts[platformId] ?: 0,
                maxSwipesAllowed = rule.maxSwipesPerSession
            )
        }

        val mode = BlockMode.fromName(rule.blockMode)
        val updatedSwipes = if (isScrollAction) {
            (sessionSwipeCounts[platformId] ?: 0) + 1
        } else {
            (sessionSwipeCounts[platformId] ?: 0).coerceAtLeast(1)
        }
        sessionSwipeCounts[platformId] = updatedSwipes

        val calendar = Calendar.getInstance()
        val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
        val currentMinute = calendar.get(Calendar.MINUTE)
        val activeSchedule = dao.getAllSchedulesOnce().firstOrNull {
            it.isCurrentlyActive(currentHour, currentMinute)
        }

        val decision = when (mode) {
            BlockMode.INSTANT_BLOCK -> {
                InterceptionDecision(
                    shouldBlock = true,
                    platformId = rule.platformId,
                    platformName = rule.platformName,
                    reason = "Auto-Exited ${rule.platformName} (Instant Exit Rule)",
                    triggerNodeHint = triggerNodeHint,
                    currentSwipeCount = updatedSwipes,
                    maxSwipesAllowed = 0,
                    estimatedMinutesSaved = 5
                )
            }
            BlockMode.SCROLL_QUOTA -> {
                val exceeded = updatedSwipes >= rule.maxSwipesPerSession
                InterceptionDecision(
                    shouldBlock = exceeded,
                    platformId = rule.platformId,
                    platformName = rule.platformName,
                    reason = if (exceeded) {
                        "Scroll Quota Reached ($updatedSwipes/${rule.maxSwipesPerSession} vertical swipes)"
                    } else {
                        "Mindful Quota Active ($updatedSwipes/${rule.maxSwipesPerSession} swipes used)"
                    },
                    triggerNodeHint = triggerNodeHint,
                    currentSwipeCount = updatedSwipes,
                    maxSwipesAllowed = rule.maxSwipesPerSession,
                    estimatedMinutesSaved = 4
                )
            }
            BlockMode.SCHEDULE_ONLY -> {
                val blockedBySchedule = activeSchedule != null
                InterceptionDecision(
                    shouldBlock = blockedBySchedule,
                    platformId = rule.platformId,
                    platformName = rule.platformName,
                    reason = if (blockedBySchedule) {
                        "Blocked during '${activeSchedule?.title}' schedule"
                    } else {
                        "Allowed outside Focus Schedule windows"
                    },
                    triggerNodeHint = triggerNodeHint,
                    currentSwipeCount = updatedSwipes,
                    maxSwipesAllowed = rule.maxSwipesPerSession,
                    estimatedMinutesSaved = 5
                )
            }
        }

        if (decision.shouldBlock && recordIfBlocked) {
            sessionSwipeCounts[platformId] = 0
            dao.incrementPlatformBlockedCount(rule.platformId)
            dao.insertBlockEvent(
                BlockEventEntity(
                    platformId = rule.platformId,
                    platformName = rule.platformName,
                    actionTaken = decision.reason,
                    triggerNodeHint = triggerNodeHint,
                    minutesSavedEstimate = decision.estimatedMinutesSaved,
                    timestamp = System.currentTimeMillis()
                )
            )
        }

        return decision
    }
}
