package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.ui.CountdownState
import com.example.ui.StopwatchState
import com.example.ui.components.InertialWheelPicker
import com.example.ui.components.UnifiedReminderSection
import com.example.ui.theme.AppIcons
import com.example.ui.theme.TabularNumeralStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StopwatchContent(
    state: StopwatchState,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    onLap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fastestLap = state.laps.minByOrNull { it.lapMillis }?.index
    val slowestLap = state.laps.maxByOrNull { it.lapMillis }?.index

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val primary = MaterialTheme.colorScheme.primary
                val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                val secFraction = ((state.elapsedMillis % 60_000L) / 60_000f)

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(214.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 8.dp.toPx()
                        drawCircle(color = track, style = Stroke(width = stroke))
                        drawArc(
                            color = primary,
                            startAngle = -90f,
                            sweepAngle = secFraction * 360f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        val dotAngle = (secFraction * 360f - 90f) * PI / 180.0
                        val r = size.minDimension / 2f
                        drawCircle(
                            color = primary,
                            radius = 6.dp.toPx(),
                            center = Offset(
                                size.width / 2f + (r * cos(dotAngle)).toFloat(),
                                size.height / 2f + (r * sin(dotAngle)).toFloat()
                            )
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = formatStopwatchTime(state.elapsedMillis),
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (state.isRunning) "秒表计时中" else if (state.elapsedMillis > 0) "已暂停" else "准备就绪",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = if (state.isRunning) onLap else onReset,
                        enabled = state.isRunning || state.elapsedMillis > 0L,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(if (state.isRunning) AppIcons.Filled.Flag else Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isRunning) "计次" else "复位")
                    }

                    Button(
                        onClick = onToggle,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(if (state.isRunning) AppIcons.Filled.Pause else Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isRunning) "暂停" else if (state.elapsedMillis > 0) "继续" else "开始")
                    }
                }
            }
        }

        if (state.laps.isNotEmpty()) {
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "计次记录 (${state.laps.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            itemsIndexed(state.laps, key = { _, lap -> lap.index }) { idx, lap ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("计次 ${lap.index}", style = MaterialTheme.typography.titleMedium)
                        if (state.laps.size >= 2 && lap.index == fastestLap) {
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Text("最快", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        } else if (state.laps.size >= 2 && lap.index == slowestLap) {
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text("最慢", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("+${formatStopwatchTime(lap.lapMillis)}", style = TabularNumeralStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                        Text("累计 ${formatStopwatchTime(lap.totalMillis)}", style = TabularNumeralStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun CountdownContent(
    state: CountdownState,
    onSetDuration: (Int, String?) -> Unit,
    onUpdateReminderOptions: (AlarmSoundType, String?, String?, ReminderAudioMode, Boolean, Int) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hours = remember { (0..23).toList() }
    val sixty = remember { (0..59).toList() }

    var wheelH by remember(state.totalSeconds) { mutableIntStateOf(state.totalSeconds / 3600) }
    var wheelM by remember(state.totalSeconds) { mutableIntStateOf((state.totalSeconds % 3600) / 60) }
    var wheelS by remember(state.totalSeconds) { mutableIntStateOf(state.totalSeconds % 60) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!state.isRunning && !state.isPaused) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InertialWheelPicker(
                            items = hours,
                            selectedIndex = wheelH.coerceIn(0, 23),
                            onSelectedIndexChanged = {
                                wheelH = hours[it]
                                onSetDuration(wheelH * 3600 + wheelM * 60 + wheelS, null)
                            },
                            labelMapper = { String.format(Locale.US, "%02d", it) },
                            unitSuffix = "时",
                            itemHeight = 48.dp,
                            visibleCount = 5,
                            modifier = Modifier.width(96.dp)
                        )
                        Text(":", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                        InertialWheelPicker(
                            items = sixty,
                            selectedIndex = wheelM.coerceIn(0, 59),
                            onSelectedIndexChanged = {
                                wheelM = sixty[it]
                                onSetDuration(wheelH * 3600 + wheelM * 60 + wheelS, null)
                            },
                            labelMapper = { String.format(Locale.US, "%02d", it) },
                            unitSuffix = "分",
                            itemHeight = 48.dp,
                            visibleCount = 5,
                            modifier = Modifier.width(96.dp)
                        )
                        Text(":", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                        InertialWheelPicker(
                            items = sixty,
                            selectedIndex = wheelS.coerceIn(0, 59),
                            onSelectedIndexChanged = {
                                wheelS = sixty[it]
                                onSetDuration(wheelH * 3600 + wheelM * 60 + wheelS, null)
                            },
                            labelMapper = { String.format(Locale.US, "%02d", it) },
                            unitSuffix = "秒",
                            itemHeight = 48.dp,
                            visibleCount = 5,
                            modifier = Modifier.width(96.dp)
                        )
                    }
                } else {
                    val total = state.totalSeconds.coerceAtLeast(1)
                    val progress = (state.remainingSeconds.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    val primary = MaterialTheme.colorScheme.primary
                    val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(204.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeW = 10.dp.toPx()
                            drawCircle(color = track, style = Stroke(width = strokeW))
                            drawArc(
                                color = primary,
                                startAngle = -90f,
                                sweepAngle = progress * 360f,
                                useCenter = false,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatHms(state.remainingSeconds),
                                style = MaterialTheme.typography.displayMedium
                            )
                            Text(
                                text = if (state.isPaused) "已暂停" else state.label.ifBlank { "倒计时中" },
                                style = MaterialTheme.typography.labelLarge,
                                color = primary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onReset,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("复位")
                    }
                    Button(
                        onClick = if (state.isRunning && !state.isPaused) onPause else onStartOrResume,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(if (state.isRunning && !state.isPaused) AppIcons.Filled.Pause else Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                state.isRunning && !state.isPaused -> "暂停"
                                state.isPaused -> "继续"
                                else -> "开始倒计时"
                            }
                        )
                    }
                }
            }
        }

        item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) }

        item {
            UnifiedReminderSection(
                vibrate = state.vibrate,
                onVibrateChanged = { vib ->
                    onUpdateReminderOptions(
                        state.soundType, state.soundUri, state.soundDisplayName,
                        state.audioMode, vib, state.repeatCount
                    )
                },
                audioMode = state.audioMode,
                onAudioModeChanged = { mode ->
                    onUpdateReminderOptions(
                        state.soundType, state.soundUri, state.soundDisplayName,
                        mode, state.vibrate, state.repeatCount
                    )
                },
                selectedSoundType = state.soundType,
                selectedSoundUri = state.soundUri,
                selectedDisplayName = state.soundDisplayName,
                onSoundSelected = { s, uri, name ->
                    onUpdateReminderOptions(s, uri, name, state.audioMode, state.vibrate, state.repeatCount)
                },
                repeatCount = state.repeatCount,
                onRepeatCountChanged = { cnt ->
                    onUpdateReminderOptions(
                        state.soundType, state.soundUri, state.soundDisplayName,
                        state.audioMode, state.vibrate, cnt
                    )
                }
            )
        }
    }
}

private fun formatStopwatchTime(millis: Long): String {
    val totalSec = millis / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val centi = (millis % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", mins, secs, centi)
}

private fun formatHms(totalSec: Int): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}
