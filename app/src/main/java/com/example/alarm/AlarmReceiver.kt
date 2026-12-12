package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.ChronosApplication
import com.example.audio.AppMuteState
import com.example.data.PlanExecutionEntity
import com.example.service.AlarmPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pm = context.getSystemService(PowerManager::class.java)
        val wakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "ChronosClock:ReceiverWakeLock"
        )?.apply { acquire(15_000L) }

        val eventType = intent.getStringExtra(AlarmScheduler.EXTRA_EVENT_TYPE) ?: AlarmScheduler.TYPE_ALARM
        val eventId = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, -1L)
        val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: "天枢提醒"
        val voiceText = intent.getStringExtra(AlarmScheduler.EXTRA_VOICE_TEXT) ?: title
        val soundType = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND_TYPE) ?: "CLASSIC"
        val soundUri = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND_URI)
        val speakContent = intent.getBooleanExtra(AlarmScheduler.EXTRA_SPEAK_CONTENT, false)
        val defaultAlarmClass = eventType == AlarmScheduler.TYPE_ALARM ||
            eventType == AlarmScheduler.TYPE_SCHEDULE_EVENT ||
            eventType == AlarmScheduler.TYPE_SNOOZE ||
            eventType == AlarmScheduler.TYPE_COUNTDOWN
        val isAlarmClass = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_ALARM_CLASS, defaultAlarmClass)
        val audioMode = intent.getStringExtra(AlarmScheduler.EXTRA_AUDIO_MODE)
            ?: if (speakContent) "ALTERNATING" else "SOUND_ONLY"
        val repeatCount = intent.getIntExtra(
            AlarmScheduler.EXTRA_REPEAT_COUNT,
            if (isAlarmClass) 0 else 1
        )
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)

        val serviceIntent = Intent(context, AlarmPlaybackService::class.java).apply {
            action = AlarmPlaybackService.ACTION_START_ALARM
            putExtra(AlarmScheduler.EXTRA_EVENT_TYPE, eventType)
            putExtra(AlarmScheduler.EXTRA_EVENT_ID, eventId)
            putExtra(AlarmScheduler.EXTRA_TITLE, title)
            putExtra(AlarmScheduler.EXTRA_VOICE_TEXT, voiceText)
            putExtra(AlarmScheduler.EXTRA_SOUND_TYPE, soundType)
            putExtra(AlarmScheduler.EXTRA_SOUND_URI, soundUri)
            putExtra(AlarmScheduler.EXTRA_AUDIO_MODE, audioMode)
            putExtra(AlarmScheduler.EXTRA_REPEAT_COUNT, repeatCount)
            putExtra(AlarmScheduler.EXTRA_IS_ALARM_CLASS, isAlarmClass)
            putExtra(AlarmScheduler.EXTRA_SPEAK_CONTENT, speakContent)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as ChronosApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.repository.settings.first()
                AppMuteState.isMuted = settings.appMuted
                if (!settings.appMuted) {
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
                when (eventType) {
                    AlarmScheduler.TYPE_ALARM -> {
                        val alarm = app.repository.getAlarmById(eventId)
                        if (alarm != null) {
                            if (alarm.repeatDaysMask == 0 && alarm.customRepeatMinutes <= 0) {
                                app.repository.updateAlarm(alarm.copy(isEnabled = false))
                            } else {
                                AlarmScheduler.scheduleAlarm(context, alarm)
                            }
                        }
                    }

                    AlarmScheduler.TYPE_SCHEDULE_EVENT -> {
                        val ev = app.repository.getScheduleById(eventId)
                        if (ev != null && ev.isEnabled) {
                            val nextAt = AlarmScheduler.computeScheduleEventTriggerMillis(ev)
                            if (ev.repeatMode == "ONCE" && ev.repeatDaysMask == 0 &&
                                nextAt <= System.currentTimeMillis() + 5000L
                            ) {
                                app.repository.updateSchedule(ev.copy(isEnabled = false))
                            } else {
                                AlarmScheduler.scheduleScheduleEvent(context, ev)
                            }
                        }
                    }

                    AlarmScheduler.TYPE_FIXED_CHIME -> {
                        val chime = app.repository.getFixedChimeById(eventId)
                        if (chime != null && chime.isEnabled) {
                            if (chime.repeatDaysMask == 0) {
                                app.repository.updateFixedChime(chime.copy(isEnabled = false))
                            } else {
                                AlarmScheduler.scheduleFixedChime(context, chime)
                            }
                        }
                    }

                    AlarmScheduler.TYPE_INTERVAL_REMINDER -> {
                        val reminder = app.repository.getIntervalReminderById(eventId)
                        if (reminder != null && reminder.isEnabled) {
                            val nextDone = reminder.completedOccurrences + 1
                            val hasMore = reminder.maxOccurrences == 0 || nextDone < reminder.maxOccurrences
                            if (hasMore) {
                                val nextAt = System.currentTimeMillis() +
                                    reminder.intervalMinutes.coerceAtLeast(1) * 60_000L
                                val updated = reminder.copy(
                                    completedOccurrences = nextDone,
                                    nextTriggerAtMillis = nextAt
                                )
                                app.repository.updateIntervalReminder(updated)
                                AlarmScheduler.scheduleIntervalReminder(context, updated)
                            } else {
                                app.repository.updateIntervalReminder(
                                    reminder.copy(
                                        completedOccurrences = nextDone,
                                        isEnabled = false,
                                        nextTriggerAtMillis = 0L
                                    )
                                )
                            }
                        }
                    }

                    AlarmScheduler.TYPE_RECURRING_TASK -> {
                        val task = app.repository.getTaskById(eventId)
                        if (task != null && task.isActive) {
                            if (task.repeatDaysMask == 0 && task.repeatMode == "ONCE") {
                                app.repository.updateTask(task.copy(isActive = false, nextTriggerAtMillis = 0L))
                            } else {
                                val nextTrigger = AlarmScheduler.computeNextAlarmTriggerMillis(
                                    hour = task.startHour,
                                    minute = task.startMinute,
                                    repeatDaysMask = task.repeatDaysMask,
                                    customRepeatMinutes = if (task.repeatMode == "CUSTOM") task.customRepeatMinutes else 0
                                )
                                val updated = task.copy(nextTriggerAtMillis = nextTrigger)
                                app.repository.updateTask(updated)
                                AlarmScheduler.scheduleRecurringTask(context, updated)
                            }
                        }
                    }

                    AlarmScheduler.TYPE_COUNTDOWN -> Unit
                }
            } finally {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
                pendingResult.finish()
            }
        }
    }
}

