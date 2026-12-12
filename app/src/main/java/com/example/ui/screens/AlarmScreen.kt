package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.AlarmEntity
import com.example.ui.ClockTickState
import com.example.ui.components.DragToDeleteContainer
import com.example.ui.theme.AppIcons
import java.util.Locale

@Composable
fun AlarmScreen(
    clockState: ClockTickState,
    alarms: List<AlarmEntity>,
    onSaveAlarm: (
        existingId: Long,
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
    ) -> Unit,
    onToggleAlarm: (AlarmEntity) -> Unit,
    onDeleteAlarm: (AlarmEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingAlarm by remember { mutableStateOf<AlarmEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    DragToDeleteContainer(modifier = modifier.fillMaxSize()) { dragState ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)
        ) {
            if (alarms.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            AppIcons.Filled.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "暂无闹钟",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "点击右下角“+”新建闹钟，点击条目直接编辑，长按拖拽到底部可删除。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                itemsIndexed(alarms, key = { _, a -> a.id }) { idx, alarm ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                    val nextTrigger = remember(alarm, clockState.minute) {
                        if (alarm.isEnabled) {
                            AlarmScheduler.computeNextAlarmTriggerMillis(
                                alarm.hour,
                                alarm.minute,
                                alarm.repeatDaysMask,
                                alarm.customRepeatMinutes
                            )
                        } else null
                    }
                    val timeStr = String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minute)
                    val titleStr = alarm.label.ifBlank { "常规闹钟" }
                    SimplifiedScheduleOrAlarmRow(
                        timeText = timeStr,
                        contentText = titleStr,
                        repeatText = formatAlarmRepeatText(alarm),
                        remainingText = if (nextTrigger != null) formatRemainingMinutes(nextTrigger) else "未开启",
                        enabled = alarm.isEnabled,
                        dragState = dragState,
                        dragLabel = "$timeStr $titleStr",
                        onDragDelete = { onDeleteAlarm(alarm) },
                        onClick = {
                            editingAlarm = alarm
                            showEditor = true
                        },
                        onToggle = { onToggleAlarm(alarm) }
                    )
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
                    editingAlarm = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_alarm_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建闹钟")
            }
        }
    }

    if (showEditor) {
        AlarmCreationDialog(
            existingAlarm = editingAlarm,
            onDelete = editingAlarm?.let { target ->
                {
                    onDeleteAlarm(target)
                    showEditor = false
                }
            },
            onDismiss = { showEditor = false },
            onSave = { h, m, label, mask, mode, customMin, sound, uri, displayName, audioMode, repeatCount, vib ->
                onSaveAlarm(
                    editingAlarm?.id ?: 0L,
                    h, m, label, mask, mode, customMin,
                    sound, uri, displayName, audioMode, repeatCount, vib
                )
                showEditor = false
            }
        )
    }
}
