package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.AlarmEntity
import com.example.data.ScheduleEventEntity
import com.example.lunar.LunarCalendarHelper
import com.example.ui.components.DragToDeleteState
import com.example.ui.components.FullScreenEditorScaffold
import com.example.ui.components.InertialWheelPicker
import com.example.ui.components.TimeAndRepeatWheelPicker
import com.example.ui.components.UnifiedReminderSection
import com.example.ui.components.longPressDragToDelete
import com.example.ui.theme.AppIcons
import com.example.ui.theme.TabularNumeralStyle
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@Composable
internal fun SimplifiedScheduleOrAlarmRow(
    timeText: String,
    contentText: String,
    repeatText: String,
    remainingText: String,
    enabled: Boolean,
    dragState: DragToDeleteState,
    dragLabel: String,
    onDragDelete: () -> Unit,
    onClick: () -> Unit,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .longPressDragToDelete(
                dragState = dragState,
                label = dragLabel,
                onDelete = onDragDelete
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onClick() }
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Text(
                text = "$timeText | $contentText",
                style = TabularNumeralStyle.copy(
                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "$repeatText | $remainingText",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(12.dp))
        Switch(checked = enabled, onCheckedChange = { onToggle() })
    }
}

private fun weekdayBitFromCalendar(calDayOfWeek: Int): Int {
    return when (calDayOfWeek) {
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

@Composable
fun AlarmCreationDialog(
    existingAlarm: AlarmEntity? = null,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (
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
    ) -> Unit
) {
    val now = remember { Calendar.getInstance() }
    val defaultWeekdayBit = remember { weekdayBitFromCalendar(now.get(Calendar.DAY_OF_WEEK)) }

    var hour by remember(existingAlarm) { mutableIntStateOf(existingAlarm?.hour ?: now.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember(existingAlarm) { mutableIntStateOf(existingAlarm?.minute ?: now.get(Calendar.MINUTE)) }
    var label by remember(existingAlarm) { mutableStateOf(existingAlarm?.label ?: "") }
    var repeatMode by remember(existingAlarm) { mutableStateOf(existingAlarm?.repeatMode ?: "ONCE") }
    var repeatDaysMask by remember(existingAlarm) { mutableIntStateOf(existingAlarm?.repeatDaysMask ?: 0) }
    var soundType by remember(existingAlarm) {
        mutableStateOf(
            runCatching { AlarmSoundType.valueOf(existingAlarm?.soundType ?: "CLASSIC") }
                .getOrDefault(AlarmSoundType.CLASSIC)
        )
    }
    var soundUri by remember(existingAlarm) { mutableStateOf(existingAlarm?.soundUri) }
    var soundDisplay by remember(existingAlarm) { mutableStateOf(existingAlarm?.soundDisplayName) }
    var audioMode by remember(existingAlarm) {
        mutableStateOf(
            ReminderAudioMode.fromString(
                existingAlarm?.audioMode,
                existingAlarm?.speakContent ?: false
            )
        )
    }
    var repeatCount by remember(existingAlarm) { mutableIntStateOf(existingAlarm?.repeatCount ?: 0) }
    var vibrate by remember(existingAlarm) { mutableStateOf(existingAlarm?.vibrate ?: true) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    FullScreenEditorScaffold(
        title = if (existingAlarm == null) "新建闹钟" else "编辑闹钟",
        confirmText = "保存",
        confirmTestTag = "save_alarm_confirm_btn",
        onDelete = onDelete,
        onDismiss = onDismiss,
        onConfirm = {
            onSave(
                hour, minute, label, repeatDaysMask, repeatMode, 0,
                soundType, soundUri, soundDisplay, audioMode, repeatCount, vibrate
            )
        }
    ) {
        TimeAndRepeatWheelPicker(
            hour = hour,
            minute = minute,
            repeatMode = repeatMode,
            repeatDaysMask = repeatDaysMask,
            onHourChanged = { hour = it },
            onMinuteChanged = { minute = it },
            onRepeatChanged = { mode, mask ->
                repeatMode = mode
                repeatDaysMask = mask
            },
            includeCalendarModes = false,
            defaultWeekdayBit = defaultWeekdayBit
        )

        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text("闹钟备注") },
            placeholder = {
                Text(
                    "输入提醒内容（选填）",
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

@Composable
fun ScheduleEditorFullScreen(
    existingEvent: ScheduleEventEntity? = null,
    initialYear: Int,
    initialMonth: Int,
    initialDay: Int,
    cityName: String?,
    timezoneId: String? = null,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        repeatMode: String,
        repeatDaysMask: Int,
        customRepeatMinutes: Int,
        soundType: AlarmSoundType,
        soundUri: String?,
        soundDisplayName: String?,
        audioMode: ReminderAudioMode,
        repeatCount: Int,
        vibrate: Boolean
    ) -> Unit
) {
    var year by remember(existingEvent, initialYear) { mutableIntStateOf(initialYear) }
    var month by remember(existingEvent, initialMonth) { mutableIntStateOf(initialMonth) }
    var day by remember(existingEvent, initialDay) { mutableIntStateOf(initialDay) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showPastTimeAlert by remember { mutableStateOf(false) }

    val selectedDateWeekdayBit = remember(year, month, day) {
        val c = Calendar.getInstance().apply { set(year, month - 1, day, 12, 0, 0) }
        weekdayBitFromCalendar(c.get(Calendar.DAY_OF_WEEK))
    }
    val lunarPreview = remember(year, month, day) {
        LunarCalendarHelper.getLunarInfo(year, month, day)
    }

    var title by remember(existingEvent) { mutableStateOf(existingEvent?.title ?: "") }
    var hour by remember(existingEvent) { mutableIntStateOf(existingEvent?.hour ?: 8) }
    var minute by remember(existingEvent) { mutableIntStateOf(existingEvent?.minute ?: 0) }
    var repeatMode by remember(existingEvent) { mutableStateOf(existingEvent?.repeatMode ?: "ONCE") }
    var repeatDaysMask by remember(existingEvent) { mutableIntStateOf(existingEvent?.repeatDaysMask ?: 0) }
    var soundType by remember(existingEvent) {
        mutableStateOf(
            runCatching { AlarmSoundType.valueOf(existingEvent?.soundType ?: "CHIME") }
                .getOrDefault(AlarmSoundType.CHIME)
        )
    }
    var soundUri by remember(existingEvent) { mutableStateOf(existingEvent?.soundUri) }
    var soundDisplay by remember(existingEvent) { mutableStateOf(existingEvent?.soundDisplayName) }
    var audioMode by remember(existingEvent) {
        mutableStateOf(
            ReminderAudioMode.fromString(
                existingEvent?.audioMode,
                existingEvent?.speakContent ?: false
            )
        )
    }
    var repeatCount by remember(existingEvent) { mutableIntStateOf(existingEvent?.repeatCount ?: 0) }
    var vibrate by remember(existingEvent) { mutableStateOf(existingEvent?.vibrate ?: true) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val pageTitle = when {
        existingEvent != null -> "编辑日程 ($month/$day)"
        cityName != null -> "新建 $cityName 日程 ($month/$day)"
        else -> "新建日程 (${month}月${day}日)"
    }

    FullScreenEditorScaffold(
        title = pageTitle,
        confirmText = "保存",
        confirmTestTag = "save_schedule_confirm_btn",
        onDelete = onDelete,
        onDismiss = onDismiss,
        onConfirm = {
            val isSingleOnce = repeatMode == "ONCE" && repeatDaysMask == 0
            if (isSingleOnce) {
                val targetTz = timezoneId?.takeIf { it.isNotBlank() }?.let { TimeZone.getTimeZone(it) }
                    ?: TimeZone.getDefault()
                val targetCal = Calendar.getInstance(targetTz).apply {
                    set(year, month - 1, day, hour, minute, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (targetCal.timeInMillis <= System.currentTimeMillis()) {
                    showPastTimeAlert = true
                    return@FullScreenEditorScaffold
                }
            }
            onSave(
                title, year, month, day, hour, minute, repeatMode, repeatDaysMask, 0,
                soundType, soundUri, soundDisplay, audioMode, repeatCount, vibrate
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "提醒时间",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(
                            0.9.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            RoundedCornerShape(10.dp)
                        )
                        .testTag("schedule_date_picker_btn")
                        .clickable { showDatePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            AppIcons.Filled.Event,
                            contentDescription = "选择日期",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${year}年${month}月${day}日 · ${lunarPreview.lunarMonthText}${lunarPreview.lunarDayText}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Icon(
                            AppIcons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            TimeAndRepeatWheelPicker(
                hour = hour,
                minute = minute,
                repeatMode = repeatMode,
                repeatDaysMask = repeatDaysMask,
                onHourChanged = { hour = it },
                onMinuteChanged = { minute = it },
                onRepeatChanged = { mode, mask ->
                    repeatMode = mode
                    repeatDaysMask = mask
                },
                includeCalendarModes = true,
                defaultWeekdayBit = selectedDateWeekdayBit
            )
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("日程备注") },
            placeholder = {
                Text(
                    "输入日程提醒内容（选填）",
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
    }

    if (showDatePicker) {
        YearMonthDayWheelDialog(
            initialYear = year,
            initialMonth = month,
            initialDay = day,
            onDismiss = { showDatePicker = false },
            onConfirm = { y, m, d ->
                year = y
                month = m
                day = d
                showDatePicker = false
            }
        )
    }

    if (showPastTimeAlert) {
        AlertDialog(
            onDismissRequest = { showPastTimeAlert = false },
            title = { Text("提醒时间无效") },
            text = {
                Text("您设置的提醒时间早于或等于当前时间，且仅重复一次。请重新选择未来的日期与时间，或将重复方式调整为周期重复。")
            },
            confirmButton = {
                TextButton(onClick = { showPastTimeAlert = false }) {
                    Text("修改时间")
                }
            }
        )
    }
}

@Composable
fun YearMonthDayWheelDialog(
    initialYear: Int,
    initialMonth: Int,
    initialDay: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int, Int) -> Unit
) {
    val years = remember { (1970..2050).toList() }
    val months = remember { (1..12).toList() }
    var year by remember { mutableIntStateOf(initialYear.coerceIn(1970, 2050)) }
    var month by remember { mutableIntStateOf(initialMonth.coerceIn(1, 12)) }
    val maxDays = remember(year, month) {
        Calendar.getInstance().apply {
            set(year, month - 1, 1, 12, 0, 0)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    var day by remember(maxDays) {
        mutableIntStateOf(initialDay.coerceIn(1, maxDays))
    }
    val clampedDay = day.coerceIn(1, maxDays)
    val days = remember(maxDays) { (1..maxDays).toList() }
    val lunarPreview = remember(year, month, clampedDay) {
        LunarCalendarHelper.getLunarInfo(year, month, clampedDay)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择年月日") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${year}年${month}月${clampedDay}日 ${lunarPreview.dayOfWeekText} · 农历${lunarPreview.lunarMonthText}${lunarPreview.lunarDayText}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InertialWheelPicker(
                        items = years,
                        selectedIndex = years.indexOf(year).coerceAtLeast(0),
                        onSelectedIndexChanged = { year = years[it] },
                        labelMapper = { "$it" },
                        unitSuffix = "年",
                        itemHeight = 46.dp,
                        visibleCount = 5,
                        modifier = Modifier.weight(1.15f)
                    )
                    Spacer(Modifier.width(4.dp))
                    InertialWheelPicker(
                        items = months,
                        selectedIndex = (month - 1).coerceIn(0, 11),
                        onSelectedIndexChanged = { month = months[it] },
                        labelMapper = { "$it" },
                        unitSuffix = "月",
                        itemHeight = 46.dp,
                        visibleCount = 5,
                        modifier = Modifier.weight(0.9f)
                    )
                    Spacer(Modifier.width(4.dp))
                    key(maxDays) {
                        InertialWheelPicker(
                            items = days,
                            selectedIndex = (clampedDay - 1).coerceIn(0, days.lastIndex),
                            onSelectedIndexChanged = { day = days[it] },
                            labelMapper = { "$it" },
                            unitSuffix = "日",
                            itemHeight = 46.dp,
                            visibleCount = 5,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(year, month, clampedDay) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

fun formatRepeatSummary(repeatMode: String, repeatDaysMask: Int, customRepeatMinutes: Int = 0): String {
    val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
    return when (repeatMode) {
        "WORKDAYS" -> "工作日"
        "WEEKEND" -> "周末"
        "DAILY" -> "每天"
        "MONTHLY" -> "每月"
        "SOLAR_YEARLY" -> "每公历年"
        "LUNAR_YEARLY" -> "每农历年"
        "CUSTOM" -> if (customRepeatMinutes > 0) "每${customRepeatMinutes}分" else "自定义"
        "WEEKLY", "WEEKLY_DAYS" -> {
            val days = weekLabels.indices.filter { (repeatDaysMask and (1 shl it)) != 0 }
                .joinToString("、") { "周${weekLabels[it]}" }
            if (days.isBlank()) "每周" else "每周 · $days"
        }
        else -> {
            when (repeatDaysMask) {
                31 -> "工作日"
                96 -> "周末"
                127 -> "每天"
                0 -> "一次"
                else -> weekLabels.indices.filter { (repeatDaysMask and (1 shl it)) != 0 }
                    .joinToString("、") { "周${weekLabels[it]}" }.ifBlank { "一次" }
            }
        }
    }
}

internal fun formatAlarmRepeatText(alarm: AlarmEntity): String =
    formatRepeatSummary(alarm.repeatMode, alarm.repeatDaysMask, alarm.customRepeatMinutes)

internal fun formatScheduleRepeatText(ev: ScheduleEventEntity): String =
    formatRepeatSummary(ev.repeatMode, ev.repeatDaysMask, ev.customRepeatMinutes)

internal fun formatScheduleDateTimeText(
    ev: ScheduleEventEntity,
    nextTriggerMillis: Long? = null
): String {
    val hhmm = String.format(Locale.US, "%02d:%02d", ev.hour, ev.minute)
    if (ev.repeatMode == "LUNAR_YEARLY") {
        val lunarStr = if (ev.lunarMonth in 1..12 && ev.lunarDay in 1..30) {
            LunarCalendarHelper.formatLunarMonthDay(ev.lunarMonth, ev.lunarDay, ev.lunarLeap)
        } else {
            val info = LunarCalendarHelper.getLunarInfo(ev.year, ev.month, ev.day)
            "${info.lunarMonthText}${info.lunarDayText}"
        }
        val targetMs = nextTriggerMillis ?: AlarmScheduler.computeScheduleEventTriggerMillis(ev)
        val tz = ev.timezoneId?.takeIf { it.isNotBlank() }?.let { TimeZone.getTimeZone(it) } ?: TimeZone.getDefault()
        val cal = Calendar.getInstance(tz).apply { timeInMillis = targetMs }
        val solarM = cal.get(Calendar.MONTH) + 1
        val solarD = cal.get(Calendar.DAY_OF_MONTH)
        return "农历${lunarStr}-${solarM}/${solarD} $hhmm"
    }
    return "${ev.month}/${ev.day} $hhmm"
}

fun formatRemainingMinutes(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val diffMs = targetMillis - nowMillis
    if (diffMs <= 0L) return "即将提醒"
    val totalMins = ((diffMs + 59_999L) / 60_000L).coerceAtLeast(1L)
    val days = totalMins / (24L * 60L)
    val hours = (totalMins % (24L * 60L)) / 60L
    val mins = totalMins % 60L
    return buildString {
        if (days > 0L) append("${days}天")
        if (hours > 0L) append("${hours}小时")
        if (days == 0L && hours == 0L) {
            append("${mins.coerceAtLeast(1L)}分后")
        } else if (mins > 0L) {
            append("${mins}分后")
        } else {
            append("后")
        }
    }
}
