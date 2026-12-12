package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.AlarmSoundType
import com.example.audio.SystemAudioEntry
import com.example.audio.SystemRingtoneHelper
import com.example.audio.ToneSynthesizer
import com.example.ui.theme.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RingtonePickerFullScreen(
    selectedSoundType: AlarmSoundType,
    selectedSoundUri: String?,
    selectedDisplayName: String?,
    onSelected: (AlarmSoundType, String?, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ringtoneGroups by remember { mutableStateOf<Map<String, List<SystemAudioEntry>>>(emptyMap()) }
    var loadingGroups by remember { mutableStateOf(true) }
    var previewKey by remember { mutableStateOf<String?>(null) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    var previewMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        runCatching {
            previewMediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        previewMediaPlayer = null
        previewKey = null
    }

    fun startBuiltInPreview(sound: AlarmSoundType) {
        val key = "builtin_${sound.name}"
        if (previewKey == key) {
            stopPreview()
            return
        }
        stopPreview()
        previewKey = key
        previewJob = scope.launch(Dispatchers.Default) {
            val pattern = ToneSynthesizer.createAlarmPattern(sound)
            for ((samples, delayMs) in pattern) {
                if (!isActive) break
                ToneSynthesizer.playPcmOnce(samples, AudioAttributes.USAGE_MEDIA)
                delay(delayMs)
            }
            if (isActive) previewKey = null
        }
    }

    fun startUriPreview(uriString: String) {
        val key = "uri_$uriString"
        if (previewKey == key) {
            stopPreview()
            return
        }
        stopPreview()
        previewKey = key
        previewJob = scope.launch(Dispatchers.IO) {
            val ok = runCatching {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(context, Uri.parse(uriString))
                    prepare()
                    start()
                }
                previewMediaPlayer = player
                player.setOnCompletionListener {
                    stopPreview()
                }
                true
            }.getOrDefault(false)
            if (ok) {
                delay(6500L)
                if (isActive) stopPreview()
            } else {
                previewKey = null
            }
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
            val name = resolveAudioDisplayName(context, uri)
            onSelected(selectedSoundType, uri.toString(), name)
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
                    title = { Text("铃声选择") },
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
                        text = "内置合成铃声",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                items(AlarmSoundType.entries, key = { "builtin_${it.name}" }) { sound ->
                    val isChosen = selectedSoundUri == null && selectedSoundType == sound
                    val isPlaying = previewKey == "builtin_${sound.name}"
                    SoundOptionRowWithPreview(
                        label = sound.displayName,
                        selected = isChosen,
                        isPlaying = isPlaying,
                        onSelect = { onSelected(sound, null, sound.displayName) },
                        onTogglePreview = { startBuiltInPreview(sound) }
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
                            onTogglePreview = { startUriPreview(selectedSoundUri) }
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
                            val isPlaying = previewKey == "uri_${entry.uriString}"
                            SoundOptionRowWithPreview(
                                label = entry.title,
                                selected = isChosen,
                                isPlaying = isPlaying,
                                onSelect = { onSelected(selectedSoundType, entry.uriString, entry.title) },
                                onTogglePreview = { startUriPreview(entry.uriString) }
                            )
                        }
                    }
                }

                // 浏览手机音频文件置于最底部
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

private fun resolveAudioDisplayName(context: Context, uri: Uri): String {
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

@Composable
fun SoundOptionRowWithPreview(
    label: String,
    selected: Boolean,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onTogglePreview: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.0f)
            )
            .clickable { onSelect() }
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (selected) Icons.Default.Check else AppIcons.Filled.MusicNote,
                contentDescription = if (selected) "已选" else null,
                modifier = Modifier.size(18.dp),
                tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onTogglePreview,
            modifier = Modifier.size(42.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) AppIcons.Filled.Stop else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "停止试听" else "试听",
                tint = if (isPlaying) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            )
        }
    }
}
