package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.BlockEventEntity
import com.example.data.BlockMode
import com.example.data.FocusScheduleEntity
import com.example.data.PlatformRuleEntity
import com.example.data.ReelShieldRepository
import com.example.data.ShieldConfigState
import com.example.data.ShieldPreferencesManager
import com.example.service.ReelBlockerAccessibilityService
import com.example.service.ReelShieldDeviceAdminReceiver
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

enum class AppDestination(val routeId: String) {
    SHIELD_DASHBOARD("shield_dashboard"),
    ANALYTICS_LOG("analytics_log")
}

data class ReelShieldUiState(
    val config: ShieldConfigState = ShieldConfigState(),
    val isAccessibilityServiceEnabled: Boolean = false,
    val isDeviceAdminActive: Boolean = false,
    val platformRules: List<PlatformRuleEntity> = emptyList(),
    val focusSchedules: List<FocusScheduleEntity> = emptyList(),
    val blockEvents: List<BlockEventEntity> = emptyList(),
    val remainingPauseSeconds: Int = 0,
    val remainingTaskSeconds: Int = 0,
    val isTaskTimerActive: Boolean = false,
    val activeLockedSchedule: FocusScheduleEntity? = null,
    val isTaskLockActiveNow: Boolean = false,
    val blockedUninstallAttempts: Int = 0,
    val totalReelsBlocked: Int = 0,
    val totalMinutesReclaimed: Int = 0,
    val activePlatformsCount: Int = 0
)

class ReelShieldViewModel(
    private val repository: ReelShieldRepository
) : ViewModel() {

    private val _currentDestination = MutableStateFlow(AppDestination.SHIELD_DASHBOARD)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _isAccessibilityEnabled = MutableStateFlow(false)
    private val _isDeviceAdminActive = MutableStateFlow(false)
    private val _nowTickerMillis = MutableStateFlow(System.currentTimeMillis())

    private val _showMindfulPauseDialog = MutableStateFlow(false)
    val showMindfulPauseDialog: StateFlow<Boolean> = _showMindfulPauseDialog.asStateFlow()

    private val _showAddScheduleDialog = MutableStateFlow(false)
    val showAddScheduleDialog: StateFlow<Boolean> = _showAddScheduleDialog.asStateFlow()

    private val _showStartTaskDialog = MutableStateFlow(false)
    val showStartTaskDialog: StateFlow<Boolean> = _showStartTaskDialog.asStateFlow()

    private val _showEmergencyUnlockDialog = MutableStateFlow(false)
    val showEmergencyUnlockDialog: StateFlow<Boolean> = _showEmergencyUnlockDialog.asStateFlow()

    private val _lockFeedbackMessage = MutableStateFlow<String?>(null)
    val lockFeedbackMessage: StateFlow<String?> = _lockFeedbackMessage.asStateFlow()

    private val _systemStatus = combine(
        _isAccessibilityEnabled,
        _isDeviceAdminActive,
        _nowTickerMillis
    ) { acc, admin, tick -> Triple(acc, admin, tick) }

    val uiState: StateFlow<ReelShieldUiState> = combine(
        repository.preferencesManager.configFlow,
        repository.platformRules,
        repository.focusSchedules,
        repository.blockEvents,
        _systemStatus
    ) { config, rules, schedules, events, (isAccEnabled, isAdminActive, nowMillis) ->
        val totalBlockedFromRules = rules.sumOf { it.blockedCountTotal }
        val totalBlocked = maxOf(totalBlockedFromRules, events.size)
        val minutesFromEvents = events.sumOf { it.minutesSavedEstimate }
        val totalMinutes = maxOf(minutesFromEvents, totalBlocked * 4)

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val activeLockedSchedule = schedules.firstOrNull {
            it.isEnabled && it.isStrictLocked && it.isCurrentlyActive(hour, minute)
        }
        val taskTimerActive = config.isTaskTimerActive(nowMillis)
        val remainingTaskSecs = config.remainingTaskSeconds(nowMillis)
        val isTaskLockActiveNow = taskTimerActive || activeLockedSchedule != null

        // Keep persisted flag synced for background AccessibilityService checks
        repository.preferencesManager.setHasActiveLockedScheduleFlag(activeLockedSchedule != null)

        val blockedTamperAttempts = events.count {
            it.platformId == ReelShieldRepository.TASK_LOCK_GUARD_ID
        }

        ReelShieldUiState(
            config = config,
            isAccessibilityServiceEnabled = isAccEnabled,
            isDeviceAdminActive = isAdminActive,
            platformRules = rules,
            focusSchedules = schedules,
            blockEvents = events,
            remainingPauseSeconds = config.remainingPauseSeconds(nowMillis),
            remainingTaskSeconds = remainingTaskSecs,
            isTaskTimerActive = taskTimerActive,
            activeLockedSchedule = activeLockedSchedule,
            isTaskLockActiveNow = isTaskLockActiveNow,
            blockedUninstallAttempts = blockedTamperAttempts,
            totalReelsBlocked = totalBlocked,
            totalMinutesReclaimed = totalMinutes,
            activePlatformsCount = rules.count { it.isEnabled }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReelShieldUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeedData()
        }
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _nowTickerMillis.value = now
                // Cleanly clear expired task timer once complete
                val cfg = repository.preferencesManager.loadConfig()
                if (cfg.activeTaskEndEpochMillis > 0L && now >= cfg.activeTaskEndEpochMillis) {
                    val finishedTitle = cfg.activeTaskTitle.ifBlank { "Focus Task" }
                    repository.preferencesManager.clearFocusTaskLock()
                    _lockFeedbackMessage.value = "Task \"$finishedTitle\" complete! All locks released."
                }
                delay(1000L)
            }
        }
    }

    fun navigateTo(destination: AppDestination) {
        _currentDestination.value = destination
    }

    fun refreshSystemProtectionStatus(context: Context) {
        _isAccessibilityEnabled.value =
            ReelBlockerAccessibilityService.isAccessibilityServiceEnabled(context)
        _isDeviceAdminActive.value =
            ReelShieldDeviceAdminReceiver.isAdminActive(context)
    }

    fun clearLockFeedbackMessage() {
        _lockFeedbackMessage.value = null
    }

    fun notifyLockedActionBlocked(message: String) {
        _lockFeedbackMessage.value = message
    }

    fun setMasterShieldEnabled(enabled: Boolean) {
        if (!enabled && uiState.value.isTaskLockActiveNow) {
            _lockFeedbackMessage.value =
                "Shield stays ON while your task is running. Finish the task or use Emergency Unlock."
            return
        }
        repository.preferencesManager.setMasterShieldEnabled(enabled)
    }

    fun setDarkTheme(isDark: Boolean) {
        repository.preferencesManager.setDarkTheme(isDark)
    }

    fun requestMindfulPause() {
        if (uiState.value.isTaskLockActiveNow) {
            _lockFeedbackMessage.value =
                "Pause is locked during an active Focus Task."
            return
        }
        val cfg = repository.preferencesManager.loadConfig()
        if (cfg.isStrictFrictionEnabled) {
            _showMindfulPauseDialog.value = true
        } else {
            repository.preferencesManager.pauseProtectionForMinutes(5)
            _nowTickerMillis.value = System.currentTimeMillis()
        }
    }

    fun dismissMindfulPauseDialog() {
        _showMindfulPauseDialog.value = false
    }

    fun confirmMindfulPause(minutes: Int) {
        if (uiState.value.isTaskLockActiveNow) {
            _showMindfulPauseDialog.value = false
            _lockFeedbackMessage.value = "Cannot pause while a Focus Task is active."
            return
        }
        repository.preferencesManager.pauseProtectionForMinutes(minutes)
        _nowTickerMillis.value = System.currentTimeMillis()
        _showMindfulPauseDialog.value = false
    }

    fun resumeShieldImmediately() {
        repository.preferencesManager.resumeProtectionImmediately()
        _nowTickerMillis.value = System.currentTimeMillis()
    }

    // --- Focus Task Lock ---
    fun openStartTaskDialog() {
        _showStartTaskDialog.value = true
    }

    fun dismissStartTaskDialog() {
        _showStartTaskDialog.value = false
    }

    fun startFocusTask(
        title: String,
        durationMinutes: Int,
        preventUninstall: Boolean,
        preventClose: Boolean,
        blockSocialHome: Boolean = true
    ) {
        repository.preferencesManager.startFocusTaskLock(
            title = title,
            durationMinutes = durationMinutes,
            preventUninstall = preventUninstall,
            preventClose = preventClose,
            blockSocialHome = blockSocialHome
        )
        _nowTickerMillis.value = System.currentTimeMillis()
        _showStartTaskDialog.value = false
        val hrs = durationMinutes / 60
        val mins = durationMinutes % 60
        val formatted = when {
            hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
            hrs > 0 -> "${hrs}h"
            else -> "${mins}m"
        }
        _lockFeedbackMessage.value = if (blockSocialHome) {
            "Focus Task started ($formatted). Social apps & uninstall are locked."
        } else {
            "Focus Task started ($formatted). Uninstall & closing are locked."
        }
    }

    fun openEmergencyUnlockDialog() {
        _showEmergencyUnlockDialog.value = true
    }

    fun dismissEmergencyUnlockDialog() {
        _showEmergencyUnlockDialog.value = false
    }

    fun confirmEmergencyUnlock() {
        repository.preferencesManager.clearFocusTaskLock()
        _showEmergencyUnlockDialog.value = false
        _nowTickerMillis.value = System.currentTimeMillis()
        _lockFeedbackMessage.value = "Task unlocked early. All restrictions released."
    }

    fun togglePlatformRule(rule: PlatformRuleEntity, enabled: Boolean) {
        if (!enabled && uiState.value.isTaskLockActiveNow) {
            _lockFeedbackMessage.value =
                "Cannot turn off ${rule.platformName} while a Focus Task is active."
            return
        }
        viewModelScope.launch {
            repository.togglePlatformEnabled(rule, enabled)
        }
    }

    fun updatePlatformBlockMode(rule: PlatformRuleEntity, mode: BlockMode, maxSwipes: Int) {
        viewModelScope.launch {
            repository.updatePlatformMode(rule, mode, maxSwipes)
        }
    }

    fun openAddScheduleDialog() {
        _showAddScheduleDialog.value = true
    }

    fun dismissAddScheduleDialog() {
        _showAddScheduleDialog.value = false
    }

    fun addSchedule(
        title: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysCsv: String,
        isStrictLocked: Boolean
    ) {
        viewModelScope.launch {
            repository.addFocusSchedule(
                title = title,
                startHour = startHour,
                startMinute = startMinute,
                endHour = endHour,
                endMinute = endMinute,
                daysCsv = daysCsv,
                isStrictLocked = isStrictLocked
            )
            _showAddScheduleDialog.value = false
            if (isStrictLocked) {
                _lockFeedbackMessage.value = "Quiet Hours \"$title\" saved with lock protection."
            }
        }
    }

    fun toggleSchedule(schedule: FocusScheduleEntity, enabled: Boolean) {
        if (!enabled && schedule.isStrictLocked && uiState.value.activeLockedSchedule?.id == schedule.id) {
            _lockFeedbackMessage.value =
                "\"${schedule.title}\" is active and locked until its window ends."
            return
        }
        viewModelScope.launch {
            repository.toggleScheduleEnabled(schedule, enabled)
        }
    }

    fun deleteSchedule(scheduleId: Int) {
        if (uiState.value.activeLockedSchedule?.id == scheduleId) {
            _lockFeedbackMessage.value =
                "Cannot delete an active locked schedule until it ends."
            return
        }
        viewModelScope.launch {
            repository.deleteSchedule(scheduleId)
        }
    }

    fun clearInterceptionHistory() {
        viewModelScope.launch {
            repository.clearBlockHistory()
        }
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appContext = context.applicationContext
                    val db = AppDatabase.getInstance(appContext)
                    val prefs = ShieldPreferencesManager(appContext)
                    val repo = ReelShieldRepository(db.reelShieldDao(), prefs)
                    return ReelShieldViewModel(repo) as T
                }
            }
    }
}
