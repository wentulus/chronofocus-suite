package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.AlarmEntity
import com.example.data.FixedChimeEntity
import com.example.data.IntervalReminderEntity
import com.example.data.RecurringTaskEntity
import com.example.data.ScheduleEventEntity
import com.example.lunar.LunarCalendarHelper
import java.util.Calendar
import java.util.TimeZone

object AlarmScheduler {

    const val EXTRA_EVENT_TYPE = "extra_event_type"
    const val EXTRA_EVENT_ID = "extra_event_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_VOICE_TEXT = "extra_voice_text"
    const val EXTRA_SOUND_TYPE = "extra_sound_type"
    const val EXTRA_SOUND_URI = "extra_sound_uri"
    const val EXTRA_SPEAK_CONTENT = "extra_speak_content"
    const val EXTRA_AUDIO_MODE = "extra_audio_mode"
    const val EXTRA_REPEAT_COUNT = "extra_repeat_count"
    const val EXTRA_IS_ALARM_CLASS = "extra_is_alarm_class"
    const val EXTRA_VIBRATE = "extra_vibrate"

    const val TYPE_ALARM = "alarm"
    const val TYPE_RECURRING_TASK = "recurring_task"
    const val TYPE_SCHEDULE_EVENT = "schedule_event"
    const val TYPE_FIXED_CHIME = "fixed_chime"
    const val TYPE_INTERVAL_REMINDER = "interval_reminder"
    const val TYPE_SNOOZE = "snooze"
    const val TYPE_COUNTDOWN = "countdown"

    private const val TASK_REQUEST_OFFSET = 100_000
    private const val SCHEDULE_REQUEST_OFFSET = 300_000
    private const val FIXED_CHIME_REQUEST_OFFSET = 500_000
    private const val INTERVAL_REQUEST_OFFSET = 700_000
    private const val SNOOZE_REQUEST_CODE = 900_001
    private const val COUNTDOWN_REQUEST_CODE = 900_002

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    fun computeNextAlarmTriggerMillis(
        hour: Int,
        minute: Int,
        repeatDaysMask: Int,
        customRepeatMinutes: Int = 0,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val candidate = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (customRepeatMinutes > 0) {
            while (candidate.timeInMillis <= nowMillis + 1000L) {
                candidate.add(Calendar.MINUTE, customRepeatMinutes)
            }
            return candidate.timeInMillis
        }

        if (repeatDaysMask == 0) {
            if (candidate.timeInMillis <= nowMillis + 1000L) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }

        for (offset in 0..7) {
            val probe = (candidate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            if (probe.timeInMillis <= nowMillis + 1000L) continue
            val dayBit = calendarDayToBit(probe.get(Calendar.DAY_OF_WEEK))
            if ((repeatDaysMask and dayBit) != 0) {
                return probe.timeInMillis
            }
        }
        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return candidate.timeInMillis
    }

    fun computeScheduleEventTriggerMillis(
        event: ScheduleEventEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val tz = if (!event.timezoneId.isNullOrBlank()) {
            TimeZone.getTimeZone(event.timezoneId)
        } else {
            TimeZone.getDefault()
        }

        if (event.repeatDaysMask != 0 &&
            event.repeatMode in listOf("WORKDAYS", "WEEKEND", "DAILY", "WEEKLY", "WEEKLY_DAYS")
        ) {
            return computeNextAlarmTriggerMillis(
                hour = event.hour,
                minute = event.minute,
                repeatDaysMask = event.repeatDaysMask,
                customRepeatMinutes = 0,
                nowMillis = nowMillis,
                timeZone = tz
            )
        }

        val cal = Calendar.getInstance(tz).apply {
            set(event.year, event.month - 1, event.day, event.hour, event.minute, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis > nowMillis + 1000L) {
            return cal.timeInMillis
        }

        return when (event.repeatMode) {
            "WORKDAYS", "WEEKEND", "DAILY", "WEEKLY_DAYS" -> {
                val mask = when (event.repeatMode) {
                    "WORKDAYS" -> 31
                    "WEEKEND" -> 96
                    else -> 127
                }
                computeNextAlarmTriggerMillis(event.hour, event.minute, mask, 0, nowMillis, tz)
            }
            "WEEKLY" -> {
                while (cal.timeInMillis <= nowMillis + 1000L) cal.add(Calendar.WEEK_OF_YEAR, 1)
                cal.timeInMillis
            }
            "MONTHLY" -> {
                while (cal.timeInMillis <= nowMillis + 1000L) cal.add(Calendar.MONTH, 1)
                cal.timeInMillis
            }
            "SOLAR_YEARLY" -> {
                while (cal.timeInMillis <= nowMillis + 1000L) cal.add(Calendar.YEAR, 1)
                cal.timeInMillis
            }
            "LUNAR_YEARLY" -> {
                val lm = if (event.lunarMonth > 0) event.lunarMonth else {
                    LunarCalendarHelper.getLunarInfo(event.year, event.month, event.day).lunarMonth
                }
                val ld = if (event.lunarDay > 0) event.lunarDay else {
                    LunarCalendarHelper.getLunarInfo(event.year, event.month, event.day).lunarDay
                }
                val (ny, nm, nd) = LunarCalendarHelper.findNextLunarBirthdayOccurrence(lm, ld, nowMillis)
                Calendar.getInstance(tz).apply {
                    set(ny, nm - 1, nd, event.hour, event.minute, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            "CUSTOM" -> {
                val mins = event.customRepeatMinutes.coerceAtLeast(1)
                while (cal.timeInMillis <= nowMillis + 1000L) cal.add(Calendar.MINUTE, mins)
                cal.timeInMillis
            }
            else -> cal.timeInMillis
        }
    }

    fun computeNextFixedChimeTriggerMillis(
        chime: FixedChimeEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val base = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val effectiveMask = if (chime.repeatDaysMask == 0) 127 else chime.repeatDaysMask
        val startH = chime.startHour.coerceIn(0, 23)
        val endH = chime.endHour.coerceIn(0, 23)
        val min = chime.minuteOfHour.coerceIn(0, 59)

        for (dayOffset in 0..8) {
            for (h in 0..23) {
                val inWindow = if (startH <= endH) {
                    h in startH..endH
                } else {
                    h >= startH || h <= endH
                }
                if (!inWindow) continue

                val probe = (base.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, min)
                }
                if (probe.timeInMillis <= nowMillis + 1000L) continue
                if (chime.repeatDaysMask == 0) {
                    return probe.timeInMillis
                }
                val bit = calendarDayToBit(probe.get(Calendar.DAY_OF_WEEK))
                if ((effectiveMask and bit) != 0) {
                    return probe.timeInMillis
                }
            }
        }
        return nowMillis + 3_600_000L
    }

    private fun calendarDayToBit(calDay: Int): Int {
        return when (calDay) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 4
            Calendar.THURSDAY -> 8
            Calendar.FRIDAY -> 16
            Calendar.SATURDAY -> 32
            Calendar.SUNDAY -> 64
            else -> 1
        }
    }

    fun scheduleAlarm(context: Context, alarm: AlarmEntity): Long? {
        if (!alarm.isEnabled) {
            cancelAlarm(context, alarm.id)
            return null
        }
        val triggerAt = computeNextAlarmTriggerMillis(
            alarm.hour,
            alarm.minute,
            alarm.repeatDaysMask,
            alarm.customRepeatMinutes
        )
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_TYPE, TYPE_ALARM)
            putExtra(EXTRA_EVENT_ID, alarm.id)
            putExtra(EXTRA_TITLE, String.format("%02d:%02d 闹钟", alarm.hour, alarm.minute))
            putExtra(EXTRA_VOICE_TEXT, alarm.label.ifBlank { "现在是${alarm.hour}点${alarm.minute}分，闹钟提醒时间到了" })
            putExtra(EXTRA_SOUND_TYPE, alarm.soundType)
            putExtra(EXTRA_SOUND_URI, alarm.soundUri)
            putExtra(EXTRA_AUDIO_MODE, alarm.audioMode)
            putExtra(EXTRA_REPEAT_COUNT, alarm.repeatCount)
            putExtra(EXTRA_IS_ALARM_CLASS, true)
            putExtra(EXTRA_SPEAK_CONTENT, alarm.audioMode != "SOUND_ONLY")
            putExtra(EXTRA_VIBRATE, alarm.vibrate)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarm.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, triggerAt, pi)
        return triggerAt
    }

    fun cancelAlarm(context: Context, alarmId: Long) {
        val intent = Intent(context, AlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            context.getSystemService(AlarmManager::class.java)?.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleScheduleEvent(context: Context, event: ScheduleEventEntity) {
        cancelScheduleEvent(context, event.id)
        if (!event.isEnabled) return
        val now = System.currentTimeMillis()
        val mainTrigger = computeScheduleEventTriggerMillis(event, now)
        if (mainTrigger <= now && event.repeatMode == "ONCE" && event.repeatDaysMask == 0) return

        val baseCode = SCHEDULE_REQUEST_OFFSET + (event.id.toInt() * 10)
        scheduleSingleEventNotification(
            context = context,
            requestCode = baseCode,
            triggerAtMillis = mainTrigger,
            event = event,
            prefixLabel = "日程提醒"
        )
    }

    private fun scheduleSingleEventNotification(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        event: ScheduleEventEntity,
        prefixLabel: String
    ) {
        val cleanTitle = event.title.trim()
        val displayTitle = cleanTitle.ifBlank { prefixLabel }
        val voice = if (cleanTitle.isBlank()) {
            "现在是${event.hour}点${event.minute}分，您有一项${prefixLabel}"
        } else {
            "$prefixLabel，$cleanTitle"
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_TYPE, TYPE_SCHEDULE_EVENT)
            putExtra(EXTRA_EVENT_ID, event.id)
            putExtra(EXTRA_TITLE, displayTitle)
            putExtra(EXTRA_VOICE_TEXT, voice)
            putExtra(EXTRA_SOUND_TYPE, event.soundType)
            putExtra(EXTRA_SOUND_URI, event.soundUri)
            putExtra(EXTRA_AUDIO_MODE, event.audioMode)
            putExtra(EXTRA_REPEAT_COUNT, event.repeatCount)
            putExtra(EXTRA_IS_ALARM_CLASS, true)
            putExtra(EXTRA_SPEAK_CONTENT, event.audioMode != "SOUND_ONLY")
            putExtra(EXTRA_VIBRATE, event.vibrate)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, triggerAtMillis, pi)
    }

    fun cancelScheduleEvent(context: Context, eventId: Long) {
        val baseCode = SCHEDULE_REQUEST_OFFSET + (eventId.toInt() * 10)
        val am = context.getSystemService(AlarmManager::class.java)
        for (offset in 0..3) {
            val pi = PendingIntent.getBroadcast(
                context,
                baseCode + offset,
                Intent(context, AlarmReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am?.cancel(pi)
                pi.cancel()
            }
        }
    }

    fun scheduleRecurringTask(context: Context, task: RecurringTaskEntity) {
        if (!task.isActive || task.nextTriggerAtMillis <= 0L) {
            cancelRecurringTask(context, task.id)
            return
        }
        val cleanTitle = task.title.trim()
        val voice = if (cleanTitle.isBlank()) {
            "现在是${task.startHour}点${task.startMinute}分，周期计划开始时间到了，每轮专注${task.workMinutes}分钟"
        } else {
            task.voiceMessage.ifBlank { "周期计划，$cleanTitle，开始时间到，建议开始${task.workMinutes}分钟专注" }
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_TYPE, TYPE_RECURRING_TASK)
            putExtra(EXTRA_EVENT_ID, task.id)
            putExtra(EXTRA_TITLE, cleanTitle.ifBlank { "周期计划" })
            putExtra(EXTRA_VOICE_TEXT, voice)
            putExtra(EXTRA_SOUND_TYPE, task.soundType)
            putExtra(EXTRA_SOUND_URI, task.soundUri)
            putExtra(EXTRA_AUDIO_MODE, task.audioMode)
            putExtra(EXTRA_REPEAT_COUNT, task.repeatCount.coerceAtLeast(0))
            putExtra(EXTRA_IS_ALARM_CLASS, false)
            putExtra(EXTRA_SPEAK_CONTENT, task.audioMode != "SOUND_ONLY")
            putExtra(EXTRA_VIBRATE, task.vibrate)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            TASK_REQUEST_OFFSET + task.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, task.nextTriggerAtMillis, pi)
    }

    fun cancelRecurringTask(context: Context, taskId: Long) {
        val intent = Intent(context, AlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            TASK_REQUEST_OFFSET + taskId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            context.getSystemService(AlarmManager::class.java)?.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleFixedChime(context: Context, chime: FixedChimeEntity): Long? {
        if (!chime.isEnabled) {
            cancelFixedChime(context, chime.id)
            return null
        }
        val triggerAt = computeNextFixedChimeTriggerMillis(chime)
        val cal = Calendar.getInstance().apply { timeInMillis = triggerAt }
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        val timeDesc = if (m == 0) "${h}点整" else "${h}点${m}分"

        val cleanTitle = chime.title.trim()
        val displayTitle = cleanTitle.ifBlank { "定点报时" }
        val voiceText = if (cleanTitle.isBlank()) "定点报时，现在是$timeDesc" else "$cleanTitle，现在是$timeDesc"

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_TYPE, TYPE_FIXED_CHIME)
            putExtra(EXTRA_EVENT_ID, chime.id)
            putExtra(EXTRA_TITLE, "$displayTitle · ${String.format("%02d:%02d", h, m)}")
            putExtra(EXTRA_VOICE_TEXT, voiceText)
            putExtra(EXTRA_SOUND_TYPE, chime.soundType)
            putExtra(EXTRA_SOUND_URI, chime.soundUri)
            putExtra(EXTRA_AUDIO_MODE, chime.audioMode)
            putExtra(EXTRA_REPEAT_COUNT, chime.repeatCount)
            putExtra(EXTRA_IS_ALARM_CLASS, false)
            putExtra(EXTRA_SPEAK_CONTENT, chime.audioMode != "SOUND_ONLY")
            putExtra(EXTRA_VIBRATE, chime.vibrate)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            FIXED_CHIME_REQUEST_OFFSET + chime.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, triggerAt, pi)
        return triggerAt
    }

    fun cancelFixedChime(context: Context, chimeId: Long) {
        val pi = PendingIntent.getBroadcast(
            context,
            FIXED_CHIME_REQUEST_OFFSET + chimeId.toInt(),
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            context.getSystemService(AlarmManager::class.java)?.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleIntervalReminder(context: Context, reminder: IntervalReminderEntity) {
        if (!reminder.isEnabled || reminder.nextTriggerAtMillis <= 0L) {
            cancelIntervalReminder(context, reminder.id)
            return
        }
        val cleanTitle = reminder.title.trim()
        val displayTitle = cleanTitle.ifBlank { "间隔提醒" }
        val occ = reminder.completedOccurrences + 1
        val voiceText = if (cleanTitle.isBlank()) {
            "已过去${reminder.intervalMinutes}分钟，第${occ}次间隔提醒"
        } else {
            "$cleanTitle，第${occ}次间隔提醒"
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_TYPE, TYPE_INTERVAL_REMINDER)
            putExtra(EXTRA_EVENT_ID, reminder.id)
            putExtra(EXTRA_TITLE, "$displayTitle · 每${reminder.intervalMinutes}分")
            putExtra(EXTRA_VOICE_TEXT, voiceText)
            putExtra(EXTRA_SOUND_TYPE, reminder.soundType)
            putExtra(EXTRA_SOUND_URI, reminder.soundUri)
            putExtra(EXTRA_AUDIO_MODE, reminder.audioMode)
            putExtra(EXTRA_REPEAT_COUNT, reminder.repeatCount)
            putExtra(EXTRA_IS_ALARM_CLASS, false)
            putExtra(EXTRA_SPEAK_CONTENT, reminder.audioMode != "SOUND_ONLY")
            putExtra(EXTRA_VIBRATE, reminder.vibrate)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            INTERVAL_REQUEST_OFFSET + reminder.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, reminder.nextTriggerAtMillis, pi)
    }

    fun cancelIntervalReminder(context: Context, reminderId: Long) {
        val pi = PendingIntent.getBroadcast(
            context,
            INTERVAL_REQUEST_OFFSET + reminderId.toInt(),
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            context.getSystemService(AlarmManager::class.java)?.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleSnooze(
        context: Context,
        title: String,
        voiceText: String,
        soundType: String,
        soundUri: String?,
        audioMode: String,
        repeatCount: Int,
        vibrate: Boolean,
        delayMinutes: Int = 5
    ) {
        val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_TYPE, TYPE_SNOOZE)
            putExtra(EXTRA_EVENT_ID, -1L)
            putExtra(EXTRA_TITLE, "$title (稍后提醒)")
            putExtra(EXTRA_VOICE_TEXT, voiceText)
            putExtra(EXTRA_SOUND_TYPE, soundType)
            putExtra(EXTRA_SOUND_URI, soundUri)
            putExtra(EXTRA_AUDIO_MODE, audioMode)
            putExtra(EXTRA_REPEAT_COUNT, repeatCount)
            putExtra(EXTRA_IS_ALARM_CLASS, true)
            putExtra(EXTRA_SPEAK_CONTENT, audioMode != "SOUND_ONLY")
            putExtra(EXTRA_VIBRATE, vibrate)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, triggerAt, pi)
    }

    fun scheduleCountdownAlarm(
        context: Context,
        triggerAtMillis: Long,
        label: String,
        soundType: String,
        soundUri: String?,
        audioMode: String,
        repeatCount: Int,
        vibrate: Boolean
    ) {
        val cleanLabel = label.trim()
        val safeTitle = cleanLabel.ifBlank { "倒计时结束" }
        val voice = if (cleanLabel.isBlank()) "倒计时已结束" else "${cleanLabel}倒计时时间到了"
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_TYPE, TYPE_COUNTDOWN)
            putExtra(EXTRA_EVENT_ID, -2L)
            putExtra(EXTRA_TITLE, if (cleanLabel.isBlank()) safeTitle else "$cleanLabel · 倒计时结束")
            putExtra(EXTRA_VOICE_TEXT, voice)
            putExtra(EXTRA_SOUND_TYPE, soundType)
            putExtra(EXTRA_SOUND_URI, soundUri)
            putExtra(EXTRA_AUDIO_MODE, audioMode)
            putExtra(EXTRA_REPEAT_COUNT, repeatCount)
            putExtra(EXTRA_IS_ALARM_CLASS, true)
            putExtra(EXTRA_SPEAK_CONTENT, audioMode != "SOUND_ONLY")
            putExtra(EXTRA_VIBRATE, vibrate)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            COUNTDOWN_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(context, triggerAtMillis, pi)
    }

    fun cancelCountdownAlarm(context: Context) {
        val pi = PendingIntent.getBroadcast(
            context,
            COUNTDOWN_REQUEST_CODE,
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            context.getSystemService(AlarmManager::class.java)?.cancel(pi)
            pi.cancel()
        }
    }

    private fun scheduleExactOrFallback(
        context: Context,
        triggerAtMillis: Long,
        operation: PendingIntent
    ) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val showIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (canScheduleExactAlarms(context)) {
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            am.setAlarmClock(info, operation)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }
}

