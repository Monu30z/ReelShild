package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class BlockMode(val label: String, val badgeText: String, val description: String) {
    INSTANT_BLOCK(
        label = "Instant Exit",
        badgeText = "Zero Tolerance",
        description = "Immediately triggers Back navigation the moment a Reel or Shorts player opens."
    ),
    SCROLL_QUOTA(
        label = "Scroll Quota",
        badgeText = "Mindful Cap",
        description = "Allows a set number of vertical swipes per session before intercepting endless scrolling."
    ),
    SCHEDULE_ONLY(
        label = "Schedule Only",
        badgeText = "Time Window",
        description = "Blocks short-form feeds only when an active Focus Schedule window is running."
    );

    companion object {
        fun fromName(value: String): BlockMode =
            entries.firstOrNull { it.name == value } ?: INSTANT_BLOCK
    }
}

@Entity(tableName = "platform_rules")
data class PlatformRuleEntity(
    @PrimaryKey val platformId: String,
    val platformName: String,
    val packageName: String,
    val featureLabel: String,
    val keepsSafeDescription: String,
    val isEnabled: Boolean,
    val blockMode: String = BlockMode.INSTANT_BLOCK.name,
    val maxSwipesPerSession: Int = 5,
    val dailyTimeLimitMinutes: Int = 15,
    val blockedCountTotal: Int = 0
)

@Entity(tableName = "focus_schedules")
data class FocusScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val daysCsv: String,
    val isEnabled: Boolean = true,
    val isStrictLocked: Boolean = false
) {
    fun formattedTimeRange(): String {
        return "%02d:%02d – %02d:%02d".format(startHour, startMinute, endHour, endMinute)
    }

    fun isCurrentlyActive(currentHour: Int, currentMinute: Int): Boolean {
        if (!isEnabled) return false
        val nowMinutes = currentHour * 60 + currentMinute
        val startMinutes = startHour * 60 + startMinute
        val endMinutes = endHour * 60 + endMinute
        return if (startMinutes <= endMinutes) {
            nowMinutes in startMinutes..endMinutes
        } else {
            // Overnight schedule (e.g., 22:30 to 07:00)
            nowMinutes >= startMinutes || nowMinutes <= endMinutes
        }
    }
}

@Entity(tableName = "block_events")
data class BlockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platformId: String,
    val platformName: String,
    val actionTaken: String,
    val triggerNodeHint: String,
    val minutesSavedEstimate: Int,
    val timestamp: Long = System.currentTimeMillis()
)
