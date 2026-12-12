package com.example.ui.screens

import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmScheduler
import com.example.data.AlarmEntity
import com.example.data.FixedChimeEntity
import com.example.data.IntervalReminderEntity
import com.example.data.RecurringTaskEntity
import com.example.data.ScheduleEventEntity
import com.example.data.WorldCityEntity
import com.example.service.FocusTimerSnapshot
import com.example.service.PlanExecutionStage
import com.example.ui.ClockTickState
import com.example.ui.CountdownState
import com.example.ui.FocusAnalyticsSummary
import com.example.ui.MetronomeState
import com.example.ui.StopwatchState
import com.example.ui.resolveTimezoneDisplayName
import com.example.ui.theme.AppIcons
import com.example.ui.theme.TabularNumeralStyle
import java.util.Locale

private val MARQUEE_COLORS = intArrayOf(
    0x00FF4D6D.toInt(),
    0xFFFF4D6D.toInt(),
    0xFFFFBE0B.toInt(),
    0xFF06D6A0.toInt(),
    0xFF3A86FF.toInt(),
    0xFF9B5DE5.toInt(),
    0x009B5DE5.toInt(),
    0x00FF4D6D.toInt()
)

private val MARQUEE_STOPS = floatArrayOf(
    0.00f,
    0.05f,
    0.16f,
    0.27f,
    0.38f,
    0.47f,
    0.53f,
    1.00f
)

private fun isWithinSixHours(targetMs: Long, nowMs: Long): Boolean {
    return targetMs in (nowMs - 60_000L)..(nowMs + 6L * 3600_000L)
}

@Composable
private fun Modifier.overviewCardBorder(
    isMarquee: Boolean,
    staticBorderColor: Color,
    cornerRadius: Dp = 14.dp,
    marqueeStrokeWidth: Dp = 2.4.dp
): Modifier = composed {
    if (!isMarquee) {
        this.border(
            width = 0.9.dp,
            color = staticBorderColor,
            shape = RoundedCornerShape(cornerRadius)
        )
    } else {
        val transition = rememberInfiniteTransition(label = "overview_marquee")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "marquee_angle"
        )
        val matrix = remember { Matrix() }
        val shaderCache = remember {
            object {
                var cx = -1f
                var cy = -1f
                var shader: SweepGradient? = null
            }
        }
        this.drawWithContent {
            drawContent()
            val r = cornerRadius.toPx()
            drawRoundRect(
                color = staticBorderColor,
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = 0.9.dp.toPx())
            )
            val cx = size.width / 2f
            val cy = size.height / 2f
            val shader = if (shaderCache.shader != null && shaderCache.cx == cx && shaderCache.cy == cy) {
                shaderCache.shader!!
            } else {
                SweepGradient(cx, cy, MARQUEE_COLORS, MARQUEE_STOPS).also {
                    shaderCache.cx = cx
                    shaderCache.cy = cy
                    shaderCache.shader = it
                }
            }
            matrix.setRotate(angle, cx, cy)
            shader.setLocalMatrix(matrix)
            drawRoundRect(
                brush = ShaderBrush(shader),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = marqueeStrokeWidth.toPx())
            )
        }
    }
}

private data class RunningToolBadge(
    val navId: String,
    val icon: ImageVector,
    val title: String,
    val liveText: String,
    val isMarquee: Boolean,
    val accentBg: Color,
    val accentFg: Color,
    val borderTint: Color
)

@Composable
internal fun DashboardSummaryOverviewSection(
    clockState: ClockTickState,
    alarms: List<AlarmEntity>,
    schedules: List<ScheduleEventEntity>,
    worldCities: List<WorldCityEntity>,
    recurringTasks: List<RecurringTaskEntity>,
    fixedChimes: List<FixedChimeEntity>,
    intervalReminders: List<IntervalReminderEntity>,
    focusTimer: FocusTimerSnapshot,
    focusAnalytics: FocusAnalyticsSummary,
    stopwatchState: StopwatchState,
    countdownState: CountdownState,
    metronomeState: MetronomeState,
    onNavigateTab: (String) -> Unit
) {
    val nowMs = remember(clockState.hour, clockState.minute, clockState.second) {
        System.currentTimeMillis()
    }

    val activeSchedules = schedules.filter { it.isEnabled }
    val nextSchedulePair = activeSchedules.map {
        it to AlarmScheduler.computeScheduleEventTriggerMillis(it)
    }.minByOrNull { it.second }

    val enabledAlarms = alarms.filter { it.isEnabled }
    val nextAlarmPair = enabledAlarms.map {
        it to AlarmScheduler.computeNextAlarmTriggerMillis(it.hour, it.minute, it.repeatDaysMask)
    }.minByOrNull { it.second }

    val activePlans = recurringTasks.filter { it.isActive }
    val runningPlan = if (focusTimer.activePlanIsRunning) {
        recurringTasks.firstOrNull { focusTimer.activePlanId == it.id }
    } else null
    val nextPlanPair = activePlans.map { plan ->
        val nextMs = if (plan.nextTriggerAtMillis > nowMs) {
            plan.nextTriggerAtMillis
        } else {
            AlarmScheduler.computeNextAlarmTriggerMillis(plan.startHour, plan.startMinute, plan.repeatDaysMask)
        }
        plan to nextMs
    }.minByOrNull { it.second }
    val fallbackPlan = recurringTasks.firstOrNull()

    val enabledChimes = fixedChimes.filter { it.isEnabled }
    val nextChimeMs = enabledChimes.minOfOrNull { AlarmScheduler.computeNextFixedChimeTriggerMillis(it) }

    val enabledIntervals = intervalReminders.filter { it.isEnabled }
    val nextIntervalMs = enabledIntervals.mapNotNull { it.nextTriggerAtMillis.takeIf { ts -> ts > 0L } }.minOrNull()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "日程与执行概览",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            val festPart = clockState.nextFestival?.let { (name, days) ->
                if (days == 0) " · 今日$name" else " · 距$name${days}天"
            } ?: ""
            val solarPart = if (clockState.nextSolarTerm.second == 0) {
                "今日${clockState.nextSolarTerm.first}"
            } else {
                "距${clockState.nextSolarTerm.first}${clockState.nextSolarTerm.second}天"
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = solarPart + festPart,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        // Row 1: Schedule + Alarm
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val schedulePrimaryAnnotated = nextSchedulePair?.let { (ev, _) ->
                val timeStr = String.format(Locale.US, "%02d:%02d", ev.hour, ev.minute)
                val tzId = ev.timezoneId
                if (!tzId.isNullOrBlank()) {
                    val tzLabel = worldCities.firstOrNull { it.id == ev.cityId }?.cityName?.takeIf { it.isNotBlank() }
                        ?: resolveTimezoneDisplayName(tzId)
                    buildAnnotatedString {
                        append(timeStr)
                        withStyle(
                            SpanStyle(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(" ($tzLabel)")
                        }
                    }
                } else null
            }

            FocalHighlightTile(
                icon = AppIcons.Filled.Event,
                title = "最近日程",
                countBadge = "${activeSchedules.size}",
                primaryText = nextSchedulePair?.let { (ev, _) ->
                    String.format(Locale.US, "%02d:%02d", ev.hour, ev.minute)
                } ?: "空闲",
                primaryAnnotatedText = schedulePrimaryAnnotated,
                secondaryText = nextSchedulePair?.let { (ev, nextMs) ->
                    "${ev.title.ifBlank { "日程提醒" }} · ${formatRemainingMinutes(nextMs, nowMs)}"
                } ?: "点击添加或查看日程",
                accentBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                accentFg = MaterialTheme.colorScheme.primary,
                isMarquee = nextSchedulePair?.second?.let { isWithinSixHours(it, nowMs) } == true,
                onClick = { onNavigateTab("SCHEDULE") },
                modifier = Modifier.weight(1f)
            )

            FocalHighlightTile(
                icon = AppIcons.Filled.Alarm,
                title = "即将响铃",
                countBadge = "${enabledAlarms.size}/${alarms.size}",
                primaryText = nextAlarmPair?.let { (alarm, _) ->
                    String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minute)
                } ?: "未开启",
                secondaryText = nextAlarmPair?.let { (alarm, nextMs) ->
                    "${alarm.label.ifBlank { "闹钟" }} · ${formatRemainingMinutes(nextMs, nowMs)}"
                } ?: "点击管理闹钟",
                accentBg = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f),
                accentFg = MaterialTheme.colorScheme.tertiary,
                isMarquee = nextAlarmPair?.second?.let { isWithinSixHours(it, nowMs) } == true,
                onClick = { onNavigateTab("ALARM") },
                modifier = Modifier.weight(1f)
            )
        }

        // Row 2: Focus + Plans
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FocalHighlightTile(
                icon = AppIcons.Filled.SelfImprovement,
                title = if (focusTimer.isRunning) "正在${focusTimer.phase.label}" else "今日番茄专注",
                countBadge = if (focusTimer.isRunning) focusTimer.tag else "${focusAnalytics.completedSessions}次",
                primaryText = if (focusTimer.isRunning) {
                    String.format(Locale.US, "%02d:%02d", focusTimer.remainingSeconds / 60, focusTimer.remainingSeconds % 60)
                } else {
                    "${focusAnalytics.todayMinutes} 分钟"
                },
                secondaryText = if (focusTimer.isRunning) "点击进入专注计时器" else "累计专注 ${focusAnalytics.completedSessions} 轮",
                accentBg = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                accentFg = MaterialTheme.colorScheme.secondary,
                isMarquee = focusTimer.isRunning,
                onClick = { onNavigateTab("POMODORO") },
                modifier = Modifier.weight(1f)
            )

            FocalHighlightTile(
                icon = AppIcons.Filled.Repeat,
                title = "周期计划",
                countBadge = "${activePlans.size}/${recurringTasks.size}",
                primaryText = when {
                    runningPlan != null && focusTimer.activePlanStage == PlanExecutionStage.AWAITING_BREAK -> "待休息"
                    runningPlan != null -> String.format(
                        Locale.US,
                        "%02d:%02d",
                        focusTimer.activePlanRemainingSeconds / 60,
                        focusTimer.activePlanRemainingSeconds % 60
                    )
                    nextPlanPair != null -> String.format(
                        Locale.US,
                        "%02d:%02d",
                        nextPlanPair.first.startHour,
                        nextPlanPair.first.startMinute
                    )
                    else -> "未开启"
                },
                secondaryText = when {
                    runningPlan != null -> "${runningPlan.title.ifBlank { "周期计划" }} · ${focusTimer.activePlanStage.label} ${focusTimer.activePlanCurrentRound}/${focusTimer.activePlanTotalRounds.coerceAtLeast(1)}轮"
                    nextPlanPair != null -> "${nextPlanPair.first.title.ifBlank { "周期计划" }} · ${formatRemainingMinutes(nextPlanPair.second, nowMs)}"
                    fallbackPlan != null -> "${fallbackPlan.title.ifBlank { "周期计划" }} · 已暂停"
                    else -> "点击创建周期执行任务"
                },
                accentBg = Color(0xFF5B7FFF).copy(alpha = 0.14f),
                accentFg = Color(0xFF4267E5),
                isMarquee = runningPlan != null || nextPlanPair?.second?.let { isWithinSixHours(it, nowMs) } == true,
                onClick = { onNavigateTab("PLANS") },
                modifier = Modifier.weight(1f)
            )
        }

        // Distinct colored framed tool modules
        val stopwatchColor = Color(0xFF2979FF)
        val countdownColor = Color(0xFFE67E22)
        val metronomeColor = Color(0xFF8E44AD)
        val chimeColor = Color(0xFF00897B)
        val intervalColor = Color(0xFFD8436A)

        val timerBadges = listOf(
            RunningToolBadge(
                navId = "STOPWATCH",
                icon = AppIcons.Filled.Timer,
                title = "秒表",
                liveText = if (stopwatchState.isRunning || stopwatchState.elapsedMillis > 0L) {
                    String.format(
                        Locale.US,
                        "%02d:%02d",
                        (stopwatchState.elapsedMillis / 1000L) / 60L,
                        (stopwatchState.elapsedMillis / 1000L) % 60L
                    )
                } else "空闲",
                isMarquee = stopwatchState.isRunning,
                accentBg = stopwatchColor.copy(alpha = 0.12f),
                accentFg = stopwatchColor,
                borderTint = stopwatchColor.copy(alpha = 0.35f)
            ),
            RunningToolBadge(
                navId = "COUNTDOWN",
                icon = AppIcons.Filled.HourglassTop,
                title = "倒计时",
                liveText = if (countdownState.isRunning || countdownState.isPaused) {
                    String.format(
                        Locale.US,
                        "%02d:%02d",
                        countdownState.remainingSeconds / 60,
                        countdownState.remainingSeconds % 60
                    )
                } else "空闲",
                isMarquee = countdownState.isRunning,
                accentBg = countdownColor.copy(alpha = 0.12f),
                accentFg = countdownColor,
                borderTint = countdownColor.copy(alpha = 0.35f)
            ),
            RunningToolBadge(
                navId = "METRONOME",
                icon = AppIcons.Filled.MusicNote,
                title = "节拍器",
                liveText = if (metronomeState.isPlaying) "${metronomeState.bpm} BPM" else "空闲",
                isMarquee = metronomeState.isPlaying,
                accentBg = metronomeColor.copy(alpha = 0.12f),
                accentFg = metronomeColor,
                borderTint = metronomeColor.copy(alpha = 0.35f)
            )
        )

        val reminderBadges = listOf(
            RunningToolBadge(
                navId = "FIXED_CHIME",
                icon = AppIcons.Filled.AlarmOn,
                title = "定点报时",
                liveText = nextChimeMs?.let { formatRemainingMinutes(it, nowMs) } ?: "已关闭",
                isMarquee = nextChimeMs != null && isWithinSixHours(nextChimeMs, nowMs),
                accentBg = chimeColor.copy(alpha = 0.12f),
                accentFg = chimeColor,
                borderTint = chimeColor.copy(alpha = 0.35f)
            ),
            RunningToolBadge(
                navId = "INTERVAL",
                icon = AppIcons.Filled.ScheduleSend,
                title = "间隔提醒",
                liveText = when {
                    nextIntervalMs != null -> formatRemainingMinutes(nextIntervalMs, nowMs)
                    enabledIntervals.isNotEmpty() -> "进行中"
                    else -> "已关闭"
                },
                isMarquee = nextIntervalMs != null && isWithinSixHours(nextIntervalMs, nowMs),
                accentBg = intervalColor.copy(alpha = 0.12f),
                accentFg = intervalColor,
                borderTint = intervalColor.copy(alpha = 0.35f)
            )
        )

        ToolBadgeRow(badges = timerBadges, onNavigateTab = onNavigateTab)
        ToolBadgeRow(badges = reminderBadges, onNavigateTab = onNavigateTab)
    }
}

@Composable
private fun ToolBadgeRow(
    badges: List<RunningToolBadge>,
    onNavigateTab: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        badges.forEach { badge ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badge.accentBg,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .overviewCardBorder(
                        isMarquee = badge.isMarquee,
                        staticBorderColor = badge.borderTint,
                        cornerRadius = 12.dp,
                        marqueeStrokeWidth = 2.dp
                    )
                    .clickable { onNavigateTab(badge.navId) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = badge.icon,
                        contentDescription = badge.title,
                        tint = badge.accentFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Column {
                        Text(
                            text = badge.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = badge.liveText,
                            style = TabularNumeralStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = badge.accentFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FocalHighlightTile(
    icon: ImageVector,
    title: String,
    countBadge: String,
    primaryText: String,
    secondaryText: String,
    accentBg: Color,
    accentFg: Color,
    isMarquee: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primaryAnnotatedText: AnnotatedString? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accentBg)
            .overviewCardBorder(
                isMarquee = isMarquee,
                staticBorderColor = accentFg.copy(alpha = 0.28f),
                cornerRadius = 14.dp,
                marqueeStrokeWidth = 2.2.dp
            )
            .clickable { onClick() }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accentFg, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = accentFg.copy(alpha = 0.14f)
            ) {
                Text(
                    text = countBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentFg,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = primaryAnnotatedText ?: AnnotatedString(primaryText),
            style = TabularNumeralStyle.copy(
                fontSize = MaterialTheme.typography.titleLarge.fontSize,
                fontWeight = FontWeight.Bold
            ),
            color = accentFg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = secondaryText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
