package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReelShieldDao {

    @Query("SELECT * FROM platform_rules ORDER BY platformName ASC")
    fun observePlatformRules(): Flow<List<PlatformRuleEntity>>

    @Query("SELECT * FROM platform_rules")
    suspend fun getAllPlatformRulesOnce(): List<PlatformRuleEntity>

    @Query("SELECT * FROM platform_rules WHERE platformId = :platformId LIMIT 1")
    suspend fun getPlatformRuleById(platformId: String): PlatformRuleEntity?

    @Query("SELECT * FROM platform_rules WHERE packageName = :packageName LIMIT 1")
    suspend fun getPlatformRuleByPackage(packageName: String): PlatformRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlatformRules(rules: List<PlatformRuleEntity>)

    @Update
    suspend fun updatePlatformRule(rule: PlatformRuleEntity)

    @Query("UPDATE platform_rules SET blockedCountTotal = blockedCountTotal + 1 WHERE platformId = :platformId")
    suspend fun incrementPlatformBlockedCount(platformId: String)

    @Query("SELECT * FROM focus_schedules ORDER BY startHour ASC, startMinute ASC")
    fun observeFocusSchedules(): Flow<List<FocusScheduleEntity>>

    @Query("SELECT * FROM focus_schedules")
    suspend fun getAllSchedulesOnce(): List<FocusScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: FocusScheduleEntity): Long

    @Update
    suspend fun updateSchedule(schedule: FocusScheduleEntity)

    @Query("DELETE FROM focus_schedules WHERE id = :scheduleId")
    suspend fun deleteScheduleById(scheduleId: Int)

    @Query("SELECT * FROM block_events ORDER BY timestamp DESC")
    fun observeBlockEvents(): Flow<List<BlockEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlockEvent(event: BlockEventEntity): Long

    @Query("DELETE FROM block_events")
    suspend fun clearAllBlockEvents()
}
