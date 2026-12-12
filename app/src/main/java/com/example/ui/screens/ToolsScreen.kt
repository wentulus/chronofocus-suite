package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.audio.AlarmSoundType
import com.example.audio.MetronomeSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.ChronosNavItem
import com.example.data.FixedChimeEntity
import com.example.data.IntervalReminderEntity
import com.example.data.ScheduleEventEntity
import com.example.data.WorldCityEntity
import com.example.ui.ClockTickState
import com.example.ui.CountdownState
import com.example.ui.MetronomeState
import com.example.ui.StopwatchState
import com.example.ui.WorldCityPreset
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToolsScreen(
    subTabs: List<ChronosNavItem>,
    selectedSubTabIndex: Int,
    onSelectSubTabIndex: (Int) -> Unit,
    clockState: ClockTickState,
    stopwatchState: StopwatchState,
    countdownState: CountdownState,
    metronomeState: MetronomeState,
    worldCities: List<WorldCityEntity>,
    schedules: List<ScheduleEventEntity>,
    fixedChimes: List<FixedChimeEntity>,
    intervalReminders: List<IntervalReminderEntity>,
    onToggleStopwatch: () -> Unit,
    onResetStopwatch: () -> Unit,
    onRecordLap: () -> Unit,
    onSetCountdownDuration: (Int, String?) -> Unit,
    onUpdateCountdownReminderOptions: (AlarmSoundType, String?, String?, ReminderAudioMode, Boolean, Int) -> Unit,
    onStartOrResumeCountdown: () -> Unit,
    onPauseCountdown: () -> Unit,
    onResetCountdown: () -> Unit,
    onSetBpm: (Int) -> Unit,
    onSetTimeSignature: (Int, Int) -> Unit,
    onSetMetronomeSound: (MetronomeSoundType, String?, String?) -> Unit,
    onSetMetronomeDuration: (Int) -> Unit,
    onTapTempo: () -> Unit,
    onToggleMetronome: () -> Unit,
    onAddWorldCity: (WorldCityPreset) -> Unit,
    onDeleteWorldCity: (WorldCityEntity) -> Unit,
    onSaveSchedule: (Long, String, Int, Int, Int, Int, Int, String, Int, Int, AlarmSoundType, String?, String?, ReminderAudioMode, Int, Boolean, Long?, String?) -> Unit,
    onToggleSchedule: (ScheduleEventEntity) -> Unit,
    onDeleteSchedule: (ScheduleEventEntity) -> Unit,
    onSaveFixedChime: (Long, String, Int, Int, Int, Int, String, AlarmSoundType, String?, String?, ReminderAudioMode, Int, Boolean) -> Unit,
    onToggleFixedChime: (FixedChimeEntity) -> Unit,
    onDeleteFixedChime: (FixedChimeEntity) -> Unit,
    onSaveIntervalReminder: (Long, String, Int, Int, Int, String, AlarmSoundType, String?, String?, ReminderAudioMode, Int, Boolean) -> Unit,
    onToggleIntervalReminder: (IntervalReminderEntity) -> Unit,
    onDeleteIntervalReminder: (IntervalReminderEntity) -> Unit,
    renderExtraModule: @Composable (ChronosNavItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (subTabs.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "工具子模块已全部调整为主标签页，可在“设置”中重新编排。",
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

        var isProgrammaticScroll by remember { mutableStateOf(false) }

        LaunchedEffect(safeIndex, count) {
            val currentMod = ((pagerState.currentPage % count) + count) % count
            if (currentMod != safeIndex) {
                isProgrammaticScroll = true
                try {
                    val baseBlock = (pagerState.currentPage / count) * count
                    val direct = (baseBlock + safeIndex).coerceIn(0, totalPages - 1)
                    val candidates = listOf(
                        direct - count,
                        direct,
                        direct + count
                    ).filter { it in 0 until totalPages }
                    val nearest = candidates.minByOrNull { kotlin.math.abs(it - pagerState.currentPage) } ?: direct
                    if (kotlin.math.abs(nearest - pagerState.currentPage) > 1) {
                        pagerState.scrollToPage(nearest)
                    } else {
                        pagerState.animateScrollToPage(nearest)
                    }
                } finally {
                    isProgrammaticScroll = false
                }
            }
        }

        LaunchedEffect(pagerState, count) {
            snapshotFlow { pagerState.settledPage }
                .drop(1)
                .distinctUntilChanged()
                .collect { page ->
                    if (!isProgrammaticScroll) {
                        val actual = ((page % count) + count) % count
                        onSelectSubTabIndex(actual)
                    }
                }
        }

        HorizontalPager(
            state = pagerState,
            modifier = modifier.fillMaxSize()
        ) { virtualPage ->
            val actualIdx = ((virtualPage % count) + count) % count
            when (val item = subTabs[actualIdx]) {
                ChronosNavItem.STOPWATCH -> StopwatchContent(
                    state = stopwatchState,
                    onToggle = onToggleStopwatch,
                    onReset = onResetStopwatch,
                    onLap = onRecordLap,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                ChronosNavItem.COUNTDOWN -> CountdownContent(
                    state = countdownState,
                    onSetDuration = onSetCountdownDuration,
                    onUpdateReminderOptions = onUpdateCountdownReminderOptions,
                    onStartOrResume = onStartOrResumeCountdown,
                    onPause = onPauseCountdown,
                    onReset = onResetCountdown,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                ChronosNavItem.METRONOME -> MetronomeContent(
                    state = metronomeState,
                    onSetBpm = onSetBpm,
                    onSetTimeSignature = onSetTimeSignature,
                    onSetSound = onSetMetronomeSound,
                    onSetDuration = onSetMetronomeDuration,
                    onTapTempo = onTapTempo,
                    onToggle = onToggleMetronome,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                ChronosNavItem.TIMEZONE -> TimezoneContent(
                    clockState = clockState,
                    worldCities = worldCities,
                    schedules = schedules,
                    onAddWorldCity = onAddWorldCity,
                    onDeleteWorldCity = onDeleteWorldCity,
                    onSaveSchedule = onSaveSchedule,
                    onToggleSchedule = onToggleSchedule,
                    onDeleteSchedule = onDeleteSchedule,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                ChronosNavItem.FIXED_CHIME -> FixedChimeContent(
                    clockState = clockState,
                    chimes = fixedChimes,
                    onSaveChime = onSaveFixedChime,
                    onToggleChime = onToggleFixedChime,
                    onDeleteChime = onDeleteFixedChime
                )

                ChronosNavItem.INTERVAL -> IntervalReminderContent(
                    reminders = intervalReminders,
                    onSaveReminder = onSaveIntervalReminder,
                    onToggleReminder = onToggleIntervalReminder,
                    onDeleteReminder = onDeleteIntervalReminder
                )

                else -> renderExtraModule(item)
            }
        }
    }
}
