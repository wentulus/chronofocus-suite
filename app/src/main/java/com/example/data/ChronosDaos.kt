package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC")
    fun observeAlarms(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE isEnabled = 1")
    suspend fun getEnabledAlarms(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    suspend fun getAlarmById(id: Long): AlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: AlarmEntity): Long

    @Update
    suspend fun updateAlarm(alarm: AlarmEntity)

    @Delete
    suspend fun deleteAlarm(alarm: AlarmEntity)
}

@Dao
interface ScheduleEventDao {
    @Query("SELECT * FROM schedule_events ORDER BY year ASC, month ASC, day ASC, hour ASC, minute ASC")
    fun observeAllSchedules(): Flow<List<ScheduleEventEntity>>

    @Query("SELECT * FROM schedule_events WHERE isEnabled = 1")
    suspend fun getEnabledSchedules(): List<ScheduleEventEntity>

    @Query("SELECT * FROM schedule_events WHERE id = :id LIMIT 1")
    suspend fun getScheduleById(id: Long): ScheduleEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(event: ScheduleEventEntity): Long

    @Update
    suspend fun updateSchedule(event: ScheduleEventEntity)

    @Delete
    suspend fun deleteSchedule(event: ScheduleEventEntity)
}

@Dao
interface WorldCityDao {
    @Query("SELECT * FROM world_cities ORDER BY createdAt ASC")
    fun observeCities(): Flow<List<WorldCityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCity(city: WorldCityEntity): Long

    @Delete
    suspend fun deleteCity(city: WorldCityEntity)
}

@Dao
interface RecurringTaskDao {
    @Query("SELECT * FROM recurring_tasks ORDER BY isActive DESC, createdAt DESC")
    fun observeTasks(): Flow<List<RecurringTaskEntity>>

    @Query("SELECT * FROM recurring_tasks WHERE isActive = 1")
    suspend fun getActiveTasks(): List<RecurringTaskEntity>

    @Query("SELECT * FROM recurring_tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskById(id: Long): RecurringTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: RecurringTaskEntity): Long

    @Update
    suspend fun updateTask(task: RecurringTaskEntity)

    @Delete
    suspend fun deleteTask(task: RecurringTaskEntity)
}

@Dao
interface PlanExecutionDao {
    @Query("SELECT * FROM plan_executions ORDER BY timestampMillis DESC")
    fun observeExecutions(): Flow<List<PlanExecutionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExecution(exec: PlanExecutionEntity): Long

    @Query("DELETE FROM plan_executions")
    suspend fun clearAll()
}

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_sessions ORDER BY startedAtMillis DESC")
    fun observeSessions(): Flow<List<FocusSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: FocusSessionEntity): Long

    @Query("DELETE FROM focus_sessions")
    suspend fun clearAll()
}

@Dao
interface FixedChimeDao {
    @Query("SELECT * FROM fixed_chimes ORDER BY createdAt ASC")
    fun observeFixedChimes(): Flow<List<FixedChimeEntity>>

    @Query("SELECT * FROM fixed_chimes WHERE isEnabled = 1")
    suspend fun getEnabledFixedChimes(): List<FixedChimeEntity>

    @Query("SELECT * FROM fixed_chimes WHERE id = :id LIMIT 1")
    suspend fun getFixedChimeById(id: Long): FixedChimeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFixedChime(chime: FixedChimeEntity): Long

    @Update
    suspend fun updateFixedChime(chime: FixedChimeEntity)

    @Delete
    suspend fun deleteFixedChime(chime: FixedChimeEntity)
}

@Dao
interface IntervalReminderDao {
    @Query("SELECT * FROM interval_reminders ORDER BY isEnabled DESC, createdAt ASC")
    fun observeIntervalReminders(): Flow<List<IntervalReminderEntity>>

    @Query("SELECT * FROM interval_reminders WHERE isEnabled = 1")
    suspend fun getEnabledIntervalReminders(): List<IntervalReminderEntity>

    @Query("SELECT * FROM interval_reminders WHERE id = :id LIMIT 1")
    suspend fun getIntervalReminderById(id: Long): IntervalReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIntervalReminder(reminder: IntervalReminderEntity): Long

    @Update
    suspend fun updateIntervalReminder(reminder: IntervalReminderEntity)

    @Delete
    suspend fun deleteIntervalReminder(reminder: IntervalReminderEntity)
}

@Dao
interface RssFeedDao {
    @Query("SELECT * FROM rss_feeds ORDER BY createdAt DESC")
    fun observeFeeds(): Flow<List<RssFeedEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeed(feed: RssFeedEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFeeds(feeds: List<RssFeedEntity>): List<Long>

    @Delete
    suspend fun deleteFeed(feed: RssFeedEntity)
}
