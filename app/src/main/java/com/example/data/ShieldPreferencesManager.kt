package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ShieldConfigState(
    val isMasterShieldEnabled: Boolean = true,
    val isStrictFrictionEnabled: Boolean = true,
    val isHapticFeedbackEnabled: Boolean = true,
    val pauseUntilEpochMillis: Long = 0L,
    val mindfulMantra: String = "I choose deep focus over endless scrolling",
    val breathDurationSeconds: Int = 10,
    val isDarkTheme: Boolean = true,
    // Strict Task Lock (Anti-Uninstall & Anti-Close) state
    val activeTaskTitle: String = "",
    val activeTaskEndEpochMillis: Long = 0L,
    val activeTaskTotalMinutes: Int = 0,
    val preventUninstallOnTask: Boolean = true,
    val preventCloseOnTask: Boolean = true,
    val blockSocialHomeOnTask: Boolean = true,
    val hasActiveLockedScheduleFlag: Boolean = false
) {
    fun isCurrentlyPaused(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return !isTaskTimerActive(nowMillis) && pauseUntilEpochMillis > nowMillis
    }

    fun remainingPauseSeconds(nowMillis: Long = System.currentTimeMillis()): Int {
        if (!isCurrentlyPaused(nowMillis)) return 0
        return ((pauseUntilEpochMillis - nowMillis) / 1000L).toInt().coerceAtLeast(0)
    }

    fun isTaskTimerActive(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return activeTaskEndEpochMillis > nowMillis
    }

    fun remainingTaskSeconds(nowMillis: Long = System.currentTimeMillis()): Int {
        if (!isTaskTimerActive(nowMillis)) return 0
        return ((activeTaskEndEpochMillis - nowMillis) / 1000L).toInt().coerceAtLeast(0)
    }

    fun isAnyTaskLockActive(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return isTaskTimerActive(nowMillis) || hasActiveLockedScheduleFlag
    }
}

class ShieldPreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configFlow = MutableStateFlow(loadConfig())
    val configFlow: StateFlow<ShieldConfigState> = _configFlow.asStateFlow()

    fun loadConfig(): ShieldConfigState {
        return ShieldConfigState(
            isMasterShieldEnabled = prefs.getBoolean(KEY_MASTER_ENABLED, true),
            isStrictFrictionEnabled = prefs.getBoolean(KEY_STRICT_FRICTION, true),
            isHapticFeedbackEnabled = prefs.getBoolean(KEY_HAPTIC_ENABLED, true),
            pauseUntilEpochMillis = prefs.getLong(KEY_PAUSE_UNTIL, 0L),
            mindfulMantra = prefs.getString(
                KEY_MINDFUL_MANTRA,
                "I choose deep focus over endless scrolling"
            ) ?: "I choose deep focus over endless scrolling",
            breathDurationSeconds = prefs.getInt(KEY_BREATH_SECONDS, 10),
            isDarkTheme = prefs.getBoolean(KEY_DARK_THEME, true),
            activeTaskTitle = prefs.getString(KEY_ACTIVE_TASK_TITLE, "") ?: "",
            activeTaskEndEpochMillis = prefs.getLong(KEY_ACTIVE_TASK_END, 0L),
            activeTaskTotalMinutes = prefs.getInt(KEY_ACTIVE_TASK_TOTAL_MINS, 0),
            preventUninstallOnTask = prefs.getBoolean(KEY_PREVENT_UNINSTALL, true),
            preventCloseOnTask = prefs.getBoolean(KEY_PREVENT_CLOSE, true),
            blockSocialHomeOnTask = prefs.getBoolean(KEY_BLOCK_SOCIAL_HOME, true),
            hasActiveLockedScheduleFlag = prefs.getBoolean(KEY_HAS_LOCKED_SCHEDULE, false)
        )
    }

    fun setMasterShieldEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MASTER_ENABLED, enabled).apply()
        if (enabled) {
            prefs.edit().putLong(KEY_PAUSE_UNTIL, 0L).apply()
        }
        _configFlow.value = loadConfig()
    }

    fun setStrictFrictionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STRICT_FRICTION, enabled).apply()
        _configFlow.value = loadConfig()
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply()
        _configFlow.value = loadConfig()
    }

    fun setMindfulMantra(mantra: String) {
        val cleaned = mantra.trim().ifEmpty { "I choose deep focus over endless scrolling" }
        prefs.edit().putString(KEY_MINDFUL_MANTRA, cleaned).apply()
        _configFlow.value = loadConfig()
    }

    fun setBreathDurationSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_BREATH_SECONDS, seconds.coerceIn(5, 30)).apply()
        _configFlow.value = loadConfig()
    }

    fun setDarkTheme(isDark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, isDark).apply()
        _configFlow.value = loadConfig()
    }

    fun pauseProtectionForMinutes(minutes: Int, nowMillis: Long = System.currentTimeMillis()) {
        val until = nowMillis + minutes * 60_000L
        prefs.edit().putLong(KEY_PAUSE_UNTIL, until).apply()
        _configFlow.value = loadConfig()
    }

    fun resumeProtectionImmediately() {
        prefs.edit().putLong(KEY_PAUSE_UNTIL, 0L).apply()
        _configFlow.value = loadConfig()
    }

    fun startFocusTaskLock(
        title: String,
        durationMinutes: Int,
        preventUninstall: Boolean,
        preventClose: Boolean,
        blockSocialHome: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val cleanTitle = title.trim().ifEmpty { "Deep Focus Task" }
        val cleanMinutes = durationMinutes.coerceIn(1, 1440)
        val endMillis = nowMillis + cleanMinutes * 60_000L
        prefs.edit()
            .putBoolean(KEY_MASTER_ENABLED, true)
            .putLong(KEY_PAUSE_UNTIL, 0L)
            .putString(KEY_ACTIVE_TASK_TITLE, cleanTitle)
            .putLong(KEY_ACTIVE_TASK_END, endMillis)
            .putInt(KEY_ACTIVE_TASK_TOTAL_MINS, cleanMinutes)
            .putBoolean(KEY_PREVENT_UNINSTALL, preventUninstall)
            .putBoolean(KEY_PREVENT_CLOSE, preventClose)
            .putBoolean(KEY_BLOCK_SOCIAL_HOME, blockSocialHome)
            .apply()
        _configFlow.value = loadConfig()
    }

    fun clearFocusTaskLock() {
        prefs.edit()
            .putString(KEY_ACTIVE_TASK_TITLE, "")
            .putLong(KEY_ACTIVE_TASK_END, 0L)
            .putInt(KEY_ACTIVE_TASK_TOTAL_MINS, 0)
            .apply()
        _configFlow.value = loadConfig()
    }

    fun setPreventUninstallOnTask(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PREVENT_UNINSTALL, enabled).apply()
        _configFlow.value = loadConfig()
    }

    fun setPreventCloseOnTask(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PREVENT_CLOSE, enabled).apply()
        _configFlow.value = loadConfig()
    }

    fun setBlockSocialHomeOnTask(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_SOCIAL_HOME, enabled).apply()
        _configFlow.value = loadConfig()
    }

    fun setHasActiveLockedScheduleFlag(active: Boolean) {
        if (prefs.getBoolean(KEY_HAS_LOCKED_SCHEDULE, false) == active) return
        prefs.edit().putBoolean(KEY_HAS_LOCKED_SCHEDULE, active).apply()
        _configFlow.value = loadConfig()
    }

    companion object {
        private const val PREFS_NAME = "reel_shield_prefs"
        private const val KEY_MASTER_ENABLED = "master_enabled"
        private const val KEY_STRICT_FRICTION = "strict_friction"
        private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        private const val KEY_PAUSE_UNTIL = "pause_until_millis"
        private const val KEY_MINDFUL_MANTRA = "mindful_mantra"
        private const val KEY_BREATH_SECONDS = "breath_seconds"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_ACTIVE_TASK_TITLE = "active_task_title"
        private const val KEY_ACTIVE_TASK_END = "active_task_end_millis"
        private const val KEY_ACTIVE_TASK_TOTAL_MINS = "active_task_total_mins"
        private const val KEY_PREVENT_UNINSTALL = "prevent_uninstall_on_task"
        private const val KEY_PREVENT_CLOSE = "prevent_close_on_task"
        private const val KEY_BLOCK_SOCIAL_HOME = "block_social_home_on_task"
        private const val KEY_HAS_LOCKED_SCHEDULE = "has_active_locked_schedule"
    }
}
