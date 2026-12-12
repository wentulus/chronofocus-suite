package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import com.example.ui.theme.AppIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ChronosNavItem
import com.example.ui.ChronosViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.example.ui.screens.AboutAppDialog
import com.example.ui.screens.AccentThemeDialog
import com.example.ui.screens.AlarmCreationDialog
import com.example.ui.screens.AlarmScreen
import com.example.ui.screens.AppearanceDialog
import com.example.ui.screens.CountdownContent
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FixedChimeContent
import com.example.ui.screens.FocusHubScreen
import com.example.ui.screens.IntervalReminderContent
import com.example.ui.screens.MetronomeContent
import com.example.ui.screens.PermissionsExplanationDialog
import com.example.ui.screens.PlanTasksWithAnalyticsPage
import com.example.ui.screens.PomodoroWithAnalyticsPage
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.SettingsFullScreenDialog
import com.example.ui.screens.StopwatchContent
import com.example.ui.screens.TimezoneContent
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.ChronosClockTheme
import com.example.ui.theme.resolveIsDark

private enum class ActiveOverflowDialog {
    NONE,
    APPEARANCE,
    THEME,
    PERMISSIONS,
    SETTINGS,
    ABOUT
}

class MainActivity : ComponentActivity() {

    private val viewModel: ChronosViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        viewModel.setAppInForeground(true)
    }

    override fun onStop() {
        viewModel.setAppInForeground(false)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val currentHour by remember {
                viewModel.clockState.map { it.hour }.distinctUntilChanged()
            }.collectAsStateWithLifecycle(initialValue = viewModel.clockState.value.hour)

            val isDarkNow = resolveIsDark(settings.appearanceMode, currentHour)

            val view = LocalView.current
            if (!view.isInEditMode) {
                LaunchedEffect(isDarkNow) {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDarkNow
                    controller.isAppearanceLightNavigationBars = !isDarkNow
                }
            }

            ChronosClockTheme(
                appearanceMode = settings.appearanceMode,
                accentTheme = settings.accentTheme,
                currentHour = currentHour
            ) {
                ChronosRootApp(viewModel = viewModel, isDarkNow = isDarkNow)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChronosRootApp(
    viewModel: ChronosViewModel,
    isDarkNow: Boolean
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val mainTabIds = remember(settings.mainTabsOrder) {
        ChronosNavItem.sanitizeMainTabs(settings.mainTabsOrder)
    }
    val mainDestinations = remember(mainTabIds) {
        mainTabIds.mapNotNull { ChronosNavItem.fromId(it) }
    }
    val focusSubTabs = remember(mainTabIds) {
        ChronosNavItem.resolveFocusSubTabs(mainTabIds)
    }
    val toolsSubTabs = remember(mainTabIds) {
        ChronosNavItem.resolveToolsSubTabs(mainTabIds)
    }

    val currentRoute = backStackEntry?.destination?.route ?: (mainTabIds.firstOrNull() ?: ChronosNavItem.DASHBOARD.id)

    val clockState by viewModel.clockState.collectAsStateWithLifecycle()
    val resolvedCityName by viewModel.resolvedCityName.collectAsStateWithLifecycle()
    val citySearchResults by viewModel.citySearchResults.collectAsStateWithLifecycle()
    val citySearching by viewModel.citySearching.collectAsStateWithLifecycle()
    val astronomy by viewModel.astronomy.collectAsStateWithLifecycle()
    val locationGranted by viewModel.locationGranted.collectAsStateWithLifecycle()
    val isPreciseDeviceLocation by viewModel.isPreciseDeviceLocation.collectAsStateWithLifecycle()
    val timezoneChangeNotice by viewModel.timezoneChangeNotice.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val cityWeatherMap by viewModel.cityWeatherMap.collectAsStateWithLifecycle()
    val weatherLoading by viewModel.weatherLoading.collectAsStateWithLifecycle()
    val weatherError by viewModel.weatherError.collectAsStateWithLifecycle()
    val isBriefingSpeaking by viewModel.isBriefingSpeaking.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()
    val worldCities by viewModel.worldCities.collectAsStateWithLifecycle()
    val recurringTasks by viewModel.recurringTasks.collectAsStateWithLifecycle()
    val fixedChimes by viewModel.fixedChimes.collectAsStateWithLifecycle()
    val intervalReminders by viewModel.intervalReminders.collectAsStateWithLifecycle()
    val focusTimer by viewModel.focusTimer.collectAsStateWithLifecycle()
    val focusAnalytics by viewModel.focusAnalytics.collectAsStateWithLifecycle()
    val planAnalytics by viewModel.planAnalytics.collectAsStateWithLifecycle()
    val stopwatchState by viewModel.stopwatchState.collectAsStateWithLifecycle()
    val countdownState by viewModel.countdownState.collectAsStateWithLifecycle()
    val metronomeState by viewModel.metronomeState.collectAsStateWithLifecycle()
    val rssFeeds by viewModel.rssFeeds.collectAsStateWithLifecycle()
    val topRssList by viewModel.topRssList.collectAsStateWithLifecycle()
    val invalidRssUrls by viewModel.invalidRssUrls.collectAsStateWithLifecycle()
    val verifiedRssUrls by viewModel.verifiedRssUrls.collectAsStateWithLifecycle()
    val filteringRssLibrary by viewModel.filteringRssLibrary.collectAsStateWithLifecycle()
    val rssArticles by viewModel.rssArticles.collectAsStateWithLifecycle()
    val rssLoading by viewModel.rssLoading.collectAsStateWithLifecycle()
    val rssError by viewModel.rssError.collectAsStateWithLifecycle()
    val rssImportStatus by viewModel.rssImportStatus.collectAsStateWithLifecycle()
    val scheduleSyncStatus by viewModel.scheduleSyncStatus.collectAsStateWithLifecycle()

    var focusSubTab by rememberSaveable { mutableIntStateOf(0) }
    var toolsSubTab by rememberSaveable { mutableIntStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var activeDialog by remember { mutableStateOf(ActiveOverflowDialog.NONE) }
    var showDashboardAlarmDialog by remember { mutableStateOf(false) }
    var showMuteConfirmDialog by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshLocationAndWeather()
    }

    val skyLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grantedMap ->
        val fine = grantedMap[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = grantedMap[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fine || coarse) {
            viewModel.locateSkyToDeviceNow()
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                delay(350L)
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val navigateToRoute: (String) -> Unit = remember(navController) {
        { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val navigateToModule: (String) -> Unit = remember(mainTabIds, focusSubTabs, toolsSubTabs, navigateToRoute) {
        { targetId ->
            when {
                targetId in mainTabIds -> navigateToRoute(targetId)
                focusSubTabs.any { it.id == targetId } -> {
                    focusSubTab = focusSubTabs.indexOfFirst { it.id == targetId }.coerceAtLeast(0)
                    if (ChronosNavItem.FOCUS.id in mainTabIds) {
                        navigateToRoute(ChronosNavItem.FOCUS.id)
                    }
                }
                toolsSubTabs.any { it.id == targetId } -> {
                    toolsSubTab = toolsSubTabs.indexOfFirst { it.id == targetId }.coerceAtLeast(0)
                    navigateToRoute(ChronosNavItem.TOOLS.id)
                }
                else -> navigateToRoute(mainTabIds.firstOrNull() ?: ChronosNavItem.DASHBOARD.id)
            }
        }
    }

    LaunchedEffect(mainTabIds, currentRoute) {
        if (currentRoute !in mainTabIds && mainTabIds.isNotEmpty()) {
            navigateToRoute(mainTabIds.first())
        }
    }

    LaunchedEffect(focusSubTabs.size) {
        if (focusSubTabs.isNotEmpty() && focusSubTab >= focusSubTabs.size) {
            focusSubTab = 0
        }
    }

    LaunchedEffect(toolsSubTabs.size) {
        if (toolsSubTabs.isNotEmpty() && toolsSubTab >= toolsSubTabs.size) {
            toolsSubTab = 0
        }
    }

    val requestLocation: () -> Unit = {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine) {
            viewModel.refreshLocationAndWeather()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val locateSkyDevice: () -> Unit = {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            viewModel.locateSkyToDeviceNow()
        } else {
            skyLocationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val renderModuleContent: @Composable (ChronosNavItem) -> Unit = { module ->
        when (module) {
            ChronosNavItem.DASHBOARD -> DashboardScreen(
                clockState = clockState,
                astronomy = astronomy,
                locationGranted = locationGranted,
                isPreciseDeviceLocation = isPreciseDeviceLocation,
                selectedCityName = settings.weatherCityName,
                resolvedCityName = resolvedCityName,
                savedWeatherCities = settings.savedWeatherCities,
                citySearchResults = citySearchResults,
                citySearching = citySearching,
                weather = weather,
                weatherLoading = weatherLoading,
                weatherError = weatherError,
                alarms = alarms,
                schedules = schedules,
                worldCities = worldCities,
                recurringTasks = recurringTasks,
                fixedChimes = fixedChimes,
                intervalReminders = intervalReminders,
                focusTimer = focusTimer,
                focusAnalytics = focusAnalytics,
                stopwatchState = stopwatchState,
                countdownState = countdownState,
                metronomeState = metronomeState,
                rssFeeds = rssFeeds,
                topRssList = topRssList,
                invalidRssUrls = invalidRssUrls,
                verifiedRssUrls = verifiedRssUrls,
                filteringRssLibrary = filteringRssLibrary,
                rssArticles = rssArticles,
                rssLoading = rssLoading,
                rssError = rssError,
                rssImportStatus = rssImportStatus,
                onRequestLocation = requestLocation,
                onResetSkyToWeatherCity = viewModel::resetSkyToCurrentWeatherCity,
                onLocateSkyDevice = locateSkyDevice,
                onRefreshWeather = viewModel::refreshLocationAndWeather,
                onAddCurrentLocationWeatherCity = viewModel::addCurrentLocationWeatherCity,
                onSelectWeatherCity = viewModel::selectWeatherCity,
                onSearchWeatherCities = viewModel::searchWeatherCities,
                onAddSavedWeatherCity = viewModel::addSavedWeatherCity,
                onRemoveSavedWeatherCity = viewModel::removeSavedWeatherCity,
                onLoadTopRss = { force -> viewModel.loadTopRssDirectory(force) },
                onFilterInvalidRss = viewModel::filterInvalidRssSources,
                onSubscribeRss = viewModel::subscribeRssFeed,
                onImportRssLibrary = { text, libName -> viewModel.importRssSourceLibrary(text, libName) },
                onClearRssImportStatus = viewModel::clearRssImportStatus,
                onReorderRssFeeds = viewModel::reorderRssFeeds,
                onDeleteRssLibrary = viewModel::deleteRssSourceLibrary,
                onDeleteRssFeed = viewModel::deleteRssFeed,
                onRefreshRssArticles = { viewModel.refreshRssArticles() },
                onOpenNewAlarm = { showDashboardAlarmDialog = true },
                onNavigateTab = navigateToModule,
                onDashboardMount = viewModel::triggerDashboardAutoSpeakIfEnabled
            )

            ChronosNavItem.ALARM -> AlarmScreen(
                clockState = clockState,
                alarms = alarms,
                onSaveAlarm = viewModel::saveAlarm,
                onToggleAlarm = viewModel::toggleAlarm,
                onDeleteAlarm = viewModel::deleteAlarm
            )

            ChronosNavItem.SCHEDULE -> ScheduleScreen(
                clockState = clockState,
                schedules = schedules,
                onSaveSchedule = viewModel::saveScheduleEvent,
                onToggleSchedule = viewModel::toggleSchedule,
                onDeleteSchedule = viewModel::deleteSchedule,
                syncStatus = scheduleSyncStatus,
                onClearSyncStatus = viewModel::clearScheduleSyncStatus,
                onExportIcs = viewModel::exportSchedulesToIcs,
                onImportIcs = viewModel::importSchedulesFromIcs
            )

            ChronosNavItem.POMODORO -> PomodoroWithAnalyticsPage(
                state = focusTimer,
                tags = settings.customFocusTags,
                selfDisciplineMode = settings.pomodoroSelfDisciplineMode,
                analytics = focusAnalytics,
                onSelectPhase = viewModel::selectPomodoroPhase,
                onSelectTag = viewModel::selectPomodoroTag,
                onAddTag = viewModel::addFocusTag,
                onRemoveCustomTag = viewModel::removeCustomFocusTag,
                onRestoreDefaultTags = viewModel::restoreDefaultFocusTags,
                onToggleSelfDiscipline = viewModel::setPomodoroSelfDisciplineMode,
                onStart = viewModel::startPomodoro,
                onPause = viewModel::pausePomodoro,
                onResume = viewModel::resumePomodoro,
                onStop = viewModel::stopPomodoro,
                onUpdateDefaults = viewModel::updatePomodoroDefaults,
                onResetDefaults = viewModel::resetPomodoroDefaults,
                onClearHistory = viewModel::clearFocusHistory
            )

            ChronosNavItem.PLANS -> PlanTasksWithAnalyticsPage(
                tasks = recurringTasks,
                focusTimer = focusTimer,
                planAnalytics = planAnalytics,
                onSavePlan = viewModel::saveRecurringPlan,
                onTogglePlan = viewModel::toggleRecurringTask,
                onCompletePlanRound = viewModel::completeOnePlanRoundNow,
                onStartPlanAsPomodoro = viewModel::startPlanAsPomodoro,
                onStartPlanBreak = viewModel::startPlanBreak,
                onSkipPlanStage = viewModel::skipPlanStage,
                onPausePlan = viewModel::pausePlan,
                onResumePlan = viewModel::resumePlan,
                onStopPlan = viewModel::stopPlan,
                onDeletePlan = viewModel::deleteRecurringTask,
                onClearPlanHistory = viewModel::clearPlanExecutions
            )

            ChronosNavItem.STOPWATCH -> StopwatchContent(
                state = stopwatchState,
                onToggle = viewModel::toggleStopwatch,
                onReset = viewModel::resetStopwatch,
                onLap = viewModel::recordLap,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            ChronosNavItem.COUNTDOWN -> CountdownContent(
                state = countdownState,
                onSetDuration = viewModel::setCountdownDuration,
                onUpdateReminderOptions = viewModel::updateCountdownReminderOptions,
                onStartOrResume = viewModel::startOrResumeCountdown,
                onPause = viewModel::pauseCountdown,
                onReset = viewModel::resetCountdown,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            ChronosNavItem.METRONOME -> MetronomeContent(
                state = metronomeState,
                onSetBpm = viewModel::setMetronomeBpm,
                onSetTimeSignature = viewModel::setMetronomeTimeSignature,
                onSetSound = viewModel::setMetronomeSound,
                onSetDuration = viewModel::setMetronomeDuration,
                onTapTempo = viewModel::tapMetronomeTempo,
                onToggle = viewModel::toggleMetronome,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            ChronosNavItem.TIMEZONE -> TimezoneContent(
                clockState = clockState,
                worldCities = worldCities,
                schedules = schedules,
                onAddWorldCity = viewModel::addWorldCity,
                onDeleteWorldCity = viewModel::deleteWorldCity,
                onSaveSchedule = viewModel::saveScheduleEvent,
                onToggleSchedule = viewModel::toggleSchedule,
                onDeleteSchedule = viewModel::deleteSchedule,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            ChronosNavItem.FIXED_CHIME -> FixedChimeContent(
                clockState = clockState,
                chimes = fixedChimes,
                onSaveChime = viewModel::saveFixedChime,
                onToggleChime = viewModel::toggleFixedChime,
                onDeleteChime = viewModel::deleteFixedChime
            )

            ChronosNavItem.INTERVAL -> IntervalReminderContent(
                reminders = intervalReminders,
                onSaveReminder = viewModel::saveIntervalReminder,
                onToggleReminder = viewModel::toggleIntervalReminder,
                onDeleteReminder = viewModel::deleteIntervalReminder
            )

            else -> Unit
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                val overflowActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("overflow_menu_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "更多选项"
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("外观") },
                                leadingIcon = { Icon(AppIcons.Filled.Tonality, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    activeDialog = ActiveOverflowDialog.APPEARANCE
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("主题") },
                                leadingIcon = { Icon(AppIcons.Filled.Palette, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    activeDialog = ActiveOverflowDialog.THEME
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("权限") },
                                leadingIcon = { Icon(AppIcons.Filled.Shield, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    activeDialog = ActiveOverflowDialog.PERMISSIONS
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("设置") },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    activeDialog = ActiveOverflowDialog.SETTINGS
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("关于") },
                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    activeDialog = ActiveOverflowDialog.ABOUT
                                }
                            )
                        }
                    }
                }

                if (currentRoute == ChronosNavItem.DASHBOARD.id) {
                    CenterAlignedTopAppBar(
                        navigationIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 16.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = if (isDarkNow) AppIcons.Filled.DarkMode else AppIcons.Filled.LightMode,
                                    contentDescription = if (isDarkNow) "深色外观" else "浅色外观",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (settings.appMuted) {
                                            showMuteConfirmDialog = true
                                        } else {
                                            viewModel.toggleDashboardBriefing()
                                        }
                                    },
                                    modifier = Modifier.testTag("dashboard_briefing_toggle_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isBriefingSpeaking) AppIcons.Filled.Pause else AppIcons.Filled.RecordVoiceOver,
                                        contentDescription = if (isBriefingSpeaking) "暂停语音播报" else "语音播报",
                                        tint = if (isBriefingSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = { showMuteConfirmDialog = true },
                                    modifier = Modifier.testTag("dashboard_global_mute_btn")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (settings.appMuted) MaterialTheme.colorScheme.errorContainer
                                                else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                            )
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Filled.VolumeOff,
                                            contentDescription = if (settings.appMuted) "已开启一键静音，点击恢复" else "一键静音所有提醒与发声",
                                            tint = if (settings.appMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        },
                        actions = { overflowActions() },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                } else {
                    val isMultiSubTab = currentRoute == ChronosNavItem.FOCUS.id ||
                        currentRoute == ChronosNavItem.TOOLS.id

                    if (!isMultiSubTab) {
                        val currentModule = ChronosNavItem.fromId(currentRoute) ?: ChronosNavItem.DASHBOARD
                        val (moduleIcon, _) = navIconsFor(currentModule)
                        CenterAlignedTopAppBar(
                            title = {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Icon(
                                        imageVector = moduleIcon,
                                        contentDescription = currentModule.title,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    } else {
                        TopAppBar(
                            title = {
                                when (currentRoute) {
                                    ChronosNavItem.FOCUS.id -> {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            focusSubTabs.forEachIndexed { idx, item ->
                                                val (selectedIcon, _) = navIconsFor(item)
                                                TopBarIconOnlyButton(
                                                    icon = selectedIcon,
                                                    contentDescription = item.title,
                                                    selected = focusSubTab == idx,
                                                    onClick = { focusSubTab = idx },
                                                    testTag = "topbar_focus_${item.id.lowercase()}"
                                                )
                                            }
                                        }
                                    }

                                    else -> {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            toolsSubTabs.forEachIndexed { idx, item ->
                                                val (selectedIcon, _) = navIconsFor(item)
                                                TopBarIconOnlyButton(
                                                    icon = selectedIcon,
                                                    contentDescription = item.title,
                                                    selected = toolsSubTab == idx,
                                                    onClick = { toolsSubTab = idx },
                                                    testTag = "topbar_tools_${item.id.lowercase()}"
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        mainDestinations.forEach { dest ->
                            val selected = currentRoute == dest.id
                            val (selIcon, unselIcon) = navIconsFor(dest)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToRoute(dest.id) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) selIcon else unselIcon,
                                        contentDescription = dest.title
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_${dest.id.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        mainDestinations.forEach { dest ->
                            val selected = currentRoute == dest.id
                            val (selIcon, unselIcon) = navIconsFor(dest)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToRoute(dest.id) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) selIcon else unselIcon,
                                        contentDescription = dest.title
                                    )
                                },
                                label = { Text(dest.title, maxLines = 1) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ChronosNavItem.DASHBOARD.id,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(ChronosNavItem.FOCUS.id) {
                        FocusHubScreen(
                            subTabs = focusSubTabs,
                            selectedSubTabIndex = focusSubTab,
                            onSelectSubTabIndex = { focusSubTab = it },
                            focusTimer = focusTimer,
                            focusTags = settings.customFocusTags,
                            selfDisciplineMode = settings.pomodoroSelfDisciplineMode,
                            recurringTasks = recurringTasks,
                            focusAnalytics = focusAnalytics,
                            planAnalytics = planAnalytics,
                            onSelectPhase = viewModel::selectPomodoroPhase,
                            onSelectTag = viewModel::selectPomodoroTag,
                            onAddTag = viewModel::addFocusTag,
                            onRemoveCustomTag = viewModel::removeCustomFocusTag,
                            onRestoreDefaultTags = viewModel::restoreDefaultFocusTags,
                            onToggleSelfDiscipline = viewModel::setPomodoroSelfDisciplineMode,
                            onStartPomodoro = viewModel::startPomodoro,
                            onPausePomodoro = viewModel::pausePomodoro,
                            onResumePomodoro = viewModel::resumePomodoro,
                            onStopPomodoro = viewModel::stopPomodoro,
                            onUpdatePomodoroDefaults = viewModel::updatePomodoroDefaults,
                            onResetPomodoroDefaults = viewModel::resetPomodoroDefaults,
                            onClearFocusHistory = viewModel::clearFocusHistory,
                            onSavePlan = viewModel::saveRecurringPlan,
                            onTogglePlan = viewModel::toggleRecurringTask,
                            onCompletePlanRound = viewModel::completeOnePlanRoundNow,
                            onStartPlanAsPomodoro = viewModel::startPlanAsPomodoro,
                            onStartPlanBreak = viewModel::startPlanBreak,
                            onSkipPlanStage = viewModel::skipPlanStage,
                            onPausePlan = viewModel::pausePlan,
                            onResumePlan = viewModel::resumePlan,
                            onStopPlan = viewModel::stopPlan,
                            onDeletePlan = viewModel::deleteRecurringTask,
                            onClearPlanHistory = viewModel::clearPlanExecutions
                        )
                    }

                    composable(ChronosNavItem.TOOLS.id) {
                        ToolsScreen(
                            subTabs = toolsSubTabs,
                            selectedSubTabIndex = toolsSubTab,
                            onSelectSubTabIndex = { toolsSubTab = it },
                            clockState = clockState,
                            stopwatchState = stopwatchState,
                            countdownState = countdownState,
                            metronomeState = metronomeState,
                            worldCities = worldCities,
                            schedules = schedules,
                            fixedChimes = fixedChimes,
                            intervalReminders = intervalReminders,
                            onToggleStopwatch = viewModel::toggleStopwatch,
                            onResetStopwatch = viewModel::resetStopwatch,
                            onRecordLap = viewModel::recordLap,
                            onSetCountdownDuration = viewModel::setCountdownDuration,
                            onUpdateCountdownReminderOptions = viewModel::updateCountdownReminderOptions,
                            onStartOrResumeCountdown = viewModel::startOrResumeCountdown,
                            onPauseCountdown = viewModel::pauseCountdown,
                            onResetCountdown = viewModel::resetCountdown,
                            onSetBpm = viewModel::setMetronomeBpm,
                            onSetTimeSignature = viewModel::setMetronomeTimeSignature,
                            onSetMetronomeSound = viewModel::setMetronomeSound,
                            onSetMetronomeDuration = viewModel::setMetronomeDuration,
                            onTapTempo = viewModel::tapMetronomeTempo,
                            onToggleMetronome = viewModel::toggleMetronome,
                            onAddWorldCity = viewModel::addWorldCity,
                            onDeleteWorldCity = viewModel::deleteWorldCity,
                            onSaveSchedule = viewModel::saveScheduleEvent,
                            onToggleSchedule = viewModel::toggleSchedule,
                            onDeleteSchedule = viewModel::deleteSchedule,
                            onSaveFixedChime = viewModel::saveFixedChime,
                            onToggleFixedChime = viewModel::toggleFixedChime,
                            onDeleteFixedChime = viewModel::deleteFixedChime,
                            onSaveIntervalReminder = viewModel::saveIntervalReminder,
                            onToggleIntervalReminder = viewModel::toggleIntervalReminder,
                            onDeleteIntervalReminder = viewModel::deleteIntervalReminder,
                            renderExtraModule = { extra -> renderModuleContent(extra) }
                        )
                    }

                    ChronosNavItem.allIndividualModules.forEach { module ->
                        composable(module.id) {
                            renderModuleContent(module)
                        }
                    }
                }
            }
        }
    }

    if (showDashboardAlarmDialog) {
        AlarmCreationDialog(
            onDismiss = { showDashboardAlarmDialog = false },
            onSave = { h, m, label, mask, mode, customMin, sound, uri, displayName, audioMode, repeatCount, vib ->
                viewModel.saveAlarm(
                    existingId = 0L,
                    hour = h,
                    minute = m,
                    label = label,
                    repeatMask = mask,
                    repeatMode = mode,
                    customRepeatMinutes = customMin,
                    soundType = sound,
                    soundUri = uri,
                    soundDisplayName = displayName,
                    audioMode = audioMode,
                    repeatCount = repeatCount,
                    vibrate = vib
                )
                showDashboardAlarmDialog = false
            }
        )
    }

    when (activeDialog) {
        ActiveOverflowDialog.APPEARANCE -> {
            AppearanceDialog(
                currentMode = settings.appearanceMode,
                onSelect = viewModel::setAppearanceMode,
                onDismiss = { activeDialog = ActiveOverflowDialog.NONE }
            )
        }

        ActiveOverflowDialog.THEME -> {
            AccentThemeDialog(
                currentTheme = settings.accentTheme,
                isDark = isDarkNow,
                onSelect = viewModel::setAccentTheme,
                onDismiss = { activeDialog = ActiveOverflowDialog.NONE }
            )
        }

        ActiveOverflowDialog.PERMISSIONS -> {
            PermissionsExplanationDialog(
                ttsReady = viewModel.isTtsReady(),
                onLocationGranted = viewModel::refreshLocationAndWeather,
                onDismiss = { activeDialog = ActiveOverflowDialog.NONE }
            )
        }

        ActiveOverflowDialog.SETTINGS -> {
            val availableVoices = remember(activeDialog) { viewModel.getAvailableTtsVoices() }
            SettingsFullScreenDialog(
                settings = settings,
                availableVoices = availableVoices,
                onSelectVoice = viewModel::setTtsVoiceName,
                onToggleDashboardAutoSpeak = viewModel::setDashboardAutoSpeak,
                onToggleBriefingModule = viewModel::setBriefingModuleEnabled,
                onUpdateMainTabsOrder = viewModel::setMainTabsOrder,
                onResetMainTabs = viewModel::resetMainTabsToDefault,
                onTestVoice = viewModel::testVoiceAndSound,
                onDismiss = { activeDialog = ActiveOverflowDialog.NONE }
            )
        }

        ActiveOverflowDialog.ABOUT -> {
            AboutAppDialog(onDismiss = { activeDialog = ActiveOverflowDialog.NONE })
        }

        ActiveOverflowDialog.NONE -> Unit
    }

    timezoneChangeNotice?.let { notice ->
        AlertDialog(
            onDismissRequest = viewModel::dismissTimezoneChangeNotice,
            title = { Text("系统时区已变更") },
            text = {
                Text(
                    "基准时区已自动从「${notice.oldDisplayName} (${notice.oldUtcOffset})」" +
                        "同步变更为「${notice.newDisplayName} (${notice.newUtcOffset})」，" +
                        "主时钟与已启用的日程、闹钟及报时提醒已按新时区重新校准。"
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissTimezoneChangeNotice) {
                    Text("知道了")
                }
            }
        )
    }

    if (showMuteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showMuteConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = AppIcons.Filled.VolumeOff,
                    contentDescription = null,
                    tint = if (settings.appMuted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(if (settings.appMuted) "已关闭全部提醒与发声" else "一键静音本应用")
            },
            text = {
                Text(
                    if (settings.appMuted) {
                        "当前处于全局静音状态，所有闹钟、日程、报时、专注与工具提醒及声音均已静默。是否立即恢复正常提醒与发声？"
                    } else {
                        "开启后将立即停止当前播报、响铃与节拍器，并静默屏蔽本应用内所有闹钟、日程、报时、专注、倒计时及滚轮音效（再次点击静音图标可随时恢复）。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setAppMuted(!settings.appMuted)
                        showMuteConfirmDialog = false
                    }
                ) {
                    Text(if (settings.appMuted) "恢复提醒与发声" else "确认一键静音")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMuteConfirmDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

private fun navIconsFor(item: ChronosNavItem): Pair<ImageVector, ImageVector> {
    return when (item) {
        ChronosNavItem.DASHBOARD -> AppIcons.Filled.Dashboard to AppIcons.Outlined.Dashboard
        ChronosNavItem.ALARM -> AppIcons.Filled.Alarm to AppIcons.Outlined.Alarm
        ChronosNavItem.SCHEDULE -> AppIcons.Filled.Event to AppIcons.Outlined.Event
        ChronosNavItem.FOCUS -> AppIcons.Filled.SelfImprovement to AppIcons.Outlined.SelfImprovement
        ChronosNavItem.TOOLS -> AppIcons.Filled.Handyman to AppIcons.Outlined.Handyman
        ChronosNavItem.POMODORO -> AppIcons.Filled.SelfImprovement to AppIcons.Outlined.SelfImprovement
        ChronosNavItem.PLANS -> AppIcons.Filled.Repeat to AppIcons.Outlined.Repeat
        ChronosNavItem.STOPWATCH -> AppIcons.Filled.Timer to AppIcons.Outlined.Timer
        ChronosNavItem.COUNTDOWN -> AppIcons.Filled.HourglassTop to AppIcons.Outlined.HourglassTop
        ChronosNavItem.METRONOME -> AppIcons.Filled.MusicNote to AppIcons.Outlined.MusicNote
        ChronosNavItem.TIMEZONE -> AppIcons.Filled.Public to AppIcons.Outlined.Public
        ChronosNavItem.FIXED_CHIME -> AppIcons.Filled.AlarmOn to AppIcons.Outlined.AlarmOn
        ChronosNavItem.INTERVAL -> AppIcons.Filled.ScheduleSend to AppIcons.Outlined.ScheduleSend
    }
}

@Composable
private fun TopBarIconOnlyButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
