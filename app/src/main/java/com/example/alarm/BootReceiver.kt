package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.ChronosApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as ChronosApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.getEnabledAlarms().forEach { alarm ->
                    AlarmScheduler.scheduleAlarm(context, alarm)
                }
                app.repository.getEnabledSchedules().forEach { ev ->
                    AlarmScheduler.scheduleScheduleEvent(context, ev)
                }
                val now = System.currentTimeMillis()
                app.repository.getActiveTasks().forEach { task ->
                    val adjusted = if (task.nextTriggerAtMillis <= now) {
                        val nextAt = AlarmScheduler.computeNextAlarmTriggerMillis(
                            hour = task.startHour,
                            minute = task.startMinute,
                            repeatDaysMask = task.repeatDaysMask,
                            customRepeatMinutes = if (task.repeatMode == "CUSTOM") task.customRepeatMinutes else 0,
                            nowMillis = now
                        )
                        task.copy(nextTriggerAtMillis = nextAt)
                            .also { app.repository.updateTask(it) }
                    } else {
                        task
                    }
                    AlarmScheduler.scheduleRecurringTask(context, adjusted)
                }
                app.repository.getEnabledFixedChimes().forEach { chime ->
                    AlarmScheduler.scheduleFixedChime(context, chime)
                }
                app.repository.getEnabledIntervalReminders().forEach { reminder ->
                    val adjusted = if (reminder.nextTriggerAtMillis <= now) {
                        reminder.copy(
                            nextTriggerAtMillis = now + reminder.intervalMinutes.coerceAtLeast(1) * 60_000L
                        ).also { app.repository.updateIntervalReminder(it) }
                    } else {
                        reminder
                    }
                    AlarmScheduler.scheduleIntervalReminder(context, adjusted)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

