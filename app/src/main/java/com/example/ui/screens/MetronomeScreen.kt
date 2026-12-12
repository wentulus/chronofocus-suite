package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.MetronomeAudioClipDecoder
import com.example.audio.MetronomeSoundType
import com.example.audio.SystemAudioEntry
import com.example.audio.SystemRingtoneHelper
import com.example.audio.ToneSynthesizer
import com.example.ui.MetronomeState
import com.example.ui.components.InertialWheelPicker
import com.example.ui.components.SoundOptionRowWithPreview
import com.example.ui.theme.AppIcons
import com.example.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun MetronomeContent(
    state: MetronomeState,
    onSetBpm: (Int) -> Unit,
    onSetTimeSignature: (Int, Int) -> Unit,
    onSetSound: (MetronomeSoundType, String?, String?) -> Unit,
    onSetDuration: (Int) -> Unit,
    onTapTempo: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bpmList = remember { (30..240).toList() }
    val beatNumerators = remember { (1..16).toList() }
    val beatDenominators = remember { listOf(2, 4, 8, 16) }
    val durationMinutesList = remember { (0..10).toList() }
    var showSoundPicker by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val visibleDots = state.beatsPerBar.coerceAtMost(8)
                    for (beat in 1..visibleDots) {
                        val active = state.isPlaying && ((state.currentBeat - 1) % visibleDots) + 1 == beat
                        val isAccent = beat == 1
                        val targetColor = when {
                            active && isAccent -> MaterialTheme.colorScheme.secondary
                            active -> MaterialTheme.colorScheme.primary
                            isAccent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        }
                        val animColor by animateColorAsState(targetColor, label = "beat_dot")
                        Box(
                            modifier = Modifier
                                .size(if (isAccent) 20.dp else 14.dp)
                                .clip(CircleShape)
                                .background(animColor)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1.1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("拍号", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            InertialWheelPicker(
                                items = beatNumerators,
                                selectedIndex = beatNumerators.indexOf(state.beatsPerBar).coerceAtLeast(0),
                                onSelectedIndexChanged = { onSetTimeSignature(beatNumerators[it], state.beatUnit) },
                                labelMapper = { "$it" },
                                itemHeight = 46.dp,
                                visibleCount = 5,
                                selectedFontSize = 21.sp,
                                modifier = Modifier.width(44.dp)
                            )
                            Text("/", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 2.dp))
                            InertialWheelPicker(
                                items = beatDenominators,
                                selectedIndex = beatDenominators.indexOf(state.beatUnit).coerceAtLeast(1),
                                onSelectedIndexChanged = { onSetTimeSignature(state.beatsPerBar, beatDenominators[it]) },
                                labelMapper = { "$it" },
                                itemHeight = 46.dp,
                                visibleCount = 5,
                                selectedFontSize = 21.sp,
                                modifier = Modifier.width(44.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${state.beatsPerBar}/${state.beatUnit}拍",
                            style = TabularNumeralStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("拍速", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        InertialWheelPicker(
                            items = bpmList,
                            selectedIndex = (state.bpm - 30).coerceIn(0, bpmList.lastIndex),
                            onSelectedIndexChanged = { idx -> onSetBpm(bpmList[idx]) },
                            labelMapper = { "$it" },
                            itemHeight = 46.dp,
                            visibleCount = 5,
                            circular = true,
                            enableTickSound = !state.isPlaying,
                            selectedFontSize = 23.sp,
                            modifier = Modifier.width(88.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${state.bpm} BPM",
                            style = TabularNumeralStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Column(
                        modifier = Modifier.weight(0.95f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("时长", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        InertialWheelPicker(
                            items = durationMinutesList,
                            selectedIndex = state.durationMinutes.coerceIn(0, 10),
                            onSelectedIndexChanged = { onSetDuration(durationMinutesList[it]) },
                            labelMapper = { if (it == 0) "持续" else "${it}分" },
                            itemHeight = 46.dp,
                            visibleCount = 5,
                            selectedFontSize = 20.sp,
                            modifier = Modifier.width(82.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (state.durationMinutes == 0) "持续" else "${state.durationMinutes}分",
                            style = TabularNumeralStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (state.durationMinutes > 0) {
                    val rem = if (state.isPlaying) state.remainingSeconds else state.durationMinutes * 60
                    Text(
                        text = String.format(Locale.US, "定时剩余 %02d:%02d", rem / 60, rem % 60),
                        style = TabularNumeralStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.height(10.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onTapTempo,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(AppIcons.Filled.TouchApp, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("点击测速")
                    }

                    Button(
                        onClick = onToggle,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isPlaying) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(if (state.isPlaying) AppIcons.Filled.Pause else Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isPlaying) "停止节拍" else "开始节拍")
                    }
                }
            }
        }

        item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showSoundPicker = true }
                    .padding(vertical = 10.dp, horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("节拍音效", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(12.dp))
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val soundLabel = state.soundDisplayName
                        ?.takeIf { !state.soundUri.isNullOrBlank() && it.isNotBlank() }
                        ?: state.soundType.displayName
                    Text(
                        text = soundLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        AppIcons.Filled.KeyboardArrowRight,
                        contentDescription = "选择节拍音效",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showSoundPicker) {
        MetronomeSoundPickerFullScreen(
            selectedSound = state.soundType,
            selectedSoundUri = state.soundUri,
            selectedDisplayName = state.soundDisplayName,
            onSelect = { sound, uri, name -> onSetSound(sound, uri, name) },
            onDismiss = { showSoundPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetronomeSoundPickerFullScreen(
    selectedSound: MetronomeSoundType,
    selectedSoundUri: String?,
    selectedDisplayName: String?,
    onSelect: (MetronomeSoundType, String?, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ringtoneGroups by remember { mutableStateOf<Map<String, List<SystemAudioEntry>>>(emptyMap()) }
    var loadingGroups by remember { mutableStateOf(true) }
    var previewKey by remember { mutableStateOf<String?>(null) }
    var previewJob by remember { mutableStateOf<Job?>(null) }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        previewKey = null
    }

    fun toggleBuiltInPreview(sound: MetronomeSoundType) {
        val key = "builtin_${sound.name}"
        if (previewKey == key) {
            stopPreview()
            return
        }
        stopPreview()
        previewKey = key
        previewJob = scope.launch(Dispatchers.Default) {
            val strong = ToneSynthesizer.buildMetronomeBeat(sound, accented = true)
            val weak = ToneSynthesizer.buildMetronomeBeat(sound, accented = false)
            repeat(4) { step ->
                if (!isActive) return@launch
                ToneSynthesizer.playPcmOnce(if (step == 0) strong else weak, AudioAttributes.USAGE_MEDIA)
                delay(420L)
            }
            if (isActive) previewKey = null
        }
    }

    fun toggleUriPreview(uriString: String) {
        val key = "uri_$uriString"
        if (previewKey == key) {
            stopPreview()
            return
        }
        stopPreview()
        previewKey = key
        previewJob = scope.launch(Dispatchers.Default) {
            val pair = withContext(Dispatchers.IO) {
                MetronomeAudioClipDecoder.preloadClipPair(context, uriString)
            }
            repeat(4) { step ->
                if (!isActive) return@launch
                val accented = step == 0
                if (pair != null) {
                    ToneSynthesizer.playPcmOnce(
                        if (accented) pair.accented else pair.normal,
                        AudioAttributes.USAGE_MEDIA
                    )
                } else {
                    MetronomeAudioClipDecoder.playShortUriFallback(context, uriString, accented)
                }
                delay(420L)
            }
            if (isActive) previewKey = null
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    LaunchedEffect(Unit) {
        ringtoneGroups = withContext(Dispatchers.IO) {
            SystemRingtoneHelper.listGroupedRingtones(context)
        }
        loadingGroups = false
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val name = resolveMetronomeAudioDisplayName(context, uri)
            onSelect(selectedSound, uri.toString(), name)
        }
    }

    val allSystemUris = remember(ringtoneGroups) {
        ringtoneGroups.values.flatten().map { it.uriString }.toSet()
    }
    val hasCustomExternalFile = selectedSoundUri != null && selectedSoundUri !in allSystemUris

    BackHandler {
        stopPreview()
        onDismiss()
    }

    Dialog(
        onDismissRequest = {
            stopPreview()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("节拍音效选择") },
                    navigationIcon = {
                        IconButton(onClick = {
                            stopPreview()
                            onDismiss()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Text(
                        text = "内置节拍音效",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                items(MetronomeSoundType.entries, key = { "builtin_${it.name}" }) { sound ->
                    val isChosen = selectedSoundUri == null && selectedSound == sound
                    SoundOptionRowWithPreview(
                        label = sound.displayName,
                        selected = isChosen,
                        isPlaying = previewKey == "builtin_${sound.name}",
                        onSelect = { onSelect(sound, null, sound.displayName) },
                        onTogglePreview = { toggleBuiltInPreview(sound) }
                    )
                }

                if (hasCustomExternalFile && selectedSoundUri != null) {
                    item {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        )
                        Text(
                            text = "已选本地音频",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        SoundOptionRowWithPreview(
                            label = selectedDisplayName?.takeIf { it.isNotBlank() } ?: "本地音频文件",
                            selected = true,
                            isPlaying = previewKey == "uri_$selectedSoundUri",
                            onSelect = {},
                            onTogglePreview = { toggleUriPreview(selectedSoundUri) }
                        )
                    }
                }

                if (loadingGroups) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "正在读取系统铃声...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    ringtoneGroups.forEach { (groupTitle, entries) ->
                        item(key = "hdr_$groupTitle") {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                            )
                            Text(
                                text = groupTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(entries, key = { "${groupTitle}_${it.uriString}" }) { entry ->
                            val isChosen = selectedSoundUri == entry.uriString
                            SoundOptionRowWithPreview(
                                label = entry.title,
                                selected = isChosen,
                                isPlaying = previewKey == "uri_${entry.uriString}",
                                onSelect = { onSelect(selectedSound, entry.uriString, entry.title) },
                                onTogglePreview = { toggleUriPreview(entry.uriString) }
                            )
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            stopPreview()
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(AppIcons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("浏览手机音频文件...")
                    }
                }
            }
        }
    }
}

private fun resolveMetronomeAudioDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
    }
    return uri.lastPathSegment?.substringAfterLast("/")?.takeIf { it.isNotBlank() } ?: "本地音频"
}
