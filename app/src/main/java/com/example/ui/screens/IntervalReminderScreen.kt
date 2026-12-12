package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.IntervalReminderEntity
import com.example.ui.components.DragToDeleteContainer
import com.example.ui.components.FullScreenEditorScaffold
import com.example.ui.components.InertialWheelPicker
import com.example.ui.components.UnifiedReminderSection
import com.example.ui.components.longPressDragToDelete
import com.example.ui.theme.AppIcons
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun IntervalReminderContent(
    reminders: List<IntervalReminderEntity>,
    onSaveReminder: (Long, String, Int, Int, Int, String, AlarmSoundType, String?, String?, ReminderAudioMode, Int, Boolean) -> Unit,
    onToggleReminder: (IntervalReminderEntity) -> Unit,
    onDeleteReminder: (IntervalReminderEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingReminder by remember { mutableStateOf<IntervalReminderEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(reminders) {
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
            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)
        ) {
            item {
                Text(
                    text = "间隔提醒",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }

            if (reminders.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(AppIcons.Filled.ScheduleSend, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("暂无间隔提醒", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("点击右下角“+”设置固定时间间隔与生效次数提醒，长按条目拖到底部可删除。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            } else {
                itemsIndexed(reminders, key = { _, r -> r.id }) { idx, item ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                    val countDesc = if (item.maxOccurrences == 0) {
                        "已提醒 ${item.completedOccurrences} 次 · 无限次"
                    } else {
                        "已生效 ${item.completedOccurrences}/${item.maxOccurrences} 次"
                    }
                    val remainText = if (item.isEnabled && item.nextTriggerAtMillis > nowMillis) {
                        val remSec = ((item.nextTriggerAtMillis - nowMillis) / 1000L).toInt()
                        " · ${remSec / 60}分${remSec % 60}秒后"
                    } else if (item.isEnabled) {
                        " · 即将触发"
                    } else {
                        " · 已关闭"
                    }

                    val displayTitle = item.title.ifBlank { "间隔提醒" }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .longPressDragToDelete(
                                dragState = dragState,
                                label = "$displayTitle · 每${item.intervalMinutes}分钟",
                                onDelete = { onDeleteReminder(item) }
                            )
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    editingReminder = item
                                    showEditor = true
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "$displayTitle · 每${item.intervalMinutes}分钟",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (item.isEnabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = countDesc + remainText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (item.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(checked = item.isEnabled, onCheckedChange = { onToggleReminder(item) })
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
                    editingReminder = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_interval_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建间隔提醒")
            }
        }
    }

    if (showEditor) {
        IntervalReminderEditorFullScreen(
            existing = editingReminder,
            onDelete = editingReminder?.let { target ->
                {
                    onDeleteReminder(target)
                    showEditor = false
                }
            },
            onDismiss = { showEditor = false },
            onSave = { title, intervalMin, maxOcc, mask, mode, sound, uri, display, audioMode, repeatCount, vib ->
                onSaveReminder(
                    editingReminder?.id ?: 0L,
                    title, intervalMin, maxOcc, mask, mode,
                    sound, uri, display, audioMode, repeatCount, vib
                )
                showEditor = false
            }
        )
    }
}

@Composable
private fun IntervalReminderEditorFullScreen(
    existing: IntervalReminderEntity?,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, Int, String, AlarmSoundType, String?, String?, ReminderAudioMode, Int, Boolean) -> Unit
) {
    val hours = remember { (0..23).toList() }
    val minutes = remember { (0..59).toList() }
    val occurrenceOptions = remember { (0..30).toList() }

    val initTotalMins = existing?.intervalMinutes ?: 30
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var intervalHours by remember(existing) { mutableIntStateOf(initTotalMins / 60) }
    var intervalMinutes by remember(existing) { mutableIntStateOf(initTotalMins % 60) }
    var maxOccurrences by remember(existing) { mutableIntStateOf(existing?.maxOccurrences ?: 0) }
    var soundType by remember(existing) {
        mutableStateOf(runCatching { AlarmSoundType.valueOf(existing?.soundType ?: "CHIME") }.getOrDefault(AlarmSoundType.CHIME))
    }
    var soundUri by remember(existing) { mutableStateOf(existing?.soundUri) }
    var soundDisplay by remember(existing) { mutableStateOf(existing?.soundDisplayName) }
    var audioMode by remember(existing) { mutableStateOf(ReminderAudioMode.fromString(existing?.audioMode, false)) }
    var repeatCount by remember(existing) { mutableIntStateOf(existing?.repeatCount ?: 1) }
    var vibrate by remember(existing) { mutableStateOf(existing?.vibrate ?: false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    FullScreenEditorScaffold(
        title = if (existing == null) "新建间隔提醒" else "编辑间隔提醒",
        confirmText = "保存",
        onDelete = onDelete,
        onDismiss = onDismiss,
        onConfirm = {
            val totalMins = (intervalHours * 60 + intervalMinutes).coerceAtLeast(1)
            onSave(
                title, totalMins, maxOccurrences, 127, "DAILY",
                soundType, soundUri, soundDisplay, audioMode, repeatCount, vibrate
            )
        }
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("提醒标题") },
            placeholder = {
                Text(
                    "例如：半小时间隔（选填）",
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

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("间隔时长与生效次数", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (maxOccurrences == 0) "每${(intervalHours * 60 + intervalMinutes).coerceAtLeast(1)}分 · 无限次" else "每${(intervalHours * 60 + intervalMinutes).coerceAtLeast(1)}分 · ${maxOccurrences}次",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InertialWheelPicker(
                    items = hours,
                    selectedIndex = intervalHours.coerceIn(0, 23),
                    onSelectedIndexChanged = { intervalHours = hours[it] },
                    labelMapper = { String.format(Locale.US, "%02d", it) },
                    unitSuffix = "时",
                    itemHeight = 48.dp,
                    visibleCount = 5,
                    modifier = Modifier.weight(1f)
                )
                InertialWheelPicker(
                    items = minutes,
                    selectedIndex = intervalMinutes.coerceIn(0, 59),
                    onSelectedIndexChanged = { intervalMinutes = minutes[it] },
                    labelMapper = { String.format(Locale.US, "%02d", it) },
                    unitSuffix = "分",
                    itemHeight = 48.dp,
                    visibleCount = 5,
                    modifier = Modifier.weight(1f)
                )
                InertialWheelPicker(
                    items = occurrenceOptions,
                    selectedIndex = maxOccurrences.coerceIn(0, 30),
                    onSelectedIndexChanged = { maxOccurrences = occurrenceOptions[it] },
                    labelMapper = { if (it == 0) "无限" else "${it}次" },
                    itemHeight = 48.dp,
                    visibleCount = 5,
                    modifier = Modifier.weight(1.05f)
                )
            }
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
            onSoundSelected = { s, u, name ->
                soundType = s
                soundUri = u
                soundDisplay = name
            },
            repeatCount = repeatCount,
            onRepeatCountChanged = { repeatCount = it }
        )
    }
}
