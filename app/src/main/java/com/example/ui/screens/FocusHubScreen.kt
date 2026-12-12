package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.ChronosNavItem
import com.example.data.RecurringTaskEntity
import com.example.service.FocusTimerService
import com.example.service.FocusTimerSnapshot
import com.example.service.PomodoroPhase
import com.example.ui.FocusAnalyticsSummary
import com.example.ui.PlanAnalyticsSummary
import com.example.ui.components.FullScreenEditorScaffold
import com.example.ui.components.UnifiedReminderSection
import com.example.ui.theme.AppIcons
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusHubScreen(
    subTabs: List<ChronosNavItem>,
    selectedSubTabIndex: Int,
    onSelectSubTabIndex: (Int) -> Unit,
    focusTimer: FocusTimerSnapshot,
    focusTags: List<String>,
    selfDisciplineMode: Boolean,
    recurringTasks: List<RecurringTaskEntity>,
    focusAnalytics: FocusAnalyticsSummary,
    planAnalytics: PlanAnalyticsSummary,
    onSelectPhase: (PomodoroPhase) -> Unit,
    onSelectTag: (String) -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveCustomTag: (String) -> Unit,
    onRestoreDefaultTags: () -> Unit,
    onToggleSelfDiscipline: (Boolean) -> Unit,
    onStartPomodoro: () -> Unit,
    onPausePomodoro: () -> Unit,
    onResumePomodoro: () -> Unit,
    onStopPomodoro: () -> Unit,
    onUpdatePomodoroDefaults: (Int, Int, Int, Int, AlarmSoundType, String?, String?, ReminderAudioMode, Boolean, Int) -> Unit,
    onResetPomodoroDefaults: () -> Unit,
    onClearFocusHistory: () -> Unit,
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
    if (subTabs.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "专注子模块已调整为主标签页，可在“设置”中重新调整导航结构。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

    val safeIndex = selectedSubTabIndex.coerceIn(0, subTabs.lastIndex)
    val tabsKey = subTabs.joinToString(",") { it.id }

    key(tabsKey) {
        val count = subTabs.size
        val useCircular = count > 1
        val totalPages = if (useCircular) count * 400 else 1
        val midBase = if (useCircular) 200 * count else 0
        val pagerState = rememberPagerState(
            initialPage = midBase + safeIndex,
            pageCount = { totalPages }
        )

        LaunchedEffect(safeIndex, count) {
            val currentMod = ((pagerState.currentPage % count) + count) % count
            if (currentMod != safeIndex) {
                val baseBlock = (pagerState.currentPage / count) * count
                val direct = (baseBlock + safeIndex).coerceIn(0, totalPages - 1)
                val candidates = listOf(direct - count, direct, direct + count).filter { it in 0 until totalPages }
                val nearest = candidates.minByOrNull { kotlin.math.abs(it - pagerState.currentPage) } ?: direct
                pagerState.animateScrollToPage(nearest)
            }
        }

        LaunchedEffect(pagerState, count) {
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .collect { page ->
                    val actual = ((page % count) + count) % count
                    onSelectSubTabIndex(actual)
                }
        }

        HorizontalPager(
            state = pagerState,
            modifier = modifier.fillMaxSize()
        ) { virtualPage ->
            val actualIdx = ((virtualPage % count) + count) % count
            when (subTabs[actualIdx]) {
                ChronosNavItem.POMODORO -> PomodoroWithAnalyticsPage(
                    state = focusTimer,
                    tags = focusTags,
                    selfDisciplineMode = selfDisciplineMode,
                    analytics = focusAnalytics,
                    onSelectPhase = onSelectPhase,
                    onSelectTag = onSelectTag,
                    onAddTag = onAddTag,
                    onRemoveCustomTag = onRemoveCustomTag,
                    onRestoreDefaultTags = onRestoreDefaultTags,
                    onToggleSelfDiscipline = onToggleSelfDiscipline,
                    onStart = onStartPomodoro,
                    onPause = onPausePomodoro,
                    onResume = onResumePomodoro,
                    onStop = onStopPomodoro,
                    onUpdateDefaults = onUpdatePomodoroDefaults,
                    onResetDefaults = onResetPomodoroDefaults,
                    onClearHistory = onClearFocusHistory
                )

                else -> PlanTasksWithAnalyticsPage(
                    tasks = recurringTasks,
                    focusTimer = focusTimer,
                    planAnalytics = planAnalytics,
                    onSavePlan = onSavePlan,
                    onTogglePlan = onTogglePlan,
                    onCompletePlanRound = onCompletePlanRound,
                    onStartPlanAsPomodoro = onStartPlanAsPomodoro,
                    onStartPlanBreak = onStartPlanBreak,
                    onSkipPlanStage = onSkipPlanStage,
                    onPausePlan = onPausePlan,
                    onResumePlan = onResumePlan,
                    onStopPlan = onStopPlan,
                    onDeletePlan = onDeletePlan,
                    onClearPlanHistory = onClearPlanHistory
                )
            }
        }
    }
}

@Composable
internal fun PomodoroParametersFullScreen(
    title: String = "番茄钟设置",
    initialFocus: Int,
    initialShort: Int,
    initialLong: Int,
    initialCycles: Int,
    initialSound: AlarmSoundType,
    initialSoundUri: String?,
    initialSoundName: String?,
    initialAudioMode: ReminderAudioMode,
    initialVibrate: Boolean,
    initialRepeatCount: Int,
    includeReminderOptions: Boolean = true,
    showSelfDisciplineOption: Boolean = false,
    selfDisciplineMode: Boolean = false,
    onToggleSelfDiscipline: ((Boolean) -> Unit)? = null,
    onResetDefaults: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int, Int, AlarmSoundType, String?, String?, ReminderAudioMode, Boolean, Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var focusMin by remember { mutableIntStateOf(initialFocus) }
    var shortMin by remember { mutableIntStateOf(initialShort) }
    var longMin by remember { mutableIntStateOf(initialLong) }
    var cycles by remember { mutableIntStateOf(initialCycles) }
    var sound by remember { mutableStateOf(initialSound) }
    var soundUri by remember { mutableStateOf(initialSoundUri) }
    var soundName by remember { mutableStateOf(initialSoundName) }
    var audioMode by remember { mutableStateOf(initialAudioMode) }
    var vibrate by remember { mutableStateOf(initialVibrate) }
    var repeatCount by remember { mutableIntStateOf(initialRepeatCount) }

    var showUsagePermDialog by remember { mutableStateOf(false) }
    var awaitingUsagePermission by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, awaitingUsagePermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingUsagePermission) {
                awaitingUsagePermission = false
                if (FocusTimerService.hasUsageStatsPermission(context)) {
                    onToggleSelfDiscipline?.invoke(true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    FullScreenEditorScaffold(
        title = title,
        confirmText = "保存",
        onDismiss = onDismiss,
        onConfirm = {
            onSave(focusMin, shortMin, longMin, cycles, sound, soundUri, soundName, audioMode, vibrate, repeatCount)
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("专注时长: $focusMin 分钟", style = MaterialTheme.typography.titleMedium)
            Slider(value = focusMin.toFloat(), onValueChange = { focusMin = it.toInt() }, valueRange = 1f..90f)

            Text("短休息时长: $shortMin 分钟", style = MaterialTheme.typography.titleMedium)
            Slider(value = shortMin.toFloat(), onValueChange = { shortMin = it.toInt() }, valueRange = 1f..30f)

            Text("长休息时长: $longMin 分钟", style = MaterialTheme.typography.titleMedium)
            Slider(value = longMin.toFloat(), onValueChange = { longMin = it.toInt() }, valueRange = 5f..45f)

            Text("长休息前循环圈数: $cycles 圈", style = MaterialTheme.typography.titleMedium)
            Slider(value = cycles.toFloat(), onValueChange = { cycles = it.toInt() }, valueRange = 1f..8f)
        }

        if (includeReminderOptions) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            UnifiedReminderSection(
                vibrate = vibrate,
                onVibrateChanged = { vibrate = it },
                audioMode = audioMode,
                onAudioModeChanged = { audioMode = it },
                selectedSoundType = sound,
                selectedSoundUri = soundUri,
                selectedDisplayName = soundName,
                onSoundSelected = { s, uri, name ->
                    sound = s
                    soundUri = uri
                    soundName = name
                },
                repeatCount = repeatCount,
                onRepeatCountChanged = { repeatCount = it }
            )
        }

        if (onResetDefaults != null) {
            OutlinedButton(
                onClick = onResetDefaults,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("恢复默认时长 (25/5/15 · 4圈)")
            }
        }

        if (showSelfDisciplineOption && onToggleSelfDiscipline != null) {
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
                                onToggleSelfDiscipline(true)
                            } else {
                                showUsagePermDialog = true
                            }
                        } else {
                            onToggleSelfDiscipline(false)
                        }
                    },
                    modifier = Modifier.testTag("pomodoro_self_discipline_switch")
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
                    "自律模式仅在番茄钟「专注」倒计时进行期间，检测当前是否切换到了其他应用，并在您分心离开时通过语音提醒回到专注。\n\n请在系统“使用情况访问权限”页面中授予天枢时钟权限。"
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

@Composable
internal fun SmallKpiMetric(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
