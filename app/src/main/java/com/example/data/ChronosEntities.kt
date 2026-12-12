package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String,
    val isEnabled: Boolean = true,
    /** Bitmask for weekday repeats: Mon=1..Sun=64. 0 = One-time (unless customRepeatMinutes > 0). */
    val repeatDaysMask: Int = 0,
    val repeatMode: String = "ONCE", // ONCE, WORKDAYS, WEEKEND, DAILY, WEEKLY_DAYS, CUSTOM
    val customRepeatMinutes: Int = 0,
    val soundType: String = "CLASSIC",
    val soundUri: String? = null,
    val soundDisplayName: String? = null,
    val audioMode: String = "SOUND_ONLY", // SOUND_ONLY, VOICE_ONLY, ALTERNATING
    val repeatCount: Int = 0, // 0 = 循环 (alarm class default), 1..10 = exact cycles
    val speakContent: Boolean = false,
    val vibrate: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "schedule_events")
data class ScheduleEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
    val hour: Int = 8,
    val minute: Int = 0,
    /** ONCE, WORKDAYS, WEEKEND, DAILY, WEEKLY_DAYS, MONTHLY, SOLAR_YEARLY, LUNAR_YEARLY, CUSTOM */
    val repeatMode: String = "ONCE",
    val repeatDaysMask: Int = 0,
    val customRepeatMinutes: Int = 0,
    /** Kept at 0 for simplified reminder-only schedules */
    val reminderMask: Int = 0,
    val soundType: String = "CHIME",
    val soundUri: String? = null,
    val soundDisplayName: String? = null,
    val audioMode: String = "SOUND_ONLY",
    val repeatCount: Int = 0, // Alarm class default = 循环
    val speakContent: Boolean = false,
    val vibrate: Boolean = true,
    val isEnabled: Boolean = true,
    /** Non-null if attached to an international city timezone */
    val cityId: Long? = null,
    val timezoneId: String? = null,
    val lunarMonth: Int = 0,
    val lunarDay: Int = 0,
    val lunarLeap: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "world_cities")
data class WorldCityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cityName: String,
    val countryName: String,
    val timezoneId: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recurring_tasks")
data class RecurringTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val voiceMessage: String,
    val startHour: Int = 8,
    val startMinute: Int = 0,
    val workMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val rounds: Int = 4,
    val intervalSeconds: Int = 25 * 60,
    /** 0 = infinite loop; > 0 = total rounds */
    val totalRepeats: Int = 4,
    val completedRepeats: Int = 0,
    val repeatDaysMask: Int = 127,
    val repeatMode: String = "DAILY",
    val customRepeatMinutes: Int = 0,
    val isActive: Boolean = false,
    val nextTriggerAtMillis: Long = 0L,
    val soundType: String = "CHIME",
    val soundUri: String? = null,
    val soundDisplayName: String? = null,
    val audioMode: String = "SOUND_ONLY",
    val repeatCount: Int = 1, // Normal class default = 1次
    val speakContent: Boolean = false,
    val vibrate: Boolean = false,
    val selfDisciplineMode: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "fixed_chimes")
data class FixedChimeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val minuteOfHour: Int = 0,
    val startHour: Int = 0,
    val endHour: Int = 23,
    val repeatDaysMask: Int = 127,
    val repeatMode: String = "DAILY",
    val soundType: String = "CHIME",
    val soundUri: String? = null,
    val soundDisplayName: String? = null,
    val audioMode: String = "SOUND_ONLY",
    val vibrate: Boolean = false,
    val repeatCount: Int = 1, // Normal class default = 1次
    val isEnabled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "interval_reminders")
data class IntervalReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val intervalMinutes: Int = 30,
    /** 0 = 无限次; > 0 = 最多生效几次 */
    val maxOccurrences: Int = 0,
    val completedOccurrences: Int = 0,
    val repeatDaysMask: Int = 127,
    val repeatMode: String = "DAILY",
    val soundType: String = "CHIME",
    val soundUri: String? = null,
    val soundDisplayName: String? = null,
    val audioMode: String = "SOUND_ONLY",
    val vibrate: Boolean = false,
    val repeatCount: Int = 1, // Normal class default = 1次
    val isEnabled: Boolean = false,
    val nextTriggerAtMillis: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "plan_executions")
data class PlanExecutionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val planTitle: String,
    val durationMinutes: Int,
    val completed: Boolean = true,
    val timestampMillis: Long = System.currentTimeMillis(),
    val dateKey: String
)

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tag: String,
    val plannedMinutes: Int,
    val actualSeconds: Int,
    val completed: Boolean,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val dateKey: String,
    val hourOfDay: Int
)

@Entity(tableName = "rss_feeds")
data class RssFeedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val category: String = "精选",
    val createdAt: Long = System.currentTimeMillis()
)

