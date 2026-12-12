package com.example.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ChronosApplication
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.AppMuteState
import com.example.audio.MetronomeSoundType
import com.example.audio.ReminderAudioMode
import com.example.audio.ToneSynthesizer
import com.example.audio.TtsVoiceOption
import com.example.audio.VoiceAlertPlayer
import com.example.service.AlarmPlaybackService
import com.example.data.AlarmEntity
import com.example.data.CalendarIcsSync
import com.example.data.DEFAULT_MAIN_TABS
import com.example.data.FixedChimeEntity
import com.example.data.IntervalReminderEntity
import com.example.data.RecurringTaskEntity
import com.example.data.RssFeedEntity
import com.example.data.ScheduleEventEntity
import com.example.data.UserSettings
import com.example.data.WorldCityEntity
import com.example.lunar.LunarCalendarHelper
import com.example.lunar.LunarDayInfo
import com.example.lunar.SkyAstronomySnapshot
import com.example.network.RssArticleItem
import com.example.network.TopRssSuggestion
import com.example.network.WeatherAndRssClient
import com.example.network.WeatherSnapshot
import com.example.service.FocusTimerService
import com.example.service.FocusTimerSnapshot
import com.example.service.PomodoroPhase
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.AppearanceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class TimezoneChangeNotice(
    val oldId: String,
    val oldDisplayName: String,
    val oldUtcOffset: String,
    val newId: String,
    val newDisplayName: String,
    val newUtcOffset: String
)

class ChronosViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ChronosApplication
    private val repo = app.repository
    private val voicePlayer = VoiceAlertPlayer(application)

    private val briefingDelegate = DashboardBriefingDelegate(app, repo, viewModelScope, voicePlayer)
    private val remindersDelegate = RemindersAndPlansDelegate(app, repo, viewModelScope)
    private val toolsTimerDelegate = ToolsTimerDelegate(app, viewModelScope, voicePlayer)

    val settings: StateFlow<UserSettings> = repo.settings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserSettings()
    )
    val alarms: StateFlow<List<AlarmEntity>> = repo.alarms.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val schedules: StateFlow<List<ScheduleEventEntity>> = repo.schedules.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val worldCities: StateFlow<List<WorldCityEntity>> = repo.worldCities.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val recurringTasks: StateFlow<List<RecurringTaskEntity>> = repo.recurringTasks.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val fixedChimes: StateFlow<List<FixedChimeEntity>> = repo.fixedChimes.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val intervalReminders: StateFlow<List<IntervalReminderEntity>> = repo.intervalReminders.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val rssFeeds: StateFlow<List<RssFeedEntity>> = repo.rssFeeds.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val focusTimer: StateFlow<FocusTimerSnapshot> = FocusTimerService.snapshot
    val focusAnalytics: StateFlow<FocusAnalyticsSummary> = repo.focusSessions
        .map { buildFocusAnalytics(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusAnalyticsSummary())
    val planAnalytics: StateFlow<PlanAnalyticsSummary> = repo.planExecutions
        .map { buildPlanAnalytics(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlanAnalyticsSummary())

    private data class HourlyCalendarCache(
        val key: Long,
        val dateLabel: String,
        val lunar: LunarDayInfo,
        val nextSolarTerm: Pair<String, Int>,
        val nextFestival: Pair<String, Int>?
    )

    private val chineseDateFormatter = SimpleDateFormat("yyyy年M月d日 EEEE", Locale.SIMPLIFIED_CHINESE)
    @Volatile
    private var cachedCalendarMeta: HourlyCalendarCache? = null
    private val _uiInForeground = MutableStateFlow(true)
    private var lastAstronomyUpdateElapsed = 0L
    private var lastKnownTimezoneId: String = TimeZone.getDefault().id

    private val _timezoneChangeNotice = MutableStateFlow<TimezoneChangeNotice?>(null)
    val timezoneChangeNotice: StateFlow<TimezoneChangeNotice?> = _timezoneChangeNotice.asStateFlow()

    private val _clockState = MutableStateFlow(readFastInitialClockState())
    val clockState: StateFlow<ClockTickState> = _clockState.asStateFlow()

    val locationGranted: StateFlow<Boolean> = briefingDelegate.locationGranted
    val resolvedCityName: StateFlow<String> = briefingDelegate.resolvedCityName
    val isPreciseDeviceLocation: StateFlow<Boolean> = briefingDelegate.isPreciseDeviceLocation
    val astronomy: StateFlow<SkyAstronomySnapshot> = briefingDelegate.astronomy
    val weather: StateFlow<WeatherSnapshot?> = briefingDelegate.weather
    val cityWeatherMap: StateFlow<Map<String, WeatherSnapshot>> = briefingDelegate.cityWeatherMap
    val weatherError: StateFlow<String?> = briefingDelegate.weatherError
    val weatherLoading: StateFlow<Boolean> = briefingDelegate.weatherLoading
    val citySearchResults: StateFlow<List<WeatherCityOption>> = briefingDelegate.citySearchResults
    val citySearching: StateFlow<Boolean> = briefingDelegate.citySearching
    val isBriefingSpeaking: StateFlow<Boolean> = briefingDelegate.isBriefingSpeaking

    val stopwatchState: StateFlow<StopwatchState> = toolsTimerDelegate.stopwatchState
    val countdownState: StateFlow<CountdownState> = toolsTimerDelegate.countdownState
    val metronomeState: StateFlow<MetronomeState> = toolsTimerDelegate.metronomeState

    private val _topRssList = MutableStateFlow<List<TopRssSuggestion>>(WeatherAndRssClient.DEFAULT_TOP_RSS_LIBRARY)
    val topRssList: StateFlow<List<TopRssSuggestion>> = _topRssList.asStateFlow()

    private val _rssArticles = MutableStateFlow<List<RssArticleItem>>(emptyList())
    val rssArticles: StateFlow<List<RssArticleItem>> = _rssArticles.asStateFlow()

    private val _rssLoading = MutableStateFlow(false)
    val rssLoading: StateFlow<Boolean> = _rssLoading.asStateFlow()

    private val _rssError = MutableStateFlow<String?>(null)
    val rssError: StateFlow<String?> = _rssError.asStateFlow()

    private val _invalidRssUrls = MutableStateFlow<Set<String>>(emptySet())
    val invalidRssUrls: StateFlow<Set<String>> = _invalidRssUrls.asStateFlow()

    private val _verifiedRssUrls = MutableStateFlow<Set<String>>(emptySet())
    val verifiedRssUrls: StateFlow<Set<String>> = _verifiedRssUrls.asStateFlow()

    private val _filteringRssLibrary = MutableStateFlow<String?>(null)
    val filteringRssLibrary: StateFlow<String?> = _filteringRssLibrary.asStateFlow()

    private val _rssImportStatus = MutableStateFlow<String?>(null)
    val rssImportStatus: StateFlow<String?> = _rssImportStatus.asStateFlow()

    private val _deletedRssLibraryGroups = MutableStateFlow<Set<String>>(emptySet())
    private val _removedRssUrls = MutableStateFlow<Set<String>>(emptySet())
    private var defaultRssItems: List<TopRssSuggestion> = WeatherAndRssClient.DEFAULT_TOP_RSS_LIBRARY
    private var importedRssItems: List<TopRssSuggestion> = emptyList()
    private var remoteRssDirectoryLoaded = false

    private val _scheduleSyncStatus = MutableStateFlow<String?>(null)
    val scheduleSyncStatus: StateFlow<String?> = _scheduleSyncStatus.asStateFlow()

    private val timezoneChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_TIMEZONE_CHANGED) return
            val extraTz = intent.getStringExtra("time-zone")
            if (!extraTz.isNullOrBlank() && TimeZone.getDefault().id != extraTz) {
                TimeZone.setDefault(TimeZone.getTimeZone(extraTz))
            }
            syncTimezoneIfChanged(showDialogIfForeground = _uiInForeground.value)
        }
    }

    init {
        ContextCompat.registerReceiver(
            app,
            timezoneChangedReceiver,
            IntentFilter(Intent.ACTION_TIMEZONE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        viewModelScope.launch(Dispatchers.IO) {
            repo.ensureDefaultsSeeded()
            _deletedRssLibraryGroups.value = repo.getDeletedRssLibraries()
            _removedRssUrls.value = repo.getRemovedRssUrls()
            _verifiedRssUrls.value = repo.getVerifiedRssUrls()
            _invalidRssUrls.value = repo.getInvalidRssUrls()
            importedRssItems = repo.getImportedRssLibraries()
            rebuildTopRssList()
            val cachedRss = repo.getCachedRssArticles().filter {
                WeatherAndRssClient.isWithinTwoDays(it.pubDate)
            }
            if (cachedRss.isNotEmpty() && _rssArticles.value.isEmpty()) {
                _rssArticles.value = cachedRss
            }
        }
        briefingDelegate.loadCachedWeather()
        startClockTicker()
        refreshLocationAndWeather()

        viewModelScope.launch {
            var initializedMetronomeSound = false
            repo.settings.collect { s ->
                AppMuteState.isMuted = s.appMuted
                voicePlayer.setVoiceByName(s.ttsVoiceName)
                if (!initializedMetronomeSound) {
                    initializedMetronomeSound = true
                    val savedMetaSound = runCatching { MetronomeSoundType.valueOf(s.metronomeSoundType) }
                        .getOrDefault(MetronomeSoundType.WOODBLOCK)
                    toolsTimerDelegate.setMetronomeSound(
                        sound = savedMetaSound,
                        soundUri = s.metronomeSoundUri,
                        displayName = s.metronomeSoundName
                    )
                }
                FocusTimerService.syncIdleSettings(
                    focusMin = s.pomodoroFocusMinutes,
                    shortMin = s.pomodoroShortBreakMinutes,
                    longMin = s.pomodoroLongBreakMinutes,
                    cycles = s.pomodoroCyclesBeforeLongBreak,
                    soundType = s.pomodoroSoundType,
                    soundUri = s.pomodoroSoundUri,
                    soundName = s.pomodoroSoundName,
                    audioMode = s.pomodoroAudioMode,
                    vibrate = s.pomodoroVibrate,
                    repeatCount = s.pomodoroRepeatCount,
                    selfDisciplineMode = s.pomodoroSelfDisciplineMode
                )
            }
        }
        viewModelScope.launch {
            repo.rssFeeds.collect { feeds ->
                if (feeds.isNotEmpty()) refreshRssArticles(feeds)
                else _rssArticles.value = emptyList()
            }
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        _uiInForeground.value = inForeground
        if (inForeground) {
            toolsTimerDelegate.syncCountdownOnForeground()
            syncTimezoneIfChanged(showDialogIfForeground = false)
        }
    }

    fun dismissTimezoneChangeNotice() {
        _timezoneChangeNotice.value = null
    }

    private fun syncTimezoneIfChanged(showDialogIfForeground: Boolean) {
        val currentTz = TimeZone.getDefault()
        if (currentTz.id == lastKnownTimezoneId) return
        val oldTz = TimeZone.getTimeZone(lastKnownTimezoneId)
        lastKnownTimezoneId = currentTz.id
        cachedCalendarMeta = null
        viewModelScope.launch {
            _clockState.value = withContext(Dispatchers.Default) { readNowClockState() }
        }
        briefingDelegate.refreshAstronomyNow()
        remindersDelegate.rescheduleAllEnabledOnTimezoneChange()
        if (showDialogIfForeground) {
            _timezoneChangeNotice.value = TimezoneChangeNotice(
                oldId = oldTz.id,
                oldDisplayName = formatTimezoneLabel(oldTz),
                oldUtcOffset = formatTimezoneUtcOffset(oldTz),
                newId = currentTz.id,
                newDisplayName = formatTimezoneLabel(currentTz),
                newUtcOffset = formatTimezoneUtcOffset(currentTz)
            )
        }
    }

    private fun formatTimezoneLabel(tz: TimeZone): String {
        val localized = tz.getDisplayName(tz.inDaylightTime(Date()), TimeZone.LONG, Locale.SIMPLIFIED_CHINESE)
        return if (!localized.isNullOrBlank() && !localized.startsWith("GMT") && !localized.startsWith("UTC")) {
            localized
        } else {
            tz.id.substringAfterLast('/').replace('_', ' ')
        }
    }

    private fun formatTimezoneUtcOffset(tz: TimeZone): String {
        val offsetMins = tz.getOffset(System.currentTimeMillis()) / 60_000
        val sign = if (offsetMins >= 0) "+" else "-"
        val absM = kotlin.math.abs(offsetMins)
        val h = absM / 60
        val m = absM % 60
        return if (m == 0) "UTC$sign$h" else String.format(Locale.US, "UTC%s%d:%02d", sign, h, m)
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            _uiInForeground.collectLatest { foreground ->
                if (!foreground) return@collectLatest
                while (isActive) {
                    _clockState.value = withContext(Dispatchers.Default) { readNowClockState() }
                    val nowElapsed = SystemClock.elapsedRealtime()
                    if (lastAstronomyUpdateElapsed == 0L || nowElapsed - lastAstronomyUpdateElapsed >= 30_000L) {
                        briefingDelegate.refreshAstronomyNow()
                        lastAstronomyUpdateElapsed = nowElapsed
                    }
                    val waitMs = (1000L - (System.currentTimeMillis() % 1000L)).coerceIn(200L, 1000L)
                    delay(waitMs)
                }
            }
        }
    }

    private fun readFastInitialClockState(): ClockTickState {
        val tz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz)
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val dateLabel = synchronized(chineseDateFormatter) {
            chineseDateFormatter.timeZone = tz
            chineseDateFormatter.format(cal.time)
        }
        return ClockTickState(
            hour = hour,
            minute = cal.get(Calendar.MINUTE),
            second = cal.get(Calendar.SECOND),
            millis = cal.get(Calendar.MILLISECOND),
            dateLabel = dateLabel,
            todayLunar = LunarCalendarHelper.getLunarInfo(year, month, day, hour),
            nextSolarTerm = "节气" to 0,
            nextFestival = null
        )
    }

    private fun readNowClockState(): ClockTickState {
        val tz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz)
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val tzHash = tz.id.hashCode().toLong() and 0xFFFFL
        val key = (((((year.toLong() * 100L + month) * 100L + day) * 100L) + hour) * 65536L) + tzHash
        val cached = cachedCalendarMeta?.takeIf { it.key == key } ?: HourlyCalendarCache(
            key = key,
            dateLabel = synchronized(chineseDateFormatter) {
                chineseDateFormatter.timeZone = tz
                chineseDateFormatter.format(cal.time)
            },
            lunar = LunarCalendarHelper.getLunarInfo(year, month, day, hour),
            nextSolarTerm = LunarCalendarHelper.findNextSolarTerm(cal),
            nextFestival = LunarCalendarHelper.findNextFestival(cal)
        ).also { cachedCalendarMeta = it }

        return ClockTickState(
            hour = hour,
            minute = cal.get(Calendar.MINUTE),
            second = cal.get(Calendar.SECOND),
            millis = cal.get(Calendar.MILLISECOND),
            dateLabel = cached.dateLabel,
            todayLunar = cached.lunar,
            nextSolarTerm = cached.nextSolarTerm,
            nextFestival = cached.nextFestival
        )
    }

    fun refreshLocationAndWeather() = briefingDelegate.refreshLocationAndWeather()
    fun refreshAllSavedCitiesWeather() = briefingDelegate.refreshAllSavedCitiesWeather()
    fun addCurrentLocationWeatherCity() = briefingDelegate.addCurrentLocationWeatherCity()
    fun selectWeatherCity(option: WeatherCityOption?) = briefingDelegate.selectWeatherCity(option)
    fun searchWeatherCities(query: String) = briefingDelegate.searchWeatherCities(query)
    fun addSavedWeatherCity(option: WeatherCityOption, moveToFirst: Boolean = false) =
        briefingDelegate.addSavedWeatherCity(option, moveToFirst)
    fun removeSavedWeatherCity(option: WeatherCityOption) = briefingDelegate.removeSavedWeatherCity(option)
    fun reorderWeatherCities(ordered: List<WeatherCityOption>) = briefingDelegate.reorderWeatherCities(ordered)
    fun resetSkyToCurrentWeatherCity() = briefingDelegate.syncAstronomyToWeatherCity()
    fun locateSkyToDeviceNow() = briefingDelegate.locateSkyToDeviceNow()
    fun triggerDashboardAutoSpeakIfEnabled() = briefingDelegate.triggerDashboardAutoSpeakIfEnabled(
        _clockState.value, alarms.value, schedules.value, recurringTasks.value,
        fixedChimes.value, intervalReminders.value, focusTimer.value, _rssArticles.value
    )
    fun speakDashboardBriefing() = briefingDelegate.speakDashboardBriefing(
        _clockState.value, alarms.value, schedules.value, recurringTasks.value,
        fixedChimes.value, intervalReminders.value, focusTimer.value, _rssArticles.value
    )
    fun toggleDashboardBriefing() = briefingDelegate.toggleDashboardBriefing(
        _clockState.value, alarms.value, schedules.value, recurringTasks.value,
        fixedChimes.value, intervalReminders.value, focusTimer.value, _rssArticles.value
    )
    fun stopDashboardBriefing() = briefingDelegate.stopDashboardBriefing()

    // --- Settings, Appearance, Theme, Voices ---
    fun setAppearanceMode(mode: AppearanceMode) { viewModelScope.launch { repo.setAppearanceMode(mode) } }
    fun setAccentTheme(theme: AccentTheme) { viewModelScope.launch { repo.setAccentTheme(theme) } }
    fun setTtsVoiceName(voiceName: String) {
        voicePlayer.setVoiceByName(voiceName)
        viewModelScope.launch { repo.setTtsVoiceName(voiceName) }
    }
    fun setDashboardAutoSpeak(enabled: Boolean) { viewModelScope.launch { repo.setDashboardAutoSpeak(enabled) } }
    fun setAppMuted(muted: Boolean) {
        AppMuteState.isMuted = muted
        if (muted) {
            briefingDelegate.stopDashboardBriefing()
            toolsTimerDelegate.stopMetronome()
            voicePlayer.stopSpeaking()
            if (AlarmPlaybackService.activeAlert.value.isRinging) {
                runCatching {
                    app.startService(
                        Intent(app, AlarmPlaybackService::class.java).apply {
                            action = AlarmPlaybackService.ACTION_DISMISS
                        }
                    )
                }
            }
        }
        viewModelScope.launch { repo.setAppMuted(muted) }
    }
    fun setBriefingModuleEnabled(moduleId: String, enabled: Boolean) {
        viewModelScope.launch { repo.setBriefingModuleEnabled(moduleId, enabled) }
    }
    fun setMainTabsOrder(tabs: List<String>) { viewModelScope.launch { repo.setMainTabsOrder(tabs) } }
    fun resetMainTabsToDefault() { viewModelScope.launch { repo.setMainTabsOrder(DEFAULT_MAIN_TABS) } }
    fun getAvailableTtsVoices(): List<TtsVoiceOption> = voicePlayer.getAvailableVoices()
    fun isTtsReady(): Boolean = voicePlayer.isTtsAvailable()

    fun testVoiceAndSound(text: String, soundType: AlarmSoundType = AlarmSoundType.CHIME) {
        viewModelScope.launch {
            val pattern = ToneSynthesizer.createAlarmPattern(soundType)
            for ((samples, stepDelay) in pattern.take(2)) {
                ToneSynthesizer.playPcmOnce(samples, AudioAttributes.USAGE_MEDIA)
                delay(stepDelay)
            }
            voicePlayer.speakAndWait(text)
        }
    }

    // --- Delegated Reminders & Plans ---
    fun saveAlarm(
        existingId: Long = 0L, hour: Int, minute: Int, label: String, repeatMask: Int,
        repeatMode: String, customRepeatMinutes: Int, soundType: AlarmSoundType, soundUri: String?,
        soundDisplayName: String?, audioMode: ReminderAudioMode, repeatCount: Int, vibrate: Boolean
    ) = remindersDelegate.saveAlarm(
        existingId, hour, minute, label, repeatMask, repeatMode, customRepeatMinutes,
        soundType, soundUri, soundDisplayName, audioMode, repeatCount, vibrate
    )
    fun toggleAlarm(alarm: AlarmEntity) = remindersDelegate.toggleAlarm(alarm)
    fun deleteAlarm(alarm: AlarmEntity) = remindersDelegate.deleteAlarm(alarm)

    fun saveScheduleEvent(
        existingId: Long = 0L, title: String, year: Int, month: Int, day: Int, hour: Int, minute: Int,
        repeatMode: String, repeatDaysMask: Int, customRepeatMinutes: Int, soundType: AlarmSoundType,
        soundUri: String?, soundDisplayName: String?, audioMode: ReminderAudioMode, repeatCount: Int,
        vibrate: Boolean, cityId: Long? = null, timezoneId: String? = null
    ) = remindersDelegate.saveScheduleEvent(
        existingId, title, year, month, day, hour, minute, repeatMode, repeatDaysMask,
        customRepeatMinutes, soundType, soundUri, soundDisplayName, audioMode, repeatCount,
        vibrate, cityId, timezoneId
    )
    fun toggleSchedule(event: ScheduleEventEntity) = remindersDelegate.toggleSchedule(event)
    fun deleteSchedule(event: ScheduleEventEntity) = remindersDelegate.deleteSchedule(event)
    fun addWorldCity(preset: WorldCityPreset) = remindersDelegate.addWorldCity(preset)
    fun deleteWorldCity(city: WorldCityEntity) = remindersDelegate.deleteWorldCity(city, schedules.value)

    fun saveFixedChime(
        existingId: Long = 0L, title: String, minuteOfHour: Int, startHour: Int, endHour: Int,
        repeatDaysMask: Int, repeatMode: String, soundType: AlarmSoundType, soundUri: String?,
        soundDisplayName: String?, audioMode: ReminderAudioMode, repeatCount: Int, vibrate: Boolean
    ) = remindersDelegate.saveFixedChime(
        existingId, title, minuteOfHour, startHour, endHour, repeatDaysMask, repeatMode,
        soundType, soundUri, soundDisplayName, audioMode, repeatCount, vibrate
    )
    fun toggleFixedChime(chime: FixedChimeEntity) = remindersDelegate.toggleFixedChime(chime)
    fun deleteFixedChime(chime: FixedChimeEntity) = remindersDelegate.deleteFixedChime(chime)

    fun saveIntervalReminder(
        existingId: Long = 0L, title: String, intervalMinutes: Int, maxOccurrences: Int,
        repeatDaysMask: Int, repeatMode: String, soundType: AlarmSoundType, soundUri: String?,
        soundDisplayName: String?, audioMode: ReminderAudioMode, repeatCount: Int, vibrate: Boolean
    ) = remindersDelegate.saveIntervalReminder(
        existingId, title, intervalMinutes, maxOccurrences, repeatDaysMask, repeatMode,
        soundType, soundUri, soundDisplayName, audioMode, repeatCount, vibrate
    )
    fun toggleIntervalReminder(reminder: IntervalReminderEntity) = remindersDelegate.toggleIntervalReminder(reminder)
    fun deleteIntervalReminder(reminder: IntervalReminderEntity) = remindersDelegate.deleteIntervalReminder(reminder)

    fun saveRecurringPlan(
        existingId: Long = 0L, title: String, startHour: Int, startMinute: Int, workMinutes: Int,
        breakMinutes: Int, longBreakMinutes: Int = 15, rounds: Int, repeatDaysMask: Int,
        repeatMode: String, customRepeatMinutes: Int, soundType: AlarmSoundType, soundUri: String?,
        soundDisplayName: String?, audioMode: ReminderAudioMode, repeatCount: Int, vibrate: Boolean,
        selfDisciplineMode: Boolean = false
    ) = remindersDelegate.saveRecurringPlan(
        existingId, title, startHour, startMinute, workMinutes, breakMinutes, longBreakMinutes, rounds,
        repeatDaysMask, repeatMode, customRepeatMinutes, soundType, soundUri, soundDisplayName,
        audioMode, repeatCount, vibrate, selfDisciplineMode
    )
    fun toggleRecurringTask(task: RecurringTaskEntity) = remindersDelegate.toggleRecurringTask(task)
    fun completeOnePlanRoundNow(task: RecurringTaskEntity) = remindersDelegate.completeOnePlanRoundNow(task)
    fun deleteRecurringTask(task: RecurringTaskEntity) = remindersDelegate.deleteRecurringTask(task)
    fun clearPlanExecutions() = remindersDelegate.clearPlanExecutions()

    fun exportSchedulesToIcs(): String = CalendarIcsSync.exportSchedulesToIcs(schedules.value)

    fun importSchedulesFromIcs(rawContent: String) {
        viewModelScope.launch {
            val parsed = CalendarIcsSync.parseIcsToSchedules(rawContent)
            if (parsed.isEmpty()) {
                _scheduleSyncStatus.value = "未识别到可导入的 Google 日历兼容事件"
                return@launch
            }
            val added = repo.importSchedulesDedup(parsed)
            added.forEach { ev ->
                if (ev.isEnabled) AlarmScheduler.scheduleScheduleEvent(app, ev)
            }
            _scheduleSyncStatus.value = if (added.isNotEmpty()) {
                "已成功导入 ${added.size} 条兼容日历日程"
            } else {
                "所选日历中的事件均已存在"
            }
        }
    }

    fun clearScheduleSyncStatus() { _scheduleSyncStatus.value = null }

    // --- RSS ---
    private fun rebuildTopRssList() {
        val deleted = _deletedRssLibraryGroups.value
        val removed = _removedRssUrls.value
        val base = defaultRssItems.filterNot {
            it.libraryGroup.ifBlank { "推荐源库" } in deleted ||
                it.url.trim().lowercase(Locale.US) in removed
        }
        val custom = importedRssItems.filterNot {
            it.libraryGroup.ifBlank { "导入源库" } in deleted ||
                it.url.trim().lowercase(Locale.US) in removed
        }
        _topRssList.value = base + custom
    }

    fun loadTopRssDirectory(forceRefresh: Boolean = false) {
        if (!forceRefresh && remoteRssDirectoryLoaded) return
        viewModelScope.launch {
            _rssLoading.value = true
            _rssError.value = null
            WeatherAndRssClient.fetchTopRssDirectory()
                .onSuccess { rawList ->
                    remoteRssDirectoryLoaded = true
                    defaultRssItems = if (rawList.isNotEmpty()) rawList else WeatherAndRssClient.DEFAULT_TOP_RSS_LIBRARY
                    rebuildTopRssList()
                }
                .onFailure { _rssError.value = it.message ?: "无法加载推荐源列表" }
            _rssLoading.value = false
        }
    }

    fun filterInvalidRssSources(targetLibraryGroup: String) {
        if (_filteringRssLibrary.value != null) return
        viewModelScope.launch {
            _filteringRssLibrary.value = targetLibraryGroup
            _rssError.value = null
            _rssImportStatus.value = "正在检测【$targetLibraryGroup】中的订阅源连通性..."

            val targetItems = _topRssList.value.filter {
                it.libraryGroup.ifBlank { "推荐源库" } == targetLibraryGroup
            }
            var passedCount = 0
            var failedCount = 0

            targetItems.chunked(5).forEach { batch ->
                val results = coroutineScope {
                    batch.map { item ->
                        async(Dispatchers.IO) {
                            item to WeatherAndRssClient.validateRssFeed(item.url)
                        }
                    }.awaitAll()
                }
                val passedInBatch = results.filter { it.second }
                    .map { it.first.url.trim().lowercase(Locale.US) }
                    .toSet()
                val failedInBatch = results.filter { !it.second }
                    .map { it.first.url.trim().lowercase(Locale.US) }
                    .toSet()

                passedCount += passedInBatch.size
                failedCount += failedInBatch.size

                if (passedInBatch.isNotEmpty() || failedInBatch.isNotEmpty()) {
                    _verifiedRssUrls.value = (_verifiedRssUrls.value + passedInBatch) - failedInBatch
                    _invalidRssUrls.value = _invalidRssUrls.value - failedInBatch - passedInBatch
                }
                if (failedInBatch.isNotEmpty()) {
                    _removedRssUrls.value = _removedRssUrls.value + failedInBatch
                    val filteredImported = importedRssItems.filterNot {
                        it.libraryGroup.ifBlank { "导入源库" } == targetLibraryGroup &&
                            it.url.trim().lowercase(Locale.US) in failedInBatch
                    }
                    if (filteredImported.size != importedRssItems.size) {
                        importedRssItems = filteredImported
                    }
                    rebuildTopRssList()
                }
            }

            repo.saveVerifiedRssUrls(_verifiedRssUrls.value)
            repo.saveInvalidRssUrls(_invalidRssUrls.value)
            repo.saveRemovedRssUrls(_removedRssUrls.value)
            repo.saveImportedRssLibraries(importedRssItems)

            _rssImportStatus.value = if (failedCount == 0) {
                "【$targetLibraryGroup】检测完成：全部 $passedCount 个源可用"
            } else {
                "【$targetLibraryGroup】检测完成：$passedCount 个可用，已自动删除 $failedCount 个无效源"
            }
            _filteringRssLibrary.value = null
        }
    }

    fun importRssSourceLibrary(rawText: String, libraryName: String = "") {
        viewModelScope.launch {
            val targetLib = libraryName.trim().ifBlank { "导入源库" }
            val parsed = WeatherAndRssClient.parseImportedRssLibrary(
                raw = rawText,
                defaultCategory = "导入源",
                libraryGroup = targetLib
            )
            if (parsed.isEmpty()) {
                _rssImportStatus.value = "未识别到有效格式的 RSS 源链接（支持 OPML / JSON / Markdown / 链接列表）"
                return@launch
            }
            val parsedUrls = parsed.map { it.url.trim().lowercase(Locale.US) }.toSet()
            if (parsedUrls.any { it in _removedRssUrls.value }) {
                val updatedRemoved = _removedRssUrls.value - parsedUrls
                _removedRssUrls.value = updatedRemoved
                repo.saveRemovedRssUrls(updatedRemoved)
            }
            val existingKeys = importedRssItems
                .map { "${it.libraryGroup}|${it.url.trim().lowercase(Locale.US)}" }
                .toSet()
            val newItems = parsed.filter {
                "${it.libraryGroup}|${it.url.trim().lowercase(Locale.US)}" !in existingKeys
            }
            val updatedDeleted = _deletedRssLibraryGroups.value - targetLib
            _deletedRssLibraryGroups.value = updatedDeleted
            repo.saveDeletedRssLibraries(updatedDeleted)
            if (newItems.isNotEmpty()) {
                importedRssItems = importedRssItems + newItems
                repo.saveImportedRssLibraries(importedRssItems)
                val importedUrls = newItems.map { it.url.trim().lowercase(Locale.US) }.toSet()
                val updatedInvalid = _invalidRssUrls.value - importedUrls
                _invalidRssUrls.value = updatedInvalid
                repo.saveInvalidRssUrls(updatedInvalid)
            }
            rebuildTopRssList()
            _rssImportStatus.value = "已添加源库【$targetLib】：共 ${newItems.size} 个新条目，点开该库即可订阅、检测或删除"
        }
    }

    fun deleteRssSourceLibrary(libraryGroup: String) {
        viewModelScope.launch {
            val updatedDeleted = _deletedRssLibraryGroups.value + libraryGroup
            _deletedRssLibraryGroups.value = updatedDeleted
            repo.saveDeletedRssLibraries(updatedDeleted)
            val remainingImported = importedRssItems.filterNot {
                it.libraryGroup.ifBlank { "导入源库" } == libraryGroup
            }
            if (remainingImported.size != importedRssItems.size) {
                importedRssItems = remainingImported
                repo.saveImportedRssLibraries(remainingImported)
            }
            rebuildTopRssList()
            _rssImportStatus.value = "已删除源库【$libraryGroup】"
        }
    }

    fun clearRssImportStatus() { _rssImportStatus.value = null }

    fun subscribeRssFeed(title: String, url: String, category: String = "订阅") {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        val normalized = cleanUrl.lowercase(Locale.US)
        viewModelScope.launch {
            _invalidRssUrls.value = _invalidRssUrls.value - normalized
            if (normalized in _removedRssUrls.value) {
                val updatedRemoved = _removedRssUrls.value - normalized
                _removedRssUrls.value = updatedRemoved
                repo.saveRemovedRssUrls(updatedRemoved)
            }
            repo.addRssFeed(RssFeedEntity(title = title.trim().ifBlank { cleanUrl }, url = cleanUrl, category = category))
        }
    }
    fun reorderRssFeeds(ordered: List<RssFeedEntity>) {
        viewModelScope.launch {
            repo.saveRssFeedsOrder(ordered.map { it.id })
        }
    }
    fun deleteRssFeed(feed: RssFeedEntity) { viewModelScope.launch { repo.deleteRssFeed(feed) } }
    fun refreshRssArticles(feeds: List<RssFeedEntity> = rssFeeds.value) {
        if (feeds.isEmpty()) return
        viewModelScope.launch {
            _rssLoading.value = true
            _rssError.value = null
            val perFeedLists = mutableListOf<List<RssArticleItem>>()
            var successCount = 0
            var failedCount = 0
            coroutineScope {
                feeds.map { feed ->
                    async(Dispatchers.IO) {
                        WeatherAndRssClient.fetchRssFeedArticles(feed.url, feed.title)
                    }
                }.awaitAll().forEach { res ->
                    res.onSuccess { list ->
                        successCount++
                        if (list.isNotEmpty()) perFeedLists.add(list)
                    }.onFailure {
                        failedCount++
                    }
                }
            }
            val interleaved = mutableListOf<RssArticleItem>()
            var depth = 0
            while (interleaved.size < 60) {
                var addedAtDepth = false
                for (list in perFeedLists) {
                    if (depth < list.size) {
                        interleaved.add(list[depth])
                        addedAtDepth = true
                        if (interleaved.size >= 60) break
                    }
                }
                if (!addedAtDepth) break
                depth++
            }
            if (successCount > 0 || failedCount == 0) {
                _rssArticles.value = interleaved
                viewModelScope.launch(Dispatchers.IO) { repo.saveCachedRssArticles(interleaved) }
            }
            if (interleaved.isEmpty() && failedCount > 0 && successCount == 0) {
                _rssError.value = "部分订阅源暂时无法读取，可在“管理 / 导入”中点击“检测”排查不可用源"
            }
            _rssLoading.value = false
        }
    }

    // --- Delegated Tools ---
    fun toggleStopwatch() = toolsTimerDelegate.toggleStopwatch()
    fun resetStopwatch() = toolsTimerDelegate.resetStopwatch()
    fun recordLap() = toolsTimerDelegate.recordLap()
    fun setCountdownDuration(totalSeconds: Int, label: String? = null) = toolsTimerDelegate.setCountdownDuration(totalSeconds, label)
    fun updateCountdownReminderOptions(
        soundType: AlarmSoundType, soundUri: String?, soundDisplayName: String?,
        audioMode: ReminderAudioMode, vibrate: Boolean, repeatCount: Int
    ) = toolsTimerDelegate.updateCountdownReminderOptions(soundType, soundUri, soundDisplayName, audioMode, vibrate, repeatCount)
    fun startOrResumeCountdown() = toolsTimerDelegate.startOrResumeCountdown()
    fun pauseCountdown() = toolsTimerDelegate.pauseCountdown()
    fun resetCountdown() = toolsTimerDelegate.resetCountdown()
    fun setMetronomeBpm(bpm: Int) = toolsTimerDelegate.setMetronomeBpm(bpm)
    fun setMetronomeTimeSignature(beatsPerBar: Int, beatUnit: Int) = toolsTimerDelegate.setMetronomeTimeSignature(beatsPerBar, beatUnit)
    fun setMetronomeSound(sound: MetronomeSoundType, soundUri: String? = null, displayName: String? = null) {
        toolsTimerDelegate.setMetronomeSound(sound, soundUri, displayName)
        viewModelScope.launch {
            repo.setMetronomeSound(sound.name, soundUri, displayName)
        }
    }
    fun setMetronomeDuration(minutes: Int) = toolsTimerDelegate.setMetronomeDuration(minutes)
    fun tapMetronomeTempo() = toolsTimerDelegate.tapMetronomeTempo()
    fun toggleMetronome() = toolsTimerDelegate.toggleMetronome()
    fun stopMetronome() = toolsTimerDelegate.stopMetronome()

    // --- Focus Tags & Pomodoro ---
    fun addFocusTag(tag: String) { viewModelScope.launch { repo.addFocusTag(tag) } }
    fun removeCustomFocusTag(tag: String) {
        viewModelScope.launch {
            repo.removeCustomFocusTag(tag)
            if (focusTimer.value.tag == tag) {
                val fallback = settings.value.customFocusTags.firstOrNull { it != tag } ?: "专注"
                FocusTimerService.selectTag(fallback)
            }
        }
    }
    fun restoreDefaultFocusTags() { viewModelScope.launch { repo.restoreDefaultFocusTags() } }
    fun setPomodoroSelfDisciplineMode(enabled: Boolean) { viewModelScope.launch { repo.setPomodoroSelfDisciplineMode(enabled) } }
    fun updatePomodoroDefaults(
        focusMin: Int, shortMin: Int, longMin: Int, cycles: Int,
        soundType: AlarmSoundType, soundUri: String?, soundName: String?,
        audioMode: ReminderAudioMode, vibrate: Boolean, repeatCount: Int
    ) {
        viewModelScope.launch {
            repo.updatePomodoroDefaults(
                focusMin = focusMin, shortBreakMin = shortMin, longBreakMin = longMin, cycles = cycles,
                soundType = soundType.name, soundUri = soundUri, soundName = soundName,
                audioMode = audioMode.name, vibrate = vibrate, repeatCount = repeatCount
            )
        }
    }
    fun resetPomodoroDefaults() { viewModelScope.launch { repo.resetPomodoroDefaults() } }
    fun selectPomodoroPhase(phase: PomodoroPhase) = FocusTimerService.selectPhaseWhenIdle(phase)
    fun selectPomodoroTag(tag: String) = FocusTimerService.selectTag(tag)
    fun startPomodoro() {
        val snap = focusTimer.value
        val dur = when (snap.phase) {
            PomodoroPhase.FOCUS -> snap.focusMinutesSetting * 60
            PomodoroPhase.SHORT_BREAK -> snap.shortBreakMinutesSetting * 60
            PomodoroPhase.LONG_BREAK -> snap.longBreakMinutesSetting * 60
        }
        FocusTimerService.start(app, snap.phase, snap.tag, dur)
    }
    fun startPlanAsPomodoro(task: RecurringTaskEntity) {
        FocusTimerService.startPlan(app, task, PomodoroPhase.FOCUS)
    }
    fun startPlanBreak() = FocusTimerService.startPlanBreak(app)
    fun skipPlanStage() = FocusTimerService.skipPlanStage(app)
    fun pausePlan() = FocusTimerService.pausePlan(app)
    fun resumePlan() = FocusTimerService.resumePlan(app)
    fun stopPlan() = FocusTimerService.stopPlan(app)
    fun pausePomodoro() = FocusTimerService.pause(app)
    fun resumePomodoro() = FocusTimerService.resume(app)
    fun stopPomodoro() = FocusTimerService.stop(app)
    fun clearFocusHistory() { viewModelScope.launch { repo.clearFocusHistory() } }

    override fun onCleared() {
        runCatching { app.unregisterReceiver(timezoneChangedReceiver) }
        toolsTimerDelegate.clear()
        voicePlayer.release()
        super.onCleared()
    }
}
