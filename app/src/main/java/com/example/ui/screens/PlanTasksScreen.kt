package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.RecurringTaskEntity
import com.example.service.FocusTimerService
import com.example.service.FocusTimerSnapshot
import com.example.service.PlanExecutionStage
import com.example.ui.PlanAnalyticsSummary
import com.example.ui.components.DragToDeleteContainer
import com.example.ui.components.FullScreenEditorScaffold
import com.example.ui.components.TimeAndRepeatWheelPicker
import com.example.ui.components.UnifiedReminderSection
import com.example.ui.components.longPressDragToDelete
import com.example.ui.theme.AppIcons
import com.example.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

@Composable
fun PlanTasksWithAnalyticsPage(
    tasks: List<RecurringTaskEntity>,
    focusTimer: FocusTimerSnapshot,
    planAnalytics: PlanAnalyticsSummary,
    onSavePlan: (Long, String, Int, Int, Int, Int, Int, Int, Int, String, Int, AlarmSoundType, String?, String?, ReminderAudioMode, Int, Boolean, Boolean) -> Unit,
    onTogglePlan: (RecurringTaskEntity) -> Unit,
    onCompletePlanRound: (RecurringTaskEntity) -> Unit,
    onStartPlanAsPomodoro: (RecurringTaskEntity) -> Unit,
    onStartPlanBreak: () -> Unit,
    onSkipPlanStage: () -> Unit,
    onPausePlan: () -> Unit,
    onResumePlan: () -> Unit,
    onStopPlan: () -> Unit,
    onDeletePlan: (RecurringTaskEntity) -> Unit,
    onClearPlanHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingPlan by remember { mutableStateOf<RecurringTaskEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(tasks) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    DragToDeleteContainer(modifier = modifier.fillMaxSize()) { dragState ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (tasks.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(AppIcons.Filled.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("暂无周期性计划任务", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "点击右下角“+”创建计划，结合日程提醒与日内专注执行节律；长按条目拖到底部可删除。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                itemsIndexed(tasks, key = { _, t -> t.id }) { idx, task ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                    val nextTriggerMs = if (task.isActive) {
                        if (task.nextTriggerAtMillis > nowMillis) task.nextTriggerAtMillis
                        else AlarmScheduler.computeNextAlarmTriggerMillis(
                            task.startHour, task.startMinute, task.repeatDaysMask, task.customRepeatMinutes, nowMillis
                        )
                    } else 0L
                    val remainText = if (!task.isActive) {
                        "已暂停"
                    } else {
                        val diffMs = nextTriggerMs - nowMillis
                        if (diffMs <= 0L) {
                            "即将提醒"
                        } else {
                            val totalMins = ((diffMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                            val days = totalMins / (24L * 60L)
                            val hours = (totalMins % (24L * 60L)) / 60L
                            val mins = totalMins % 60L
                            when {
                                days > 0L -> "距下次提醒 ${days}天${hours}小时后"
                                hours > 0L -> "距下次提醒 ${hours}小时${mins}分后"
                                else -> "距下次提醒 ${mins}分后"
                            }
                        }
                    }

                    val displayTitle = task.title.ifBlank { "周期计划" }
                    val isThisPlanRunning = focusTimer.activePlanIsRunning && focusTimer.activePlanId == task.id

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .longPressDragToDelete(
                                dragState = dragState,
                                label = displayTitle,
                                onDelete = { onDeletePlan(task) }
                            )
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        editingPlan = task
                                        showEditor = true
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(displayTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (task.selfDisciplineMode) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = "自律",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${String.format(Locale.US, "%02d:%02d", task.startHour, task.startMinute)} · 专注${task.workMinutes}分/短休${task.breakMinutes}分/长休${task.longBreakMinutes}分 · 循环${task.rounds.coerceAtLeast(1)}轮 · 已完成${task.completedRepeats}轮 · ${formatRepeatSummary(task.repeatMode, task.repeatDaysMask, task.customRepeatMinutes)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Switch(checked = task.isActive, onCheckedChange = { onTogglePlan(task) })
                        }

                        if (isThisPlanRunning) {
                            val totalSec = focusTimer.activePlanTotalSeconds.coerceAtLeast(1)
                            val roundDone = (focusTimer.activePlanTotalSeconds - focusTimer.activePlanRemainingSeconds).toFloat() / totalSec.toFloat()
                            val roundsDenominator = focusTimer.activePlanTotalRounds.coerceAtLeast(task.rounds.coerceAtLeast(1))
                            val currentRound = focusTimer.activePlanCurrentRound.coerceIn(1, roundsDenominator)
                            val isAwaitingBreak = focusTimer.activePlanStage == PlanExecutionStage.AWAITING_BREAK

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isAwaitingBreak) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isAwaitingBreak) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isAwaitingBreak) {
                                                "第 $currentRound/$roundsDenominator 轮专注完成 · 请开始${focusTimer.activePlanPhase.label}"
                                            } else {
                                                "计划执行 · ${focusTimer.activePlanStage.label}${if (focusTimer.activePlanIsPaused) "（已暂停）" else ""}"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isAwaitingBreak) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = if (isAwaitingBreak) {
                                                "下一阶段：${focusTimer.activePlanPhase.label} ${focusTimer.activePlanRemainingSeconds / 60} 分钟"
                                            } else {
                                                "当前周期第 $currentRound/$roundsDenominator 轮"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%02d:%02d",
                                            focusTimer.activePlanRemainingSeconds / 60,
                                            focusTimer.activePlanRemainingSeconds % 60
                                        ),
                                        style = TabularNumeralStyle.copy(
                                            fontSize = MaterialTheme.typography.headlineSmall.fontSize,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isAwaitingBreak) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (!isAwaitingBreak) {
                                    LinearProgressIndicator(
                                        progress = { roundDone.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onStopPlan,
                                        modifier = Modifier.weight(1f).height(40.dp)
                                    ) {
                                        Icon(AppIcons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("结束")
                                    }
                                    if (isAwaitingBreak) {
                                        OutlinedButton(
                                            onClick = onSkipPlanStage,
                                            modifier = Modifier.weight(1f).height(40.dp)
                                        ) {
                                            Text(if (currentRound < roundsDenominator) "跳过休息" else "完成本轮")
                                        }
                                        Button(
                                            onClick = onStartPlanBreak,
                                            modifier = Modifier.weight(1.3f).height(40.dp)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("开始${focusTimer.activePlanPhase.label}")
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = onSkipPlanStage,
                                            modifier = Modifier.weight(0.95f).height(40.dp)
                                        ) {
                                            Text("跳过")
                                        }
                                        Button(
                                            onClick = if (focusTimer.activePlanIsPaused) onResumePlan else onPausePlan,
                                            modifier = Modifier.weight(1.1f).height(40.dp)
                                        ) {
                                            Icon(
                                                if (focusTimer.activePlanIsPaused) Icons.Default.PlayArrow else AppIcons.Filled.Pause,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (focusTimer.activePlanIsPaused) "继续" else "暂停")
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = remainText,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (task.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!isThisPlanRunning) {
                                TextButton(onClick = { onStartPlanAsPomodoro(task) }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("开始执行")
                                }
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider(
                    thickness = 1.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.48f)
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("各计划执行分析", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (planAnalytics.totalExecutions > 0) {
                        IconButton(onClick = onClearPlanHistory) {
                            Icon(AppIcons.Filled.DeleteSweep, contentDescription = "清空计划统计")
                        }
                    }
                }
            }

            if (planAnalytics.totalExecutions == 0) {
                item {
                    Text(
                        text = "执行或打卡计划任务后，此处将汇总各计划的完成轮数与累计投入时长。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            } else {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SmallKpiMetric("累计完成轮次", "${planAnalytics.totalExecutions} 轮", Icons.Default.CheckCircle, Modifier.weight(1f))
                        SmallKpiMetric("累计计划时长", "${planAnalytics.totalMinutes} 分钟", AppIcons.Filled.Schedule, Modifier.weight(1f))
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("各计划投入分布", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        val maxMin = (planAnalytics.planStats.maxOfOrNull { it.totalMinutes } ?: 1).coerceAtLeast(1)
                        planAnalytics.planStats.forEach { stat ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(stat.planTitle, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text("${stat.completedRounds} 轮 · ${stat.totalMinutes} 分钟", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                LinearProgressIndicator(
                                    progress = { (stat.totalMinutes.toFloat() / maxMin.toFloat()).coerceIn(0.05f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !dragState.isDragging,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            FloatingActionButton(
                onClick = {
                    editingPlan = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_plan_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建计划任务")
            }
        }
    }

    if (showEditor) {
        PlanEditorFullScreen(
            existing = editingPlan,
            onDelete = editingPlan?.let { target ->
                {
                    onDeletePlan(target)
                    showEditor = false
                }
            },
            onDismiss = { showEditor = false },
            onSave = { title, h, m, workMin, breakMin, longBreakMin, rounds, mask, repeatMode, customMin, sound, uri, name, audioMode, repeatCount, vib, selfDiscipline ->
                onSavePlan(
                    editingPlan?.id ?: 0L,
                    title, h, m, workMin, breakMin, longBreakMin, rounds, mask, repeatMode, customMin,
                    sound, uri, name, audioMode, repeatCount, vib, selfDiscipline
                )
                showEditor = false
            }
        )
    }
}

@Composable
private fun PlanEditorFullScreen(
    existing: RecurringTaskEntity?,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, Int, Int, Int, Int, Int, String, Int, AlarmSoundType, String?, String?, ReminderAudioMode, Int, Boolean, Boolean) -> Unit
) {
    val defaultWeekdayBit = remember {
        when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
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
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var startHour by remember(existing) { mutableIntStateOf(existing?.startHour ?: 8) }
    var startMinute by remember(existing) { mutableIntStateOf(existing?.startMinute ?: 0) }
    var workMinutes by remember(existing) { mutableIntStateOf(existing?.workMinutes ?: 25) }
    var breakMinutes by remember(existing) { mutableIntStateOf(existing?.breakMinutes ?: 5) }
    var longBreakMinutes by remember(existing) { mutableIntStateOf(existing?.longBreakMinutes ?: 15) }
    var rounds by remember(existing) { mutableIntStateOf(existing?.rounds ?: 4) }
    var repeatMode by remember(existing) { mutableStateOf(existing?.repeatMode ?: "DAILY") }
    var repeatMask by remember(existing) { mutableIntStateOf(existing?.repeatDaysMask ?: 127) }
    var soundType by remember(existing) {
        mutableStateOf(runCatching { AlarmSoundType.valueOf(existing?.soundType ?: "CHIME") }.getOrDefault(AlarmSoundType.CHIME))
    }
    var soundUri by remember(existing) { mutableStateOf(existing?.soundUri) }
    var soundDisplay by remember(existing) { mutableStateOf(existing?.soundDisplayName) }
    var audioMode by remember(existing) {
        mutableStateOf(ReminderAudioMode.fromString(existing?.audioMode, existing?.speakContent ?: false))
    }
    var repeatCount by remember(existing) { mutableIntStateOf(existing?.repeatCount ?: 1) }
    var vibrate by remember(existing) { mutableStateOf(existing?.vibrate ?: false) }
    var selfDisciplineMode by remember(existing) { mutableStateOf(existing?.selfDisciplineMode ?: false) }
    var selectedSubPage by remember { mutableIntStateOf(0) }
    var showUsagePermDialog by remember { mutableStateOf(false) }
    var awaitingUsagePermission by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    DisposableEffect(lifecycleOwner, awaitingUsagePermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingUsagePermission) {
                awaitingUsagePermission = false
                if (FocusTimerService.hasUsageStatsPermission(context)) {
                    selfDisciplineMode = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    FullScreenEditorScaffold(
        title = if (existing == null) "新建周期计划" else "编辑周期计划",
        confirmText = "保存",
        onDelete = onDelete,
        onDismiss = onDismiss,
        onConfirm = {
            onSave(
                title, startHour, startMinute,
                workMinutes.coerceAtLeast(1),
                breakMinutes.coerceAtLeast(0),
                longBreakMinutes.coerceAtLeast(1),
                rounds.coerceAtLeast(1),
                repeatMask, repeatMode, 0,
                soundType, soundUri, soundDisplay, audioMode, repeatCount, vibrate, selfDisciplineMode
            )
        }
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    0 to "开始提醒" to "plan_tab_start_reminder",
                    1 to "执行提醒" to "plan_tab_execution_reminder"
                ).forEach { (pair, tag) ->
                    val (index, label) = pair
                    val selected = selectedSubPage == index
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.background
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                            )
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                        RoundedCornerShape(10.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { selectedSubPage = index }
                            .testTag(tag)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (selectedSubPage == 0) {
            TimeAndRepeatWheelPicker(
                hour = startHour,
                minute = startMinute,
                repeatMode = repeatMode,
                repeatDaysMask = repeatMask,
                onHourChanged = { startHour = it },
                onMinuteChanged = { startMinute = it },
                onRepeatChanged = { mode, mask ->
                    repeatMode = mode
                    repeatMask = mask
                },
                includeCalendarModes = false,
                defaultWeekdayBit = defaultWeekdayBit
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("计划名称") },
                placeholder = {
                    Text(
                        "例如：英语阅读、每日拉伸（选填）",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    focusManager.clearFocus(true)
                    keyboardController?.hide()
                }),
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            UnifiedReminderSection(
                vibrate = vibrate,
                onVibrateChanged = { vibrate = it },
                audioMode = audioMode,
                onAudioModeChanged = { audioMode = it },
                selectedSoundType = soundType,
                selectedSoundUri = soundUri,
                selectedDisplayName = soundDisplay,
                onSoundSelected = { s, u, n ->
                    soundType = s
                    soundUri = u
                    soundDisplay = n
                },
                repeatCount = repeatCount,
                onRepeatCountChanged = { repeatCount = it }
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("专注时长: $workMinutes 分钟", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = workMinutes.coerceIn(1, 90).toFloat(),
                    onValueChange = { workMinutes = it.toInt() },
                    valueRange = 1f..90f
                )

                Text("短休息时长: ${breakMinutes.coerceAtLeast(1)} 分钟", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = breakMinutes.coerceIn(1, 30).toFloat(),
                    onValueChange = { breakMinutes = it.toInt() },
                    valueRange = 1f..30f
                )

                Text("长休息时长: $longBreakMinutes 分钟", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = longBreakMinutes.coerceIn(5, 45).toFloat(),
                    onValueChange = { longBreakMinutes = it.toInt() },
                    valueRange = 5f..45f
                )

                Text("长休息前循环圈数: $rounds 圈", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = rounds.coerceIn(1, 8).toFloat(),
                    onValueChange = { rounds = it.toInt() },
                    valueRange = 1f..8f
                )
            }

            OutlinedButton(
                onClick = {
                    workMinutes = 25
                    breakMinutes = 5
                    longBreakMinutes = 15
                    rounds = 4
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("恢复默认时长 (25/5/15 · 4圈)")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            UnifiedReminderSection(
                vibrate = vibrate,
                onVibrateChanged = { vibrate = it },
                audioMode = audioMode,
                onAudioModeChanged = { audioMode = it },
                selectedSoundType = soundType,
                selectedSoundUri = soundUri,
                selectedDisplayName = soundDisplay,
                onSoundSelected = { s, u, n ->
                    soundType = s
                    soundUri = u
                    soundDisplay = n
                },
                repeatCount = repeatCount,
                onRepeatCountChanged = { repeatCount = it }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = AppIcons.Filled.Shield,
                        contentDescription = null,
                        tint = if (selfDisciplineMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("自律模式", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "专注期间打开其他应用时进行语音提醒",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = selfDisciplineMode,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable) {
                            if (FocusTimerService.hasUsageStatsPermission(context)) {
                                selfDisciplineMode = true
                            } else {
                                showUsagePermDialog = true
                            }
                        } else {
                            selfDisciplineMode = false
                        }
                    },
                    modifier = Modifier.testTag("plan_self_discipline_switch")
                )
            }
        }
    }

    if (showUsagePermDialog) {
        AlertDialog(
            onDismissRequest = { showUsagePermDialog = false },
            title = { Text("开启自律模式权限说明") },
            text = {
                Text(
                    "自律模式仅在计划「专注」倒计时进行期间，检测当前是否切换到了其他应用，并在您分心离开时通过语音提醒回到专注。\n\n请在系统“使用情况访问权限”页面中授予天枢时钟权限。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showUsagePermDialog = false
                    awaitingUsagePermission = true
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) {
                    Text("前往授权")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUsagePermDialog = false }) {
                    Text("暂不开启")
                }
            }
        )
    }
}
