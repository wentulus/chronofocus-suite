package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.ScheduleEventEntity
import com.example.data.WorldCityEntity
import com.example.ui.ClockTickState
import com.example.ui.GLOBAL_CITY_PRESETS
import com.example.ui.WorldCityPreset
import com.example.ui.components.DragToDeleteContainer
import com.example.ui.components.DragToDeleteState
import com.example.ui.components.longPressDragToDelete
import com.example.ui.resolveTimezoneCityCountry
import com.example.ui.theme.AppIcons
import com.example.ui.theme.TabularNumeralStyle
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun TimezoneContent(
    clockState: ClockTickState,
    worldCities: List<WorldCityEntity>,
    schedules: List<ScheduleEventEntity>,
    onAddWorldCity: (WorldCityPreset) -> Unit,
    onDeleteWorldCity: (WorldCityEntity) -> Unit,
    onSaveSchedule: (
        existingId: Long,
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
        vibrate: Boolean,
        cityId: Long?,
        timezoneId: String?
    ) -> Unit,
    onToggleSchedule: (ScheduleEventEntity) -> Unit,
    onDeleteSchedule: (ScheduleEventEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddCityDialog by remember { mutableStateOf(false) }
    var targetCityForSchedule by remember { mutableStateOf<WorldCityEntity?>(null) }
    var editingCitySchedule by remember { mutableStateOf<ScheduleEventEntity?>(null) }
    var showScheduleEditor by remember { mutableStateOf(false) }

    val nowMillis = remember(clockState.hour, clockState.minute, clockState.second) {
        System.currentTimeMillis()
    }
    val activeLocalTz = remember(clockState.dateLabel, clockState.hour, clockState.minute) {
        TimeZone.getDefault()
    }
    val activeUtcText = remember(activeLocalTz.id, clockState.minute) {
        formatUtcOffset(activeLocalTz.getOffset(nowMillis))
    }
    val activeCityCountry = remember(activeLocalTz.id) {
        resolveTimezoneCityCountry(activeLocalTz.id)
    }
    val activeDateFmt = remember(activeLocalTz.id) {
        SimpleDateFormat("M月d日 E", Locale.SIMPLIFIED_CHINESE).apply { timeZone = activeLocalTz }
    }

    DragToDeleteContainer(modifier = modifier.fillMaxSize()) { dragState ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("系统基准时区", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = activeUtcText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                        Text(
                            text = activeCityCountry.first,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (activeCityCountry.second.isNotBlank()) {
                            Text(
                                text = activeCityCountry.second,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = activeDateFmt.format(Date(nowMillis)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = String.format(Locale.US, "%02d:%02d", clockState.hour, clockState.minute),
                            style = TabularNumeralStyle.copy(
                                fontSize = MaterialTheme.typography.titleLarge.fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1
                        )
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
                Text("国际城市时区", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }

            if (worldCities.isEmpty()) {
                item {
                    Text(
                        text = "尚未添加国际城市。点击右下角“+”可添加全球城市，对比各地时间并在对应城市时区下创建日程提醒。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            } else {
                itemsIndexed(worldCities, key = { _, c -> c.id }) { idx, city ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                    val citySchedules = schedules.filter { it.cityId == city.id }
                    WorldCityRowBlock(
                        city = city,
                        localTz = activeLocalTz,
                        nowMillis = nowMillis,
                        citySchedules = citySchedules,
                        dragState = dragState,
                        onAddCitySchedule = {
                            targetCityForSchedule = city
                            editingCitySchedule = null
                            showScheduleEditor = true
                        },
                        onEditCitySchedule = { ev ->
                            targetCityForSchedule = city
                            editingCitySchedule = ev
                            showScheduleEditor = true
                        },
                        onDeleteCity = { onDeleteWorldCity(city) },
                        onToggleSchedule = onToggleSchedule,
                        onDeleteSchedule = onDeleteSchedule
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
                .padding(bottom = 20.dp, end = 4.dp)
        ) {
            FloatingActionButton(
                onClick = { showAddCityDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_world_city_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "添加国际城市时区")
            }
        }
    }

    if (showAddCityDialog) {
        AddWorldCityDialog(
            existingTimezones = worldCities.map { it.timezoneId }.toSet(),
            onAdd = { preset ->
                onAddWorldCity(preset)
                showAddCityDialog = false
            },
            onDismiss = { showAddCityDialog = false }
        )
    }

    if (showScheduleEditor && targetCityForSchedule != null) {
        val city = targetCityForSchedule!!
        val tzCal = remember(city.timezoneId) { Calendar.getInstance(TimeZone.getTimeZone(city.timezoneId)) }
        val initY = editingCitySchedule?.year ?: tzCal.get(Calendar.YEAR)
        val initM = editingCitySchedule?.month ?: (tzCal.get(Calendar.MONTH) + 1)
        val initD = editingCitySchedule?.day ?: tzCal.get(Calendar.DAY_OF_MONTH)

        ScheduleEditorFullScreen(
            existingEvent = editingCitySchedule,
            initialYear = initY,
            initialMonth = initM,
            initialDay = initD,
            cityName = city.cityName,
            timezoneId = city.timezoneId,
            onDelete = editingCitySchedule?.let { target ->
                {
                    onDeleteSchedule(target)
                    showScheduleEditor = false
                }
            },
            onDismiss = { showScheduleEditor = false },
            onSave = { title, y, m, d, h, min, repeatMode, repeatMask, customMin, sound, uri, displayName, audioMode, repeatCount, vib ->
                onSaveSchedule(
                    editingCitySchedule?.id ?: 0L,
                    title, y, m, d, h, min,
                    repeatMode, repeatMask, customMin,
                    sound, uri, displayName, audioMode, repeatCount, vib,
                    city.id, city.timezoneId
                )
                showScheduleEditor = false
            }
        )
    }
}

@Composable
private fun WorldCityRowBlock(
    city: WorldCityEntity,
    localTz: TimeZone,
    nowMillis: Long,
    citySchedules: List<ScheduleEventEntity>,
    dragState: DragToDeleteState,
    onAddCitySchedule: () -> Unit,
    onEditCitySchedule: (ScheduleEventEntity) -> Unit,
    onDeleteCity: () -> Unit,
    onToggleSchedule: (ScheduleEventEntity) -> Unit,
    onDeleteSchedule: (ScheduleEventEntity) -> Unit
) {
    val tz = remember(city.timezoneId) { TimeZone.getTimeZone(city.timezoneId) }
    val diffHours = (tz.getOffset(nowMillis) - localTz.getOffset(nowMillis)) / 3_600_000.0
    val diffLabel = when {
        diffHours == 0.0 -> "与本地同区"
        diffHours > 0 -> "比本地快 ${formatHoursDiff(diffHours)}"
        else -> "比本地晚 ${formatHoursDiff(-diffHours)}"
    }

    val localCal = remember(localTz.id, nowMillis / 60_000L) {
        Calendar.getInstance(localTz).apply { timeInMillis = nowMillis }
    }
    val cityCal = remember(city.timezoneId, nowMillis / 60_000L) {
        Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
    }
    val localDayOrdinal = localCal.get(Calendar.YEAR) * 1000L + localCal.get(Calendar.DAY_OF_YEAR)
    val cityDayOrdinal = cityCal.get(Calendar.YEAR) * 1000L + cityCal.get(Calendar.DAY_OF_YEAR)
    val crossDayLabel = when {
        cityDayOrdinal > localDayOrdinal -> "明日"
        cityDayOrdinal < localDayOrdinal -> "昨日"
        else -> null
    }
    val isCrossDay = crossDayLabel != null

    val cityDateFmt = remember(city.timezoneId) {
        SimpleDateFormat("M月d日 E", Locale.SIMPLIFIED_CHINESE).apply { timeZone = tz }
    }
    val cityTimeFmt = remember(city.timezoneId) {
        SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isCrossDay) {
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f))
                        .border(
                            1.2.dp,
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.62f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                } else {
                    Modifier.padding(vertical = 4.dp)
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .longPressDragToDelete(
                    dragState = dragState,
                    label = "${city.cityName} · ${city.countryName}",
                    onDelete = onDeleteCity
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                val cityUtcText = formatUtcOffset(tz.getOffset(nowMillis))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = cityUtcText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCrossDay) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Text(
                        text = city.cityName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = city.countryName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = diffLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCrossDay) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                    if (crossDayLabel != null) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiary
                        ) {
                            Text(
                                text = "跨天",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(
                    text = cityDateFmt.format(Date(nowMillis)),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isCrossDay) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCrossDay) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    cityTimeFmt.format(Date(nowMillis)),
                    style = TabularNumeralStyle.copy(
                        fontSize = MaterialTheme.typography.titleLarge.fontSize,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isCrossDay) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onBackground
                )
            }

            IconButton(onClick = onAddCitySchedule, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Add, contentDescription = "添加城市日程", tint = MaterialTheme.colorScheme.primary)
            }
        }

        citySchedules.forEach { ev ->
            val triggerMillis = AlarmScheduler.computeScheduleEventTriggerMillis(ev, nowMillis)
            val ownerLocalFmt = SimpleDateFormat("M/d HH:mm", Locale.US)
            val scheduleDateTime = formatScheduleDateTimeText(ev, triggerMillis)
            val evTitle = ev.title.ifBlank { "日程提醒" }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .longPressDragToDelete(
                        dragState = dragState,
                        label = "${city.cityName} $scheduleDateTime $evTitle",
                        onDelete = { onDeleteSchedule(ev) }
                    )
                    .padding(top = 6.dp, start = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onEditCitySchedule(ev) }
                        .padding(vertical = 6.dp, horizontal = 6.dp)
                ) {
                    Text(
                        text = "${city.cityName} $scheduleDateTime | $evTitle",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "本地 ${ownerLocalFmt.format(Date(triggerMillis))} · ${formatRemainingMinutes(triggerMillis, nowMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(6.dp))
                Switch(checked = ev.isEnabled, onCheckedChange = { onToggleSchedule(ev) })
            }
        }
    }
}

@Composable
private fun AddWorldCityDialog(
    existingTimezones: Set<String>,
    onAdd: (WorldCityPreset) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val now = remember { System.currentTimeMillis() }
    val list = remember(query, existingTimezones) {
        GLOBAL_CITY_PRESETS.filter {
            it.timezoneId !in existingTimezones &&
                (query.isBlank() ||
                    it.cityName.contains(query, true) ||
                    it.countryName.contains(query, true) ||
                    it.timezoneId.contains(query, true))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加国际城市时区") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索城市、国家或时区...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(list) { preset ->
                        val utcText = remember(preset.timezoneId) {
                            val offsetHrs = TimeZone.getTimeZone(preset.timezoneId).getOffset(now) / 3_600_000.0
                            val whole = offsetHrs.toInt()
                            val mins = kotlin.math.abs(((offsetHrs - whole) * 60).toInt())
                            val sign = if (offsetHrs >= 0) "+" else ""
                            if (mins == 0) "UTC$sign$whole" else "UTC$sign$whole:${String.format(Locale.US, "%02d", mins)}"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onAdd(preset) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(AppIcons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("${preset.cityName} · ${preset.countryName}", style = MaterialTheme.typography.titleMedium)
                                    Text("$utcText · ${preset.timezoneId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Icon(Icons.Default.Add, contentDescription = "添加", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

private fun formatUtcOffset(offsetMillis: Int): String {
    val offsetHrs = offsetMillis / 3_600_000.0
    val whole = offsetHrs.toInt()
    val mins = kotlin.math.abs(((offsetHrs - whole) * 60).toInt())
    val sign = if (offsetHrs >= 0) "+" else ""
    return if (mins == 0) "UTC$sign$whole" else "UTC$sign$whole:${String.format(Locale.US, "%02d", mins)}"
}

private fun formatHoursDiff(hours: Double): String {
    val whole = hours.toInt()
    val mins = ((hours - whole) * 60).toInt()
    return if (mins == 0) "${whole}小时" else "${whole}小时${mins}分"
}
