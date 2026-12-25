package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.BlockMode
import com.example.data.ReelShieldRepository
import com.example.data.ShieldPreferencesManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.util.Calendar
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: ReelShieldRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = ShieldPreferencesManager(context)
        prefs.setMasterShieldEnabled(true)
        repository = ReelShieldRepository(db.reelShieldDao(), prefs)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `read app name string from context`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("ReelShield", appName)
    }

    @Test
    fun `evaluateReelScrollEvent blocks instant exit and enforces scroll quota`() = runTest {
        repository.ensureSeedData()

        // Instagram Reels is seeded with INSTANT_BLOCK
        val igDecision = repository.evaluateReelScrollEvent(
            platformId = "instagram_reels",
            triggerNodeHint = "clips_viewer_view_pager",
            isScrollAction = false
        )
        assertTrue(igDecision.shouldBlock)

        // TikTok is seeded with SCROLL_QUOTA of 5 swipes
        val tiktokRule = db.reelShieldDao().getPlatformRuleById("tiktok")!!
        repository.updatePlatformMode(tiktokRule, BlockMode.SCROLL_QUOTA, maxSwipes = 2)

        val firstSwipe = repository.evaluateReelScrollEvent(
            platformId = "tiktok",
            triggerNodeHint = "viewpager",
            isScrollAction = true
        )
        assertFalse(firstSwipe.shouldBlock)

        val secondSwipe = repository.evaluateReelScrollEvent(
            platformId = "tiktok",
            triggerNodeHint = "viewpager",
            isScrollAction = true
        )
        assertTrue(secondSwipe.shouldBlock)
    }

    @Test
    fun `startFocusTaskLock enforces active lock and overrides pause until cleared`() {
        val prefs = ShieldPreferencesManager(context)
        val now = 1_700_000_000_000L

        // Pause first, then start a locked focus task
        prefs.pauseProtectionForMinutes(5, nowMillis = now)
        assertTrue(prefs.loadConfig().isCurrentlyPaused(nowMillis = now))

        prefs.startFocusTaskLock(
            title = "Exam Prep",
            durationMinutes = 30,
            preventUninstall = true,
            preventClose = true,
            nowMillis = now
        )

        val lockedConfig = prefs.loadConfig()
        assertTrue(lockedConfig.isTaskTimerActive(nowMillis = now))
        assertTrue(lockedConfig.isAnyTaskLockActive(nowMillis = now))
        assertFalse(lockedConfig.isCurrentlyPaused(nowMillis = now))
        assertEquals("Exam Prep", lockedConfig.activeTaskTitle)
        assertEquals(1800, lockedConfig.remainingTaskSeconds(nowMillis = now))
        assertTrue(lockedConfig.isMasterShieldEnabled)
        assertTrue(lockedConfig.preventUninstallOnTask)
        assertTrue(lockedConfig.preventCloseOnTask)

        // Clearing releases the lock
        prefs.clearFocusTaskLock()
        val clearedConfig = prefs.loadConfig()
        assertFalse(clearedConfig.isTaskTimerActive(nowMillis = now))
        assertFalse(clearedConfig.isAnyTaskLockActive(nowMillis = now))
        assertEquals(0, clearedConfig.remainingTaskSeconds(nowMillis = now))
    }

    @Test
    fun `recordTaskLockGuardEvent persists task_lock_guard event`() = runTest {
        repository.recordTaskLockGuardEvent(
            actionLabel = "Blocked Uninstall Attempt",
            triggerHint = "com.android.settings"
        )

        val events = db.reelShieldDao().observeBlockEvents().first()
        assertEquals(1, events.size)
        val guardEvent = events.first()
        assertEquals(ReelShieldRepository.TASK_LOCK_GUARD_ID, guardEvent.platformId)
        assertEquals("Task Lock Guard", guardEvent.platformName)
        assertEquals("Blocked Uninstall Attempt", guardEvent.actionTaken)
        assertEquals("com.android.settings", guardEvent.triggerNodeHint)
    }

    @Test
    fun `evaluateSocialAppLaunch blocks home screen only while task lock or strict schedule is active`() = runTest {
        repository.ensureSeedData()
        val prefs = ShieldPreferencesManager(context)
        // 19:00 is outside seeded locked schedules (09:00-17:00 and 22:30-07:00)
        val offScheduleTime = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 19, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val inScheduleTime = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Idle and outside locked schedules: home screen is allowed
        val idleDecision = repository.evaluateSocialAppLaunch(
            platformId = "instagram_reels",
            packageName = "com.instagram.android",
            nowMillis = offScheduleTime
        )
        assertFalse(idleDecision.shouldBlock)

        // Inside strict-locked schedule ("Deep Work Morning" 09:00-17:00): blocked automatically
        val scheduleBlockedDecision = repository.evaluateSocialAppLaunch(
            platformId = "instagram_reels",
            packageName = "com.instagram.android",
            nowMillis = inScheduleTime
        )
        assertTrue(scheduleBlockedDecision.shouldBlock)
        assertTrue(scheduleBlockedDecision.reason.contains("Deep Work Morning"))

        // Start locked task with blockSocialHome = true
        prefs.startFocusTaskLock(
            title = "Math Homework",
            durationMinutes = 45,
            preventUninstall = true,
            preventClose = true,
            blockSocialHome = true,
            nowMillis = offScheduleTime
        )
        val blockedDecision = repository.evaluateSocialAppLaunch(
            platformId = "instagram_reels",
            packageName = "com.instagram.android",
            nowMillis = offScheduleTime
        )
        assertTrue(blockedDecision.shouldBlock)
        assertTrue(blockedDecision.reason.contains("Math Homework"))

        // Verify block event was persisted
        val events = db.reelShieldDao().observeBlockEvents().first()
        assertTrue(events.any { it.triggerNodeHint.contains("Home Screen Lock") })

        // Turning off home screen toggle allows opening home screen
        prefs.setBlockSocialHomeOnTask(false)
        val toggleOffDecision = repository.evaluateSocialAppLaunch(
            platformId = "instagram_reels",
            packageName = "com.instagram.android",
            nowMillis = offScheduleTime
        )
        assertFalse(toggleOffDecision.shouldBlock)

        // Re-enable toggle, then expire task -> allowed again outside schedules
        prefs.setBlockSocialHomeOnTask(true)
        val afterTimerDecision = repository.evaluateSocialAppLaunch(
            platformId = "instagram_reels",
            packageName = "com.instagram.android",
            nowMillis = offScheduleTime + 46 * 60_000L
        )
        assertFalse(afterTimerDecision.shouldBlock)
    }

    @Test
    fun `startFocusTaskLock supports custom hours and minutes clamped to 24 hours`() {
        val prefs = ShieldPreferencesManager(context)
        val now = 1_700_000_000_000L

        prefs.startFocusTaskLock(
            title = "Custom Session",
            durationMinutes = 95,
            preventUninstall = true,
            preventClose = true,
            blockSocialHome = true,
            nowMillis = now
        )
        val customConfig = prefs.loadConfig()
        assertEquals(95, customConfig.activeTaskTotalMinutes)
        assertEquals(95 * 60, customConfig.remainingTaskSeconds(nowMillis = now))

        prefs.startFocusTaskLock(
            title = "All Day",
            durationMinutes = 2000,
            preventUninstall = true,
            preventClose = true,
            blockSocialHome = true,
            nowMillis = now
        )
        val clampedConfig = prefs.loadConfig()
        assertEquals(1440, clampedConfig.activeTaskTotalMinutes)
    }
}
