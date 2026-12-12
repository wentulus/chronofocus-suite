package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.data.DEFAULT_FOCUS_TAGS
import com.example.service.FocusTimerService
import com.example.service.FocusTimerSnapshot
import com.example.service.PomodoroPhase
import com.example.ui.FocusAnalyticsSummary
import com.example.ui.theme.AppIcons
import com.example.ui.theme.TabularNumeralStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PomodoroWithAnalyticsPage(
    state: FocusTimerSnapshot,
    tags: List<String>,
    selfDisciplineMode: Boolean,
    analytics: FocusAnalyticsSummary,
    onSelectPhase: (PomodoroPhase) -> Unit,
    onSelectTag: (String) -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveCustomTag: (String) -> Unit,
    onRestoreDefaultTags: () -> Unit,
    onToggleSelfDiscipline: (Boolean) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onUpdateDefaults: (Int, Int, Int, Int, AlarmSoundType, String?, String?, ReminderAudioMode, Boolean, Int) -> Unit,
    onResetDefaults: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSettingsFullScreen by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }

    val chartColors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFF5B7FFF),
        Color(0xFF9B6BFF)
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "本轮 ${state.completedPomodorosInCycle}/${state.cyclesBeforeLongBreak} 圈",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    IconButton(
                        onClick = { showSettingsFullScreen = true },
                        modifier = Modifier.testTag("pomodoro_settings_btn")
                    ) {
                        Icon(AppIcons.Filled.Tune, contentDescription = "番茄钟参数设置")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PomodoroPhase.entries.forEach { phase ->
                        FilterChip(
                            selected = state.phase == phase,
                            onClick = { if (!state.isRunning) onSelectPhase(phase) },
                            enabled = !state.isRunning,
                            label = { Text(phase.label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                val total = state.totalSeconds.coerceAtLeast(1)
                val progress = (state.remainingSeconds.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                val ringColor = when (state.phase) {
                    PomodoroPhase.FOCUS -> MaterialTheme.colorScheme.primary
                    PomodoroPhase.SHORT_BREAK -> MaterialTheme.colorScheme.tertiary
                    PomodoroPhase.LONG_BREAK -> MaterialTheme.colorScheme.secondary
                }
                val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(204.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeW = 12.dp.toPx()
                        drawCircle(color = trackColor, style = Stroke(width = strokeW))
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = progress * 360f,
                            useCenter = false,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "%02d:%02d",
                                state.remainingSeconds / 60,
                                state.remainingSeconds % 60
                            ),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${state.phase.label} · ${state.tag}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ringColor
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (!state.isRunning) {
                    Button(
                        onClick = onStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("pomodoro_start_btn"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("开始${state.phase.label}", style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onStop,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(AppIcons.Filled.Stop, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("结束记录")
                        }
                        Button(
                            onClick = if (state.isPaused) onResume else onPause,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isPaused) Icons.Default.PlayArrow else AppIcons.Filled.Pause,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isPaused) "继续" else "暂停")
                        }
                    }
                }
            }
        }

        item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) }

        item {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("专注标签分类", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (DEFAULT_FOCUS_TAGS.any { it !in tags }) {
                            TextButton(onClick = onRestoreDefaultTags) {
                                Text("恢复默认")
                            }
                        }
                        OutlinedButton(onClick = { showAddTagDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("添加标签")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tags.forEach { tag ->
                        FilterChip(
                            selected = state.tag == tag,
                            onClick = { onSelectTag(tag) },
                            label = { Text(tag) },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "删除标签 $tag",
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { onRemoveCustomTag(tag) }
                                )
                            }
                        )
                    }
                }
            }
        }

        item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) }

        item {
            Text(
                text = "番茄钟专注分析",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (analytics.totalSessions == 0) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(AppIcons.Filled.Analytics, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("完成一次番茄钟后，将在此生成专注趋势与分类统计报告", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SmallKpiMetric("今日专注", "${analytics.todayMinutes} 分钟", AppIcons.Filled.Schedule, Modifier.weight(1f))
                        SmallKpiMetric("累计专注", "${analytics.totalMinutes} 分钟", AppIcons.Filled.Analytics, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SmallKpiMetric("完成率", "${analytics.completionRatePercent}% (${analytics.completedSessions}/${analytics.totalSessions})", Icons.Default.CheckCircle, Modifier.weight(1f))
                        SmallKpiMetric("连续专注", "${analytics.streakDays} 天", AppIcons.Filled.LocalFireDepartment, Modifier.weight(1f))
                    }
                }
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)) }

            item {
                Column {
                    Text("近7日专注趋势 (分钟)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    val maxVal = (analytics.dailyPoints.maxOfOrNull { it.minutes } ?: 1).coerceAtLeast(10)
                    val primary = MaterialTheme.colorScheme.primary
                    val secondary = MaterialTheme.colorScheme.secondary
                    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

                    Canvas(modifier = Modifier.fillMaxWidth().height(125.dp)) {
                        val count = analytics.dailyPoints.size.coerceAtLeast(1)
                        val slotW = size.width / count
                        val barW = (slotW * 0.48f).coerceAtMost(30.dp.toPx())
                        for (step in 0..2) {
                            val y = size.height * (step / 2f)
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        }
                        analytics.dailyPoints.forEachIndexed { idx, pt ->
                            val ratio = (pt.minutes.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                            val barH = (size.height * ratio).coerceAtLeast(if (pt.minutes > 0) 6.dp.toPx() else 2.dp.toPx())
                            drawRoundRect(
                                brush = Brush.verticalGradient(listOf(primary, secondary)),
                                topLeft = Offset(idx * slotW + (slotW - barW) / 2f, size.height - barH),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        analytics.dailyPoints.forEach { pt ->
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${pt.minutes}", style = TabularNumeralStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize), color = MaterialTheme.colorScheme.primary)
                                Text(pt.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)) }

            item {
                Column {
                    Text("专注领域占比", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Canvas(modifier = Modifier.size(104.dp)) {
                            var startAngle = -90f
                            val strokeW = 18.dp.toPx()
                            analytics.categoryStats.forEachIndexed { idx, stat ->
                                val sweep = (stat.ratio * 360f).coerceAtLeast(4f)
                                drawArc(
                                    color = chartColors[idx % chartColors.size],
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    style = Stroke(width = strokeW)
                                )
                                startAngle += sweep
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            analytics.categoryStats.forEachIndexed { idx, stat ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(chartColors[idx % chartColors.size]))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stat.tag, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Text("${stat.minutes}分 (${(stat.ratio * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)) }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("近期专注明细", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onClearHistory) {
                        Icon(AppIcons.Filled.DeleteSweep, contentDescription = "清空记录")
                    }
                }
            }

            itemsIndexed(analytics.recentSessions.take(10), key = { _, s -> s.id }) { idx, session ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                }
                val timeFmt = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(session.tag, style = MaterialTheme.typography.titleMedium)
                        Text(timeFmt.format(Date(session.startedAtMillis)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${(session.actualSeconds / 60).coerceAtLeast(1)} 分钟", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    if (showSettingsFullScreen) {
        PomodoroParametersFullScreen(
            initialFocus = state.focusMinutesSetting,
            initialShort = state.shortBreakMinutesSetting,
            initialLong = state.longBreakMinutesSetting,
            initialCycles = state.cyclesBeforeLongBreak,
            initialSound = runCatching { AlarmSoundType.valueOf(state.soundType) }.getOrDefault(AlarmSoundType.CHIME),
            initialSoundUri = state.soundUri,
            initialSoundName = state.soundName,
            initialAudioMode = ReminderAudioMode.fromString(state.audioMode, false),
            initialVibrate = state.vibrate,
            initialRepeatCount = state.repeatCount,
            showSelfDisciplineOption = true,
            selfDisciplineMode = selfDisciplineMode,
            onToggleSelfDiscipline = onToggleSelfDiscipline,
            onResetDefaults = {
                onResetDefaults()
                showSettingsFullScreen = false
            },
            onDismiss = { showSettingsFullScreen = false },
            onSave = { f, s, l, c, sound, uri, name, mode, vib, cnt ->
                onUpdateDefaults(f, s, l, c, sound, uri, name, mode, vib, cnt)
                showSettingsFullScreen = false
            }
        )
    }

    if (showAddTagDialog) {
        var newTag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTagDialog = false },
            title = { Text("新增专注标签分类") },
            text = {
                OutlinedTextField(
                    value = newTag,
                    onValueChange = { newTag = it },
                    placeholder = {
                        Text(
                            "例如：考研复习、吉他练习",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newTag.isNotBlank()) {
                        onAddTag(newTag)
                        onSelectTag(newTag.trim())
                    }
                    showAddTagDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTagDialog = false }) { Text("取消") }
            }
        )
    }
}
