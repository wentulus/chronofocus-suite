package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.audio.ToneSynthesizer
import com.example.ui.theme.AppIcons

@Composable
fun UnifiedReminderSection(
    vibrate: Boolean,
    onVibrateChanged: (Boolean) -> Unit,
    audioMode: ReminderAudioMode,
    onAudioModeChanged: (ReminderAudioMode) -> Unit,
    selectedSoundType: AlarmSoundType,
    selectedSoundUri: String?,
    selectedDisplayName: String?,
    onSoundSelected: (AlarmSoundType, String?, String) -> Unit,
    repeatCount: Int,
    onRepeatCountChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showRingtonePicker by remember { mutableStateOf(false) }
    var lastActiveAudioMode by remember {
        mutableStateOf(if (audioMode == ReminderAudioMode.NONE) ReminderAudioMode.SOUND_ONLY else audioMode)
    }
    if (audioMode != ReminderAudioMode.NONE) {
        lastActiveAudioMode = audioMode
    }

    val isAudioEnabled = audioMode != ReminderAudioMode.NONE
    val sliderPos = if (repeatCount <= 0) 11f else repeatCount.coerceIn(1, 10).toFloat()
    val countLabel = if (repeatCount <= 0) "持续" else "${repeatCount}次"
    val currentSoundLabel = selectedDisplayName?.takeIf { it.isNotBlank() } ?: selectedSoundType.displayName

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 震动
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("震动", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Switch(checked = vibrate, onCheckedChange = onVibrateChanged)
        }

        // 2. 提示音（同一行放置：提示音 + 铃声/语音/铃声语音交替 + 开关）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("提示音", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            Row(
                modifier = Modifier
                    .weight(1f)
                    .alpha(if (isAudioEnabled) 1f else 0.42f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    ReminderAudioMode.SOUND_ONLY to "铃声",
                    ReminderAudioMode.VOICE_ONLY to "语音",
                    ReminderAudioMode.ALTERNATING to "铃声语音交替"
                ).forEach { (mode, text) ->
                    val selected = isAudioEnabled && lastActiveAudioMode == mode
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .weight(if (mode == ReminderAudioMode.ALTERNATING) 1.55f else 1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = if (selected) 1.dp else 0.6.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                ToneSynthesizer.playWheelTick()
                                lastActiveAudioMode = mode
                                onAudioModeChanged(mode)
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 3.dp)) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Switch(
                checked = isAudioEnabled,
                onCheckedChange = { enabled ->
                    onAudioModeChanged(if (enabled) lastActiveAudioMode else ReminderAudioMode.NONE)
                }
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

        // 3. 铃声选择（点击打开独立新页面）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { showRingtonePicker = true }
                .padding(vertical = 10.dp, horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("铃声选择", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = currentSoundLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(150.dp),
                    textAlign = TextAlign.End
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = AppIcons.Filled.KeyboardArrowRight,
                    contentDescription = "打开铃声选择页面",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

        // 4. 响动次数（缩短滑块避免触及屏幕边缘，顶部显示持续，底部显示 ∞）
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("响动次数", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .align(Alignment.CenterHorizontally)
            ) {
                Slider(
                    value = sliderPos,
                    onValueChange = { raw ->
                        val rounded = kotlin.math.round(raw).toInt().coerceIn(1, 11)
                        onRepeatCountChanged(if (rounded >= 11) 0 else rounded)
                    },
                    valueRange = 1f..11f,
                    steps = 9,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("1次", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("5次", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("∞", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    if (showRingtonePicker) {
        RingtonePickerFullScreen(
            selectedSoundType = selectedSoundType,
            selectedSoundUri = selectedSoundUri,
            selectedDisplayName = selectedDisplayName,
            onSelected = { s, u, name ->
                onSoundSelected(s, u, name)
            },
            onDismiss = { showRingtonePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenEditorScaffold(
    title: String,
    confirmText: String = "保存",
    cancelText: String = "取消",
    confirmEnabled: Boolean = true,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmTestTag: String = "editor_confirm_btn",
    content: @Composable ColumnScope.() -> Unit
) {
    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val focusDismissModifier = rememberFocusDismissModifier()
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .then(focusDismissModifier),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        if (onDelete != null) {
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.testTag("editor_delete_btn")
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.DeleteOutline,
                                    contentDescription = "删除此项",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .height(48.dp)
                                .width(120.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(cancelText, fontWeight = FontWeight.Medium)
                        }

                        Button(
                            onClick = onConfirm,
                            enabled = confirmEnabled,
                            modifier = Modifier
                                .height(48.dp)
                                .width(120.dp)
                                .testTag(confirmTestTag),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(confirmText, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content
            )
        }
    }
}
