package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import com.example.ui.theme.AppIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.TtsVoiceOption
import com.example.data.ChronosNavItem
import com.example.data.UserSettings
import com.example.R
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.AppearanceMode

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import com.example.data.BriefingModule
import com.example.service.FocusTimerService

data class PermissionHealthState(
    val notificationGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val coarseLocationGranted: Boolean,
    val usageStatsGranted: Boolean,
    val ttsReady: Boolean
)

fun checkPermissionHealth(context: Context, ttsReady: Boolean): PermissionHealthState {
    val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
    val locationOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val exactOk = AlarmScheduler.canScheduleExactAlarms(context)
    val pm = context.getSystemService(PowerManager::class.java)
    val batteryOk = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    val usageOk = FocusTimerService.hasUsageStatsPermission(context)

    return PermissionHealthState(
        notificationGranted = notifOk,
        exactAlarmGranted = exactOk,
        batteryOptimizationIgnored = batteryOk,
        coarseLocationGranted = locationOk,
        usageStatsGranted = usageOk,
        ttsReady = ttsReady
    )
}

@Composable
fun AppearanceDialog(
    currentMode: AppearanceMode,
    onSelect: (AppearanceMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("外观") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppearanceMode.entries.forEach { mode ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (currentMode == mode) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelect(mode)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = currentMode == mode, onClick = {
                                onSelect(mode)
                            })
                            Spacer(Modifier.width(8.dp))
                            Text(mode.label, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        }
    )
}

@Composable
fun AccentThemeDialog(
    currentTheme: AccentTheme,
    isDark: Boolean,
    onSelect: (AccentTheme) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("主题配色") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentTheme.entries.forEach { theme ->
                    val pColor = if (isDark) theme.darkPrimary else theme.lightPrimary
                    val sColor = if (isDark) theme.darkSecondary else theme.lightSecondary
                    val tColor = if (isDark) theme.darkTertiary else theme.lightTertiary
                    val selected = currentTheme == theme

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) pColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                onSelect(theme)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(pColor))
                                Spacer(Modifier.width(4.dp))
                                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(sColor))
                                Spacer(Modifier.width(4.dp))
                                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(tColor))
                                Spacer(Modifier.width(12.dp))
                                Text(theme.displayName, style = MaterialTheme.typography.titleMedium)
                            }
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = "当前主题", tint = pColor)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        }
    )
}

@Composable
fun PermissionsExplanationDialog(
    ttsReady: Boolean,
    onLocationGranted: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var health by remember { mutableStateOf(checkPermissionHealth(context, ttsReady)) }

    DisposableEffect(lifecycleOwner, ttsReady) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                health = checkPermissionHealth(context, ttsReady)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        health = checkPermissionHealth(context, ttsReady)
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        health = checkPermissionHealth(context, ttsReady)
        if (results.values.any { it }) onLocationGranted()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("权限说明与后台守护") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PermissionDetailItem(
                    icon = AppIcons.Filled.NotificationsActive,
                    title = "通知与锁屏提醒权限",
                    reason = "作用：用于在闹钟、日程或工具提醒到点时，在锁屏及状态栏弹出提醒。",
                    granted = health.notificationGranted,
                    onGrant = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
                PermissionDetailItem(
                    icon = AppIcons.Filled.Schedule,
                    title = "精确闹钟唤醒权限",
                    reason = "作用：确保手机休眠或锁屏时，闹钟、定点报时与间隔提醒准时唤醒触发。",
                    granted = health.exactAlarmGranted,
                    onGrant = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                        }
                    }
                )
                PermissionDetailItem(
                    icon = AppIcons.Filled.BatterySaver,
                    title = "后台无限制运行权限",
                    reason = "作用：避免后台计时、节拍器与周期计划任务被系统省电策略中断。",
                    granted = health.batteryOptimizationIgnored,
                    onGrant = {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        runCatching { context.startActivity(intent) }
                            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
                    }
                )
                PermissionDetailItem(
                    icon = Icons.Default.LocationOn,
                    title = "精确与粗略位置权限",
                    reason = "作用：获取高精度 GPS/融合经纬度坐标，计算三维星空日月方位角及当地气象数据。",
                    granted = health.coarseLocationGranted,
                    onGrant = {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                )
                PermissionDetailItem(
                    icon = AppIcons.Filled.Visibility,
                    title = "应用使用情况访问（番茄自律模式）",
                    reason = "作用：仅在番茄钟开启“自律模式”并处于专注计时期间，检测切换至其他娱乐应用时进行语音提醒。",
                    granted = health.usageStatsGranted,
                    onGrant = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("确定") }
        }
    )
}

@Composable
private fun PermissionDetailItem(
    icon: ImageVector,
    title: String,
    reason: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            if (granted) {
                Icon(Icons.Default.CheckCircle, contentDescription = "已授权", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
            } else {
                TextButton(onClick = onGrant) { Text("授权") }
            }
        }
        Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsFullScreenDialog(
    settings: UserSettings,
    availableVoices: List<TtsVoiceOption>,
    onSelectVoice: (String) -> Unit,
    onToggleDashboardAutoSpeak: (Boolean) -> Unit,
    onToggleBriefingModule: (String, Boolean) -> Unit,
    onUpdateMainTabsOrder: (List<String>) -> Unit,
    onResetMainTabs: () -> Unit,
    onTestVoice: (String, AlarmSoundType) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val mainTabs = remember(settings.mainTabsOrder) {
        ChronosNavItem.sanitizeMainTabs(settings.mainTabsOrder)
    }
    val subCandidates = remember(mainTabs) {
        val candidates = buildList {
            if ("FOCUS" !in mainTabs) add(ChronosNavItem.FOCUS)
            addAll(ChronosNavItem.allIndividualModules.filter { it.id !in mainTabs })
        }
        candidates
    }

    var expandBriefing by remember { mutableStateOf(true) }
    var expandVoices by remember { mutableStateOf(false) }
    var expandTabs by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("应用设置") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. 语音播报与模块定制（支持缩合/展开）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { expandBriefing = !expandBriefing }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "语音播报与模块选择",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (expandBriefing) "收起" else "已选${settings.briefingModules.size}项",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (expandBriefing) AppIcons.Filled.ExpandLess else AppIcons.Filled.ExpandMore,
                                contentDescription = if (expandBriefing) "收起" else "展开",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(visible = expandBriefing) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("看板页面自动语音播报", style = MaterialTheme.typography.titleMedium)
                                    Text("进入看板时自动播报勾选模块摘要", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = settings.dashboardAutoSpeak,
                                    onCheckedChange = onToggleDashboardAutoSpeak
                                )
                            }

                            Text(
                                text = "播报包含的看板模块（模块之间自动短暂停顿）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BriefingModule.entries.forEach { mod ->
                                    val checked = mod.id in settings.briefingModules
                                    FilterChip(
                                        selected = checked,
                                        onClick = { onToggleBriefingModule(mod.id, !checked) },
                                        label = { Text(mod.label) },
                                        leadingIcon = if (checked) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                // 2. 语音朗读音色切换（可缩合展开，仅保留系统语言音色）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { expandVoices = !expandVoices }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(AppIcons.Filled.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("音色切换（系统语言）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                val currentVoiceDesc = availableVoices.firstOrNull { it.name == settings.ttsVoiceName }?.label ?: "系统默认音色"
                                Text(currentVoiceDesc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    onTestVoice("天枢时钟语音音色测试，现在为您播报提醒内容", AlarmSoundType.CHIME)
                                },
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(AppIcons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("试听", style = MaterialTheme.typography.labelMedium)
                            }
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (expandVoices) AppIcons.Filled.ExpandLess else AppIcons.Filled.ExpandMore,
                                contentDescription = if (expandVoices) "收起" else "展开",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(visible = expandVoices) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (settings.ttsVoiceName.isBlank()) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.background
                                    )
                                    .clickable { onSelectVoice("") }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = settings.ttsVoiceName.isBlank(), onClick = { onSelectVoice("") })
                                Spacer(Modifier.width(6.dp))
                                Text("系统默认音色", style = MaterialTheme.typography.bodyLarge)
                            }

                            if (availableVoices.isEmpty()) {
                                Text(
                                    text = "当前系统语言仅检测到默认 TTS 音色，如需更多音色请在系统语音设置中添加。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                availableVoices.forEach { voice ->
                                    val selected = settings.ttsVoiceName == voice.name
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                else MaterialTheme.colorScheme.background
                                            )
                                            .clickable { onSelectVoice(voice.name) }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = selected, onClick = { onSelectVoice(voice.name) })
                                        Spacer(Modifier.width(6.dp))
                                        Column {
                                            Text(voice.label, style = MaterialTheme.typography.bodyLarge)
                                            Text(voice.localeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                // 3. 主标签页与子标签页自定义编排（可缩合/展开）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { expandTabs = !expandTabs }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("主标签页与子标签编排", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            Text("主标签 ${mainTabs.size} 项 · 子模块 ${subCandidates.size} 项", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onResetMainTabs, modifier = Modifier.testTag("reset_tabs_btn")) {
                                Text("恢复默认")
                            }
                            Icon(
                                imageVector = if (expandTabs) AppIcons.Filled.ExpandLess else AppIcons.Filled.ExpandMore,
                                contentDescription = if (expandTabs) "收起" else "展开",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(visible = expandTabs) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("当前主标签页（支持排序或移入子标签页）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            mainTabs.forEachIndexed { idx, tabId ->
                                val item = ChronosNavItem.fromId(tabId) ?: return@forEachIndexed
                                val canDemote = item != ChronosNavItem.TOOLS && mainTabs.size > 2
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${item.title}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) {
                                                val next = mainTabs.toMutableList()
                                                next[idx] = next[idx - 1].also { next[idx - 1] = next[idx] }
                                                onUpdateMainTabsOrder(next)
                                            }
                                        },
                                        enabled = idx > 0,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(AppIcons.Filled.ArrowUpward, contentDescription = "上移", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            if (idx < mainTabs.lastIndex) {
                                                val next = mainTabs.toMutableList()
                                                next[idx] = next[idx + 1].also { next[idx + 1] = next[idx] }
                                                onUpdateMainTabsOrder(next)
                                            }
                                        },
                                        enabled = idx < mainTabs.lastIndex,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(AppIcons.Filled.ArrowDownward, contentDescription = "下移", modifier = Modifier.size(18.dp))
                                    }
                                    if (canDemote) {
                                        TextButton(onClick = {
                                            onUpdateMainTabsOrder(mainTabs.filter { it != tabId })
                                        }) {
                                            Icon(AppIcons.Filled.SubdirectoryArrowRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(2.dp))
                                            Text("移为子页")
                                        }
                                    } else {
                                        Text(
                                            text = if (item == ChronosNavItem.TOOLS) "固定主容器" else "保留至少2项",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        )
                                    }
                                }
                                if (idx < mainTabs.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Text("子标签页模块（可提升为主标签页）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            subCandidates.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = { onUpdateMainTabsOrder(mainTabs + item.id) }
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("设为主标签")
                                    }
                                }
                                if (idx < subCandidates.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val GITHUB_REPO_URL = "https://github.com/wentulus/chronofocus-suite"

@Composable
fun AboutAppDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("关于天枢时钟") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("天枢时钟是一款融合中国传统历法、天文星象与现代时间管理的多功能时钟工具：", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text("• 看板：实时精准时分秒与生肖表盘（支持交互式三维天球日月星空视图）、气象与日月升落、状态概览及 RSS 订阅阅读。", style = MaterialTheme.typography.bodyMedium)
                Text("• 闹钟与日程：独立闹钟与农历/公历日程管理（均属于闹钟类提醒，默认循环唤醒，支持一周点选重复与本地音频库选择）。", style = MaterialTheme.typography.bodyMedium)
                Text("• 专注：番茄钟与周期性计划任务管理及数据分析报告。", style = MaterialTheme.typography.bodyMedium)
                Text("• 工具：秒表、倒计时、节拍器（实时发声）、国际城市时区、定点报时及间隔提醒，支持图标切换与左右循环滑动，并可在设置中自由编排主/子标签页。", style = MaterialTheme.typography.bodyMedium)

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("支持作者", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("如果天枢时钟对你有帮助，欢迎在 GitHub 上 Star 项目，或扫码请作者喝杯咖啡，你的支持是持续更新的最大动力。", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "GitHub 仓库：$GITHUB_REPO_URL",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_REPO_URL)))
                            }
                        }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.about_reward_wechat),
                            contentDescription = "微信收款码",
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("微信", style = MaterialTheme.typography.labelMedium)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.about_reward_alipay),
                            contentDescription = "支付宝收款码",
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("支付宝", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        }
    )
}
