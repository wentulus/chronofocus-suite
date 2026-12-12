package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.data.ScheduleEventEntity
import com.example.lunar.LunarCalendarHelper
import com.example.ui.ClockTickState
import com.example.ui.components.DragToDeleteContainer
import com.example.ui.components.InertialWheelPicker
import com.example.ui.theme.AppIcons
import com.example.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScheduleScreen(
    clockState: ClockTickState,
    schedules: List<ScheduleEventEntity>,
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
    syncStatus: String? = null,
    onClearSyncStatus: () -> Unit = {},
    onExportIcs: () -> String = { "" },
    onImportIcs: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val baseCalendar = remember { Calendar.getInstance() }
    val initialPage = 600
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { 1200 })
    val scope = rememberCoroutineScope()
    var localSyncNote by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val icsText = onExportIcs()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(icsText.toByteArray(StandardCharsets.UTF_8))
                }
            }.onSuccess {
                localSyncNote = "已导出 Google 日历兼容文件 (.ics)"
            }.onFailure {
                localSyncNote = "导出日历失败，请重试"
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)?.use {
                    it.readText()
                } ?: ""
            }.onSuccess { raw ->
                localSyncNote = null
                onImportIcs(raw)
            }.onFailure {
                localSyncNote = "读取日历文件失败，请确认文件格式"
            }
        }
    }

    var selectedYear by remember { mutableIntStateOf(baseCalendar.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(baseCalendar.get(Calendar.MONTH) + 1) }
    var selectedDay by remember { mutableIntStateOf(baseCalendar.get(Calendar.DAY_OF_MONTH)) }
    var showYearMonthPicker by remember { mutableStateOf(false) }

    var editingSchedule by remember { mutableStateOf<ScheduleEventEntity?>(null) }
    var showScheduleEditor by remember { mutableStateOf(false) }

    val displayedCal = remember(pagerState.currentPage) {
        (baseCalendar.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, pagerState.currentPage - initialPage)
        }
    }
    val displayYear = displayedCal.get(Calendar.YEAR)
    val displayMonth = displayedCal.get(Calendar.MONTH) + 1
    val localSchedules = remember(schedules) { schedules.filter { it.cityId == null } }

    DragToDeleteContainer(modifier = modifier.fillMaxSize()) { dragState ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showYearMonthPicker = true }
                                .testTag("calendar_year_month_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${displayYear}年 ${displayMonth}月",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(AppIcons.Filled.ExpandMore, contentDescription = "选择年月", modifier = Modifier.size(18.dp))
                            }
                        }

                        TextButton(onClick = {
                            val now = Calendar.getInstance()
                            selectedYear = now.get(Calendar.YEAR)
                            selectedMonth = now.get(Calendar.MONTH) + 1
                            selectedDay = now.get(Calendar.DAY_OF_MONTH)
                            scope.launch { pagerState.animateScrollToPage(initialPage) }
                        }) {
                            Text("回到今天")
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    val weekHeaders = listOf("一", "二", "三", "四", "五", "六", "日")
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekHeaders.forEachIndexed { i, h ->
                            Text(
                                text = h,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (i >= 5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    HorizontalPager(
                        state = pagerState,
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                    ) { page ->
                        val pageCal = (baseCalendar.clone() as Calendar).apply {
                            set(Calendar.DAY_OF_MONTH, 1)
                            add(Calendar.MONTH, page - initialPage)
                        }
                        MonthGridPage(
                            year = pageCal.get(Calendar.YEAR),
                            month = pageCal.get(Calendar.MONTH) + 1,
                            selectedYear = selectedYear,
                            selectedMonth = selectedMonth,
                            selectedDay = selectedDay,
                            schedules = localSchedules,
                            onSelectDay = { y, m, d ->
                                selectedYear = y
                                selectedMonth = m
                                selectedDay = d
                            }
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    val selectedInfo = remember(selectedYear, selectedMonth, selectedDay) {
                        LunarCalendarHelper.getLunarInfo(selectedYear, selectedMonth, selectedDay)
                    }
                    Text(
                        text = "${selectedInfo.gregorianYear}年${selectedInfo.gregorianMonth}月${selectedInfo.gregorianDay}日 · 农历 ${selectedInfo.lunarMonthText}${selectedInfo.lunarDayText}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${selectedInfo.yearGanZhi}年 · ${selectedInfo.monthGanZhi}月 · ${selectedInfo.dayGanZhi}日" +
                            (selectedInfo.solarTerm?.let { " · $it" } ?: "") +
                            (selectedInfo.festival?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            item {
                val enabledCount = localSchedules.count { it.isEnabled }
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 1.5.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.48f)
                    )
                    Spacer(Modifier.height(10.dp))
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
                                AppIcons.Filled.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "日程提醒",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = "$enabledCount/${localSchedules.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("text/calendar", "text/*", "*/*")) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("schedule_import_ics_btn")
                            ) {
                                Text("导入", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { exportLauncher.launch("chronos_google_calendar.ics") },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("schedule_export_ics_btn")
                            ) {
                                Text("导出", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                val activeBanner = syncStatus ?: localSyncNote
                if (!activeBanner.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = activeBanner,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    localSyncNote = null
                                    onClearSyncStatus()
                                },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "关闭提示", modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            if (localSchedules.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(AppIcons.Filled.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "选中日期后点击右下角“+”新建日程，支持农历/公历年循环及每周重复。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                itemsIndexed(localSchedules, key = { _, e -> e.id }) { idx, ev ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                    val nextAt = remember(ev, clockState.minute) {
                        if (ev.isEnabled) AlarmScheduler.computeScheduleEventTriggerMillis(ev) else null
                    }
                    val timeStr = formatScheduleDateTimeText(ev, nextAt)
                    val displayTitle = ev.title.ifBlank { "日程提醒" }
                    SimplifiedScheduleOrAlarmRow(
                        timeText = timeStr,
                        contentText = displayTitle,
                        repeatText = formatScheduleRepeatText(ev),
                        remainingText = if (nextAt != null) formatRemainingMinutes(nextAt) else "已关闭",
                        enabled = ev.isEnabled,
                        dragState = dragState,
                        dragLabel = "$timeStr $displayTitle",
                        onDragDelete = { onDeleteSchedule(ev) },
                        onClick = {
                            editingSchedule = ev
                            showScheduleEditor = true
                        },
                        onToggle = { onToggleSchedule(ev) }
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
                    editingSchedule = null
                    showScheduleEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_schedule_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建日程")
            }
        }
    }

    if (showScheduleEditor) {
        ScheduleEditorFullScreen(
            existingEvent = editingSchedule,
            initialYear = editingSchedule?.year ?: selectedYear,
            initialMonth = editingSchedule?.month ?: selectedMonth,
            initialDay = editingSchedule?.day ?: selectedDay,
            cityName = null,
            onDelete = editingSchedule?.let { target ->
                {
                    onDeleteSchedule(target)
                    showScheduleEditor = false
                }
            },
            onDismiss = { showScheduleEditor = false },
            onSave = { title, y, m, d, h, min, repeatMode, repeatMask, customMin, sound, uri, displayName, audioMode, repeatCount, vib ->
                onSaveSchedule(
                    editingSchedule?.id ?: 0L,
                    title, y, m, d, h, min,
                    repeatMode, repeatMask, customMin,
                    sound, uri, displayName, audioMode, repeatCount, vib,
                    null, null
                )
                showScheduleEditor = false
            }
        )
    }

    if (showYearMonthPicker) {
        YearMonthWheelDialog(
            initialYear = displayYear,
            initialMonth = displayMonth,
            onDismiss = { showYearMonthPicker = false },
            onConfirm = { targetY, targetM ->
                val diffMonths = (targetY - baseCalendar.get(Calendar.YEAR)) * 12 +
                    (targetM - (baseCalendar.get(Calendar.MONTH) + 1))
                val targetPage = (initialPage + diffMonths).coerceIn(0, 1199)
                scope.launch { pagerState.scrollToPage(targetPage) }
                showYearMonthPicker = false
            }
        )
    }
}

@Composable
private fun MonthGridPage(
    year: Int,
    month: Int,
    selectedYear: Int,
    selectedMonth: Int,
    selectedDay: Int,
    schedules: List<ScheduleEventEntity>,
    onSelectDay: (Int, Int, Int) -> Unit
) {
    val todayCal = remember { Calendar.getInstance() }
    val tY = todayCal.get(Calendar.YEAR)
    val tM = todayCal.get(Calendar.MONTH) + 1
    val tD = todayCal.get(Calendar.DAY_OF_MONTH)

    val firstOfMonth = remember(year, month) {
        Calendar.getInstance().apply { set(year, month - 1, 1, 12, 0, 0) }
    }
    val leading = (firstOfMonth.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
    val daysInMonth = remember(year, month) {
        firstOfMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val totalCells = remember(leading, daysInMonth) {
        ((leading + daysInMonth + 6) / 7) * 7
    }
    val cursor = remember(year, month) {
        (firstOfMonth.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -leading) }
    }

    val cells = remember(year, month, totalCells) {
        val c = cursor.clone() as Calendar
        List(totalCells) {
            val cy = c.get(Calendar.YEAR)
            val cm = c.get(Calendar.MONTH) + 1
            val cd = c.get(Calendar.DAY_OF_MONTH)
            val info = LunarCalendarHelper.getLunarInfo(cy, cm, cd)
            c.add(Calendar.DAY_OF_MONTH, 1)
            Triple(Triple(cy, cm, cd), cy == year && cm == month, info)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        cells.chunked(7).forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                week.forEach { (dateTriple, isCurMonth, lunar) ->
                    val (cy, cm, cd) = dateTriple
                    val isSelected = cy == selectedYear && cm == selectedMonth && cd == selectedDay
                    val isToday = cy == tY && cm == tM && cd == tD
                    val hasSchedule = schedules.any { ev ->
                        when (ev.repeatMode) {
                            "LUNAR_YEARLY" -> ev.lunarMonth == lunar.lunarMonth && ev.lunarDay == lunar.lunarDay && !lunar.isLeapMonth
                            "SOLAR_YEARLY" -> ev.month == cm && ev.day == cd
                            "MONTHLY" -> ev.day == cd
                            else -> ev.year == cy && ev.month == cm && ev.day == cd
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(0.86f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    hasSchedule -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    isToday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                                    else -> MaterialTheme.colorScheme.background
                                }
                            )
                            .then(
                                if (isToday && !isSelected) {
                                    Modifier.border(1.2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                } else Modifier
                            )
                            .clickable { onSelectDay(cy, cm, cd) }
                            .padding(vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = cd.toString(),
                            style = TabularNumeralStyle.copy(
                                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                fontWeight = if (isToday || isSelected || hasSchedule) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                !isCurMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                else -> MaterialTheme.colorScheme.onBackground
                            }
                        )
                        Text(
                            text = lunar.shortBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                !isCurMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                lunar.isHighlightBadge -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                        if (hasSchedule) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearMonthWheelDialog(
    initialYear: Int,
    initialMonth: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val years = remember { (1970..2050).toList() }
    val months = remember { (1..12).toList() }
    var year by remember { mutableIntStateOf(initialYear.coerceIn(1970, 2050)) }
    var month by remember { mutableIntStateOf(initialMonth.coerceIn(1, 12)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择年月") },
        text = {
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
                    modifier = Modifier.width(120.dp)
                )
                Spacer(Modifier.width(12.dp))
                InertialWheelPicker(
                    items = months,
                    selectedIndex = (month - 1).coerceIn(0, 11),
                    onSelectedIndexChanged = { month = months[it] },
                    labelMapper = { "$it" },
                    unitSuffix = "月",
                    itemHeight = 46.dp,
                    visibleCount = 5,
                    modifier = Modifier.width(90.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(year, month) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
