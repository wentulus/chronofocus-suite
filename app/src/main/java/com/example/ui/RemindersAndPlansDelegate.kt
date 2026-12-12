package com.example.ui

import android.content.Context
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.AlarmEntity
import com.example.data.ChronosRepository
import com.example.data.FixedChimeEntity
import com.example.data.IntervalReminderEntity
import com.example.data.PlanExecutionEntity
import com.example.data.RecurringTaskEntity
import com.example.data.ScheduleEventEntity
import com.example.data.WorldCityEntity
import com.example.lunar.LunarCalendarHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class RemindersAndPlansDelegate(
    private val context: Context,
    private val repo: ChronosRepository,
    private val scope: CoroutineScope
) {
    // --- Alarms ---
    fun saveAlarm(
        existingId: Long = 0L,
        hour: Int,
        minute: Int,
        label: String,
        repeatMask: Int,
        repeatMode: String,
        customRepeatMinutes: Int,
        soundType: AlarmSoundType,
        soundUri: String?,
        soundDisplayName: String?,
        audioMode: ReminderAudioMode,
        repeatCount: Int,
        vibrate: Boolean
    ) {
        scope.launch {
            val entity = AlarmEntity(
                id = existingId,
                hour = hour,
                minute = minute,
                label = label.trim(),
                isEnabled = true,
                repeatDaysMask = repeatMask,
                repeatMode = repeatMode,
                customRepeatMinutes = customRepeatMinutes,
                soundType = soundType.name,
                soundUri = soundUri,
                soundDisplayName = soundDisplayName,
                audioMode = audioMode.name,
                repeatCount = repeatCount.coerceIn(0, 10),
                speakContent = audioMode != ReminderAudioMode.SOUND_ONLY,
                vibrate = vibrate
            )
            if (existingId > 0L) {
                repo.updateAlarm(entity)
                AlarmScheduler.scheduleAlarm(context, entity)
            } else {
                val savedId = repo.saveAlarm(entity)
                AlarmScheduler.scheduleAlarm(context, entity.copy(id = savedId))
            }
        }
    }

    fun toggleAlarm(alarm: AlarmEntity) {
        scope.launch {
            val updated = alarm.copy(isEnabled = !alarm.isEnabled)
            repo.updateAlarm(updated)
            if (updated.isEnabled) AlarmScheduler.scheduleAlarm(context, updated)
            else AlarmScheduler.cancelAlarm(context, updated.id)
        }
    }

    fun deleteAlarm(alarm: AlarmEntity) {
        scope.launch {
            AlarmScheduler.cancelAlarm(context, alarm.id)
            repo.deleteAlarm(alarm)
        }
    }

    // --- Schedules & World Cities ---
    fun saveScheduleEvent(
        existingId: Long = 0L,
        title: String,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        repeatMode: String,
        repeatDaysMask: Int,
        customRepeatMinutes: Int,
        soundType: AlarmSoundType,
        soundUri: String?,
        soundDisplayName: String?,
        audioMode: ReminderAudioMode,
        repeatCount: Int,
        vibrate: Boolean,
        cityId: Long? = null,
        timezoneId: String? = null
    ) {
        scope.launch {
            val lunar = LunarCalendarHelper.getLunarInfo(year, month, day, hour)
            val event = ScheduleEventEntity(
                id = existingId,
                title = title.trim(),
                year = year,
                month = month,
                day = day,
                hour = hour,
                minute = minute,
                repeatMode = repeatMode,
                repeatDaysMask = repeatDaysMask,
                customRepeatMinutes = customRepeatMinutes,
                reminderMask = 0,
                soundType = soundType.name,
                soundUri = soundUri,
                soundDisplayName = soundDisplayName,
                audioMode = audioMode.name,
                repeatCount = repeatCount.coerceIn(0, 10),
                speakContent = audioMode != ReminderAudioMode.SOUND_ONLY,
                vibrate = vibrate,
                isEnabled = true,
                cityId = cityId,
                timezoneId = timezoneId,
                lunarMonth = lunar.lunarMonth,
                lunarDay = lunar.lunarDay,
                lunarLeap = lunar.isLeapMonth
            )
            if (existingId > 0L) {
                repo.updateSchedule(event)
                AlarmScheduler.scheduleScheduleEvent(context, event)
            } else {
                val id = repo.saveSchedule(event)
                AlarmScheduler.scheduleScheduleEvent(context, event.copy(id = id))
            }
        }
    }

    fun toggleSchedule(event: ScheduleEventEntity) {
        scope.launch {
            val updated = event.copy(isEnabled = !event.isEnabled)
            repo.updateSchedule(updated)
            if (updated.isEnabled) AlarmScheduler.scheduleScheduleEvent(context, updated)
            else AlarmScheduler.cancelScheduleEvent(context, updated.id)
        }
    }

    fun deleteSchedule(event: ScheduleEventEntity) {
        scope.launch {
            AlarmScheduler.cancelScheduleEvent(context, event.id)
            repo.deleteSchedule(event)
        }
    }

    fun addWorldCity(preset: WorldCityPreset) {
        scope.launch {
            repo.addWorldCity(
                WorldCityEntity(
                    cityName = preset.cityName,
                    countryName = preset.countryName,
                    timezoneId = preset.timezoneId
                )
            )
        }
    }

    fun deleteWorldCity(city: WorldCityEntity, schedules: List<ScheduleEventEntity>) {
        scope.launch {
            schedules.filter { it.cityId == city.id }.forEach {
                AlarmScheduler.cancelScheduleEvent(context, it.id)
                repo.deleteSchedule(it)
            }
            repo.deleteWorldCity(city)
        }
    }

    // --- Fixed Chimes ---
    fun saveFixedChime(
        existingId: Long = 0L,
        title: String,
        minuteOfHour: Int,
        startHour: Int,
        endHour: Int,
        repeatDaysMask: Int,
        repeatMode: String,
        soundType: AlarmSoundType,
        soundUri: String?,
        soundDisplayName: String?,
        audioMode: ReminderAudioMode,
        repeatCount: Int,
        vibrate: Boolean
    ) {
        scope.launch {
            val chime = FixedChimeEntity(
                id = existingId,
                title = title.trim(),
                minuteOfHour = minuteOfHour.coerceIn(0, 59),
                startHour = startHour.coerceIn(0, 23),
                endHour = endHour.coerceIn(0, 23),
                repeatDaysMask = repeatDaysMask,
                repeatMode = repeatMode,
                soundType = soundType.name,
                soundUri = soundUri,
                soundDisplayName = soundDisplayName,
                audioMode = audioMode.name,
                vibrate = vibrate,
                repeatCount = repeatCount.coerceIn(0, 10),
                isEnabled = true
            )
            if (existingId > 0L) {
                repo.updateFixedChime(chime)
                AlarmScheduler.scheduleFixedChime(context, chime)
            } else {
                val id = repo.saveFixedChime(chime)
                AlarmScheduler.scheduleFixedChime(context, chime.copy(id = id))
            }
        }
    }

    fun toggleFixedChime(chime: FixedChimeEntity) {
        scope.launch {
            val updated = chime.copy(isEnabled = !chime.isEnabled)
            repo.updateFixedChime(updated)
            if (updated.isEnabled) AlarmScheduler.scheduleFixedChime(context, updated)
            else AlarmScheduler.cancelFixedChime(context, updated.id)
        }
    }

    fun deleteFixedChime(chime: FixedChimeEntity) {
        scope.launch {
            AlarmScheduler.cancelFixedChime(context, chime.id)
            repo.deleteFixedChime(chime)
        }
    }

    // --- Interval Reminders ---
    fun saveIntervalReminder(
        existingId: Long = 0L,
        title: String,
        intervalMinutes: Int,
        maxOccurrences: Int,
        repeatDaysMask: Int,
        repeatMode: String,
        soundType: AlarmSoundType,
        soundUri: String?,
        soundDisplayName: String?,
        audioMode: ReminderAudioMode,
        repeatCount: Int,
        vibrate: Boolean
    ) {
        scope.launch {
            val safeMins = intervalMinutes.coerceAtLeast(1)
            val reminder = IntervalReminderEntity(
                id = existingId,
                title = title.trim(),
                intervalMinutes = safeMins,
                maxOccurrences = maxOccurrences.coerceAtLeast(0),
                completedOccurrences = 0,
                repeatDaysMask = repeatDaysMask,
                repeatMode = repeatMode,
                soundType = soundType.name,
                soundUri = soundUri,
                soundDisplayName = soundDisplayName,
                audioMode = audioMode.name,
                vibrate = vibrate,
                repeatCount = repeatCount.coerceIn(0, 10),
                isEnabled = true,
                nextTriggerAtMillis = System.currentTimeMillis() + safeMins * 60_000L
            )
            if (existingId > 0L) {
                repo.updateIntervalReminder(reminder)
                AlarmScheduler.scheduleIntervalReminder(context, reminder)
            } else {
                val id = repo.saveIntervalReminder(reminder)
                AlarmScheduler.scheduleIntervalReminder(context, reminder.copy(id = id))
            }
        }
    }

    fun toggleIntervalReminder(reminder: IntervalReminderEntity) {
        scope.launch {
            if (reminder.isEnabled) {
                val disabled = reminder.copy(isEnabled = false, nextTriggerAtMillis = 0L)
                repo.updateIntervalReminder(disabled)
                AlarmScheduler.cancelIntervalReminder(context, disabled.id)
            } else {
                val resetDone = if (reminder.maxOccurrences > 0 && reminder.completedOccurrences >= reminder.maxOccurrences) {
                    0
                } else reminder.completedOccurrences
                val enabled = reminder.copy(
                    isEnabled = true,
                    completedOccurrences = resetDone,
                    nextTriggerAtMillis = System.currentTimeMillis() + reminder.intervalMinutes.coerceAtLeast(1) * 60_000L
                )
                repo.updateIntervalReminder(enabled)
                AlarmScheduler.scheduleIntervalReminder(context, enabled)
            }
        }
    }

    fun deleteIntervalReminder(reminder: IntervalReminderEntity) {
        scope.launch {
            AlarmScheduler.cancelIntervalReminder(context, reminder.id)
            repo.deleteIntervalReminder(reminder)
        }
    }

    // --- Recurring Plans ---
    fun saveRecurringPlan(
        existingId: Long = 0L,
        title: String,
        startHour: Int,
        startMinute: Int,
        workMinutes: Int,
        breakMinutes: Int,
        longBreakMinutes: Int = 15,
        rounds: Int,
        repeatDaysMask: Int,
        repeatMode: String,
        customRepeatMinutes: Int,
        soundType: AlarmSoundType,
        soundUri: String?,
        soundDisplayName: String?,
        audioMode: ReminderAudioMode,
        repeatCount: Int,
        vibrate: Boolean,
        selfDisciplineMode: Boolean = false
    ) {
        scope.launch {
            val cleanTitle = title.trim()
            val prevCompleted = if (existingId > 0L) {
                repo.getTaskById(existingId)?.completedRepeats ?: 0
            } else 0
            val intervalSec = (workMinutes + breakMinutes).coerceAtLeast(1) * 60
            val firstTrigger = AlarmScheduler.computeNextAlarmTriggerMillis(
                hour = startHour,
                minute = startMinute,
                repeatDaysMask = repeatDaysMask,
                customRepeatMinutes = if (repeatMode == "CUSTOM") customRepeatMinutes else 0
            )
            val task = RecurringTaskEntity(
                id = existingId,
                title = cleanTitle,
                voiceMessage = if (cleanTitle.isBlank()) "" else "周期计划，$cleanTitle，专注${workMinutes}分钟，短休${breakMinutes}分钟",
                startHour = startHour,
                startMinute = startMinute,
                workMinutes = workMinutes.coerceAtLeast(1),
                breakMinutes = breakMinutes.coerceAtLeast(0),
                longBreakMinutes = longBreakMinutes.coerceAtLeast(1),
                rounds = rounds.coerceAtLeast(1),
                intervalSeconds = intervalSec,
                totalRepeats = 0,
                completedRepeats = prevCompleted,
                repeatDaysMask = repeatDaysMask,
                repeatMode = repeatMode,
                customRepeatMinutes = customRepeatMinutes,
                isActive = true,
                nextTriggerAtMillis = firstTrigger,
                soundType = soundType.name,
                soundUri = soundUri,
                soundDisplayName = soundDisplayName,
                audioMode = audioMode.name,
                repeatCount = repeatCount.coerceIn(0, 10),
                speakContent = audioMode != ReminderAudioMode.SOUND_ONLY,
                vibrate = vibrate,
                selfDisciplineMode = selfDisciplineMode
            )
            if (existingId > 0L) {
                repo.updateTask(task)
                AlarmScheduler.scheduleRecurringTask(context, task)
            } else {
                val id = repo.saveTask(task)
                AlarmScheduler.scheduleRecurringTask(context, task.copy(id = id))
            }
        }
    }

    fun toggleRecurringTask(task: RecurringTaskEntity) {
        scope.launch {
            val now = System.currentTimeMillis()
            if (task.isActive) {
                val paused = task.copy(isActive = false, nextTriggerAtMillis = 0L)
                repo.updateTask(paused)
                AlarmScheduler.cancelRecurringTask(context, paused.id)
            } else {
                val resetCompleted = if (task.totalRepeats > 0 && task.completedRepeats >= task.totalRepeats) 0 else task.completedRepeats
                val nextTrigger = AlarmScheduler.computeNextAlarmTriggerMillis(
                    hour = task.startHour,
                    minute = task.startMinute,
                    repeatDaysMask = task.repeatDaysMask,
                    customRepeatMinutes = if (task.repeatMode == "CUSTOM") task.customRepeatMinutes else 0,
                    nowMillis = now
                )
                val resumed = task.copy(
                    isActive = true,
                    completedRepeats = resetCompleted,
                    nextTriggerAtMillis = nextTrigger
                )
                repo.updateTask(resumed)
                AlarmScheduler.scheduleRecurringTask(context, resumed)
            }
        }
    }

    fun completeOnePlanRoundNow(task: RecurringTaskEntity) {
        scope.launch {
            val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            repo.recordPlanExecution(
                PlanExecutionEntity(
                    planId = task.id,
                    planTitle = task.title.ifBlank { "周期计划" },
                    durationMinutes = task.workMinutes.coerceAtLeast(1),
                    completed = true,
                    dateKey = dateKey
                )
            )
            val nextCount = task.completedRepeats + 1
            val alignedNext = if (task.isActive) {
                AlarmScheduler.computeNextAlarmTriggerMillis(
                    hour = task.startHour,
                    minute = task.startMinute,
                    repeatDaysMask = task.repeatDaysMask,
                    customRepeatMinutes = if (task.repeatMode == "CUSTOM") task.customRepeatMinutes else 0
                )
            } else 0L
            val updated = task.copy(
                completedRepeats = nextCount,
                nextTriggerAtMillis = alignedNext
            )
            repo.updateTask(updated)
            if (updated.isActive) AlarmScheduler.scheduleRecurringTask(context, updated)
            else AlarmScheduler.cancelRecurringTask(context, updated.id)
        }
    }

    fun deleteRecurringTask(task: RecurringTaskEntity) {
        scope.launch {
            AlarmScheduler.cancelRecurringTask(context, task.id)
            repo.deleteTask(task)
        }
    }

    fun clearPlanExecutions() {
        scope.launch { repo.clearPlanExecutions() }
    }

    fun rescheduleAllEnabledOnTimezoneChange() {
        scope.launch {
            val now = System.currentTimeMillis()
            repo.getEnabledAlarms().forEach { alarm ->
                AlarmScheduler.scheduleAlarm(context, alarm)
            }
            repo.getEnabledSchedules().forEach { ev ->
                AlarmScheduler.scheduleScheduleEvent(context, ev)
            }
            repo.getEnabledFixedChimes().forEach { chime ->
                AlarmScheduler.scheduleFixedChime(context, chime)
            }
            repo.getActiveTasks().forEach { task ->
                val customMins = if (task.repeatMode == "CUSTOM") task.customRepeatMinutes else 0
                val alignedNext = if (customMins == 0) {
                    AlarmScheduler.computeNextAlarmTriggerMillis(
                        hour = task.startHour,
                        minute = task.startMinute,
                        repeatDaysMask = task.repeatDaysMask,
                        customRepeatMinutes = 0,
                        nowMillis = now
                    )
                } else {
                    task.nextTriggerAtMillis
                }
                val updated = if (alignedNext != task.nextTriggerAtMillis && alignedNext > 0L) {
                    task.copy(nextTriggerAtMillis = alignedNext).also { repo.updateTask(it) }
                } else {
                    task
                }
                AlarmScheduler.scheduleRecurringTask(context, updated)
            }
        }
    }
}
