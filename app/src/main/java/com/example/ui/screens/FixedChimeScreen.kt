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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.FixedChimeEntity
import com.example.ui.ClockTickState
import com.example.ui.components.DragToDeleteContainer
import com.example.ui.components.FullScreenEditorScaffold
import com.example.ui.components.InertialWheelPicker
import com.example.ui.components.UnifiedReminderSection
import com.example.ui.components.WeekdayOrbsRow
import com.example.ui.components.applyWheelSelectionToMask
import com.example.ui.components.longPressDragToDelete
import com.example.ui.components.normalizeRepeatModeKey
import com.example.ui.components.repeatWheelOptions
import com.example.ui.theme.AppIcons
import java.util.Locale

@Composable
fun FixedChimeContent(
    clockState: ClockTickState,
    chimes: List<FixedChimeEntity>,
    onSaveChime: (Long, String, Int, Int, Int, Int, String, AlarmSoundType, String?, String?, ReminderAudioMode, Int, Boolean) -> Unit,
    onToggleChime: (FixedChimeEntity) -> Unit,
    onDeleteChime: (FixedChimeEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingChime by remember { mutableStateOf<FixedChimeEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    DragToDeleteContainer(modifier = modifier.fillMaxSize()) { dragState ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)
        ) {
            item {
                Text(
                    text = "定点报时",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }

            if (chimes.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(AppIcons.Filled.AlarmOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("暂无定点报时", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("点击右下角“+”创建自定义分点与时段报时，长按条目拖到底部可删除。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            } else {
                itemsIndexed(chimes, key = { _, c -> c.id }) { idx, chime ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                    val nextAt = remember(chime, clockState.minute) {
                        if (chime.isEnabled) AlarmScheduler.computeNextFixedChimeTriggerMillis(chime) else null
                    }
                    val timePattern = "每小时 :${String.format(Locale.US, "%02d", chime.minuteOfHour)} · 时段 ${String.format(Locale.US, "%02d:00-%02d:59", chime.startHour, chime.endHour)}"
                    val repeatLabel = formatRepeatSummary(chime.repeatMode, chime.repeatDaysMask)

                    val displayTitle = chime.title.ifBlank { "定点报时" }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .longPressDragToDelete(
                                dragState = dragState,
                                label = displayTitle,
                                onDelete = { onDeleteChime(chime) }
                            )
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    editingChime = chime
                                    showEditor = true
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (chime.isEnabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = timePattern,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "$repeatLabel | ${if (nextAt != null) formatRemainingMinutes(nextAt) else "已关闭"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (chime.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(checked = chime.isEnabled, onCheckedChange = { onToggleChime(chime) })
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
                    editingChime = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_fixed_chime_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建定点报时")
            }
        }
    }

    if (showEditor) {
        FixedChimeEditorFullScreen(
            existing = editingChime,
            onDelete = editingChime?.let { target ->
                {
                    onDeleteChime(target)
                    showEditor = false
                }
            },
            onDismiss = { showEditor = false },
            onSave = { title, minOfHour, startH, endH, mask, mode, sound, uri, display, audioMode, repeatCount, vib ->
                onSaveChime(
                    editingChime?.id ?: 0L,
                    title, minOfHour, startH, endH, mask, mode,
                    sound, uri, display, audioMode, repeatCount, vib
                )
                showEditor = false
            }
        )
    }
}

@Composable
private fun FixedChimeEditorFullScreen(
    existing: FixedChimeEntity?,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, Int, Int, String, AlarmSoundType, String?, String?, ReminderAudioMode, Int, Boolean) -> Unit
) {
    val minutes = remember { (0..59).toList() }
    val hours = remember { (0..23).toList() }

    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var minuteOfHour by remember(existing) { mutableIntStateOf(existing?.minuteOfHour ?: 0) }
    var startHour by remember(existing) { mutableIntStateOf(existing?.startHour ?: 8) }
    var endHour by remember(existing) { mutableIntStateOf(existing?.endHour ?: 22) }
    var repeatMode by remember(existing) { mutableStateOf(existing?.repeatMode ?: "DAILY") }
    var repeatMask by remember(existing) { mutableIntStateOf(existing?.repeatDaysMask ?: 127) }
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
        title = if (existing == null) "新建定点报时" else "编辑定点报时",
        confirmText = "保存",
        onDelete = onDelete,
        onDismiss = onDismiss,
        onConfirm = {
            onSave(
                title, minuteOfHour, startHour, endHour, repeatMask, repeatMode,
                soundType, soundUri, soundDisplay, audioMode, repeatCount, vibrate
            )
        }
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("报时名称") },
            placeholder = {
                Text(
                    "例如：整点报时（选填）",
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

        val repeatOptions = remember { repeatWheelOptions(includeCalendarModes = false) }
        val normalizedMode = normalizeRepeatModeKey(repeatMode)
        val selectedRepeatIdx = repeatOptions.indexOfFirst { it.first == normalizedMode }.coerceAtLeast(0)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("时段 · 触发分 · 重复", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${String.format(Locale.US, "%02d", startHour)}-${String.format(Locale.US, "%02d", endHour)}时 :${String.format(Locale.US, "%02d", minuteOfHour)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InertialWheelPicker(
                    items = hours,
                    selectedIndex = startHour.coerceIn(0, 23),
                    onSelectedIndexChanged = { startHour = hours[it] },
                    labelMapper = { String.format(Locale.US, "%02d", it) },
                    unitSuffix = "时",
                    itemHeight = 48.dp,
                    visibleCount = 5,
                    modifier = Modifier.weight(0.9f)
                )
                Text("-", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                InertialWheelPicker(
                    items = hours,
                    selectedIndex = endHour.coerceIn(0, 23),
                    onSelectedIndexChanged = { endHour = hours[it] },
                    labelMapper = { String.format(Locale.US, "%02d", it) },
                    unitSuffix = "时",
                    itemHeight = 48.dp,
                    visibleCount = 5,
                    modifier = Modifier.weight(0.9f)
                )
                Spacer(Modifier.width(2.dp))
                InertialWheelPicker(
                    items = minutes,
                    selectedIndex = minuteOfHour.coerceIn(0, 59),
                    onSelectedIndexChanged = { minuteOfHour = minutes[it] },
                    labelMapper = { String.format(Locale.US, "%02d", it) },
                    unitSuffix = "分",
                    itemHeight = 48.dp,
                    visibleCount = 5,
                    modifier = Modifier.weight(0.9f)
                )
                Spacer(Modifier.width(2.dp))
                InertialWheelPicker(
                    items = repeatOptions,
                    selectedIndex = selectedRepeatIdx,
                    onSelectedIndexChanged = { idx ->
                        val nextKey = repeatOptions[idx].first
                        repeatMode = nextKey
                        repeatMask = applyWheelSelectionToMask(nextKey, repeatMask, 1)
                    },
                    labelMapper = { it.second },
                    itemHeight = 48.dp,
                    visibleCount = 5,
                    modifier = Modifier.weight(1.1f)
                )
            }

            WeekdayOrbsRow(
                repeatDaysMask = repeatMask,
                onMaskToggled = { newMask ->
                    repeatMask = newMask
                    repeatMode = when (newMask) {
                        0 -> "ONCE"
                        31 -> "WORKDAYS"
                        96 -> "WEEKEND"
                        127 -> "DAILY"
                        else -> "WEEKLY"
                    }
                }
            )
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
