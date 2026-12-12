package com.example.ui

import com.example.audio.AlarmSoundType
import com.example.audio.MetronomeSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.FocusSessionEntity
import com.example.data.PlanExecutionEntity
import com.example.lunar.LunarCalendarHelper
import com.example.lunar.LunarDayInfo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ClockTickState(
    val hour: Int = 0,
    val minute: Int = 0,
    val second: Int = 0,
    val millis: Int = 0,
    val dateLabel: String = "",
    val todayLunar: LunarDayInfo = LunarCalendarHelper.getLunarInfo(2026, 1, 1),
    val nextSolarTerm: Pair<String, Int> = "节气" to 0,
    val nextFestival: Pair<String, Int>? = null
)

data class LapRecord(
    val index: Int,
    val lapMillis: Long,
    val totalMillis: Long
)

data class StopwatchState(
    val isRunning: Boolean = false,
    val elapsedMillis: Long = 0L,
    val laps: List<LapRecord> = emptyList()
)

data class CountdownState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val totalSeconds: Int = 5 * 60,
    val remainingSeconds: Int = 5 * 60,
    val label: String = "",
    val soundType: AlarmSoundType = AlarmSoundType.CHIME,
    val soundUri: String? = null,
    val soundDisplayName: String? = null,
    val audioMode: ReminderAudioMode = ReminderAudioMode.SOUND_ONLY,
    val vibrate: Boolean = false,
    val repeatCount: Int = 0
)

data class MetronomeState(
    val isPlaying: Boolean = false,
    val bpm: Int = 60,
    val beatsPerBar: Int = 4,
    val beatUnit: Int = 4,
    val currentBeat: Int = 0,
    val soundType: MetronomeSoundType = MetronomeSoundType.WOODBLOCK,
    val soundUri: String? = null,
    val soundDisplayName: String? = null,
    val durationMinutes: Int = 0,
    val remainingSeconds: Int = 0
)

data class DailyFocusPoint(
    val dateKey: String,
    val label: String,
    val minutes: Int
)

data class CategoryFocusStat(
    val tag: String,
    val minutes: Int,
    val ratio: Float
)

data class FocusAnalyticsSummary(
    val totalMinutes: Int = 0,
    val todayMinutes: Int = 0,
    val completedSessions: Int = 0,
    val totalSessions: Int = 0,
    val completionRatePercent: Int = 0,
    val streakDays: Int = 0,
    val dailyPoints: List<DailyFocusPoint> = emptyList(),
    val hourlyMinutes: List<Int> = List(24) { 0 },
    val categoryStats: List<CategoryFocusStat> = emptyList(),
    val recentSessions: List<FocusSessionEntity> = emptyList()
)

data class PlanStatItem(
    val planTitle: String,
    val completedRounds: Int,
    val totalMinutes: Int
)

data class PlanAnalyticsSummary(
    val totalExecutions: Int = 0,
    val totalMinutes: Int = 0,
    val todayExecutions: Int = 0,
    val planStats: List<PlanStatItem> = emptyList(),
    val recentExecutions: List<PlanExecutionEntity> = emptyList()
)

internal fun buildFocusAnalytics(sessions: List<FocusSessionEntity>): FocusAnalyticsSummary {
    if (sessions.isEmpty()) return FocusAnalyticsSummary()
    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val labelFmt = SimpleDateFormat("M/d", Locale.US)
    val todayKey = dateFmt.format(Date())

    val totalSec = sessions.sumOf { it.actualSeconds }
    val todaySec = sessions.filter { it.dateKey == todayKey }.sumOf { it.actualSeconds }
    val completedCount = sessions.count { it.completed }
    val completionRate = ((completedCount * 100.0) / sessions.size).toInt().coerceIn(0, 100)

    val dayMinutesMap = sessions.groupBy { it.dateKey }
        .mapValues { (_, list) -> list.sumOf { it.actualSeconds } / 60 }

    val dailyPoints = (6 downTo 0).map { offset ->
        val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
        val key = dateFmt.format(c.time)
        DailyFocusPoint(
            dateKey = key,
            label = if (offset == 0) "今天" else labelFmt.format(c.time),
            minutes = dayMinutesMap[key] ?: 0
        )
    }

    var streak = 0
    val probe = Calendar.getInstance()
    if ((dayMinutesMap[dateFmt.format(probe.time)] ?: 0) == 0) {
        probe.add(Calendar.DAY_OF_YEAR, -1)
    }
    while ((dayMinutesMap[dateFmt.format(probe.time)] ?: 0) > 0) {
        streak++
        probe.add(Calendar.DAY_OF_YEAR, -1)
    }

    val hourly = IntArray(24)
    sessions.forEach { s ->
        val h = s.hourOfDay.coerceIn(0, 23)
        hourly[h] += (s.actualSeconds / 60).coerceAtLeast(1)
    }

    val totalMinForRatio = sessions.sumOf { it.actualSeconds }.coerceAtLeast(1)
    val categoryStats = sessions.groupBy { it.tag }
        .map { (tag, list) ->
            val sec = list.sumOf { it.actualSeconds }
            CategoryFocusStat(
                tag = tag,
                minutes = (sec / 60).coerceAtLeast(if (sec > 0) 1 else 0),
                ratio = sec.toFloat() / totalMinForRatio.toFloat()
            )
        }
        .sortedByDescending { it.minutes }

    return FocusAnalyticsSummary(
        totalMinutes = totalSec / 60,
        todayMinutes = todaySec / 60,
        completedSessions = completedCount,
        totalSessions = sessions.size,
        completionRatePercent = completionRate,
        streakDays = streak,
        dailyPoints = dailyPoints,
        hourlyMinutes = hourly.toList(),
        categoryStats = categoryStats,
        recentSessions = sessions.take(30)
    )
}

internal fun buildPlanAnalytics(executions: List<PlanExecutionEntity>): PlanAnalyticsSummary {
    if (executions.isEmpty()) return PlanAnalyticsSummary()
    val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val totalMin = executions.sumOf { it.durationMinutes }
    val todayCount = executions.count { it.dateKey == todayKey }
    val stats = executions.groupBy { it.planTitle }
        .map { (title, list) ->
            PlanStatItem(
                planTitle = title,
                completedRounds = list.size,
                totalMinutes = list.sumOf { it.durationMinutes }
            )
        }
        .sortedByDescending { it.totalMinutes }

    return PlanAnalyticsSummary(
        totalExecutions = executions.size,
        totalMinutes = totalMin,
        todayExecutions = todayCount,
        planStats = stats,
        recentExecutions = executions.take(20)
    )
}
