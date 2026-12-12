package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.alarm.AlarmScheduler
import com.example.audio.VoiceAlertPlayer
import com.example.data.AlarmEntity
import com.example.data.ChronosRepository
import com.example.data.FixedChimeEntity
import com.example.data.IntervalReminderEntity
import com.example.data.RecurringTaskEntity
import com.example.data.ScheduleEventEntity
import com.example.lunar.AstronomyCalculator
import com.example.lunar.CelestialPosition
import com.example.lunar.SkyAstronomySnapshot
import com.example.network.RssArticleItem
import com.example.network.WeatherAndRssClient
import com.example.network.WeatherSnapshot
import com.example.service.FocusTimerSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs

fun weatherCityCacheKey(city: WeatherCityOption): String {
    return String.format(Locale.US, "%.3f,%.3f", city.latitude, city.longitude)
}

internal class DashboardBriefingDelegate(
    private val context: Context,
    private val repo: ChronosRepository,
    private val scope: CoroutineScope,
    private val voicePlayer: VoiceAlertPlayer
) {
    private val _observerCoords = MutableStateFlow(39.9042 to 116.4074)

    private val _locationGranted = MutableStateFlow(false)
    val locationGranted: StateFlow<Boolean> = _locationGranted.asStateFlow()

    private val _resolvedCityName = MutableStateFlow("北京")
    val resolvedCityName: StateFlow<String> = _resolvedCityName.asStateFlow()

    private val _isPreciseDeviceLocation = MutableStateFlow(false)
    val isPreciseDeviceLocation: StateFlow<Boolean> = _isPreciseDeviceLocation.asStateFlow()

    private val _astronomy = MutableStateFlow(
        SkyAstronomySnapshot(
            latitude = 39.9042,
            longitude = 116.4074,
            sunPos = CelestialPosition(180.0, 45.0),
            moonPos = CelestialPosition(90.0, 30.0),
            sunrise = null,
            sunset = null,
            moonrise = null,
            moonset = null,
            moonPhaseAngleDeg = 0.0,
            moonIllumination = 0.5,
            moonPhaseName = "月相"
        )
    )
    val astronomy: StateFlow<SkyAstronomySnapshot> = _astronomy.asStateFlow()

    private val _weather = MutableStateFlow<WeatherSnapshot?>(null)
    val weather: StateFlow<WeatherSnapshot?> = _weather.asStateFlow()

    private val _cityWeatherMap = MutableStateFlow<Map<String, WeatherSnapshot>>(emptyMap())
    val cityWeatherMap: StateFlow<Map<String, WeatherSnapshot>> = _cityWeatherMap.asStateFlow()

    private val _weatherError = MutableStateFlow<String?>(null)
    val weatherError: StateFlow<String?> = _weatherError.asStateFlow()

    private val _weatherLoading = MutableStateFlow(false)
    val weatherLoading: StateFlow<Boolean> = _weatherLoading.asStateFlow()

    private val _citySearchResults = MutableStateFlow<List<WeatherCityOption>>(emptyList())
    val citySearchResults: StateFlow<List<WeatherCityOption>> = _citySearchResults.asStateFlow()

    private val _citySearching = MutableStateFlow(false)
    val citySearching: StateFlow<Boolean> = _citySearching.asStateFlow()

    val isBriefingSpeaking: StateFlow<Boolean> = voicePlayer.isSpeaking

    private var autoBriefingSpokenOnce = false
    private var citySearchJob: Job? = null
    private var briefingJob: Job? = null

    private suspend fun updateAstronomyAsync(lat: Double, lon: Double) {
        _astronomy.value = withContext(Dispatchers.Default) {
            AstronomyCalculator.computeSnapshot(lat, lon)
        }
    }

    fun loadCachedWeather() {
        scope.launch(Dispatchers.IO) {
            repo.getCachedWeather()?.let { cached ->
                if (_weather.value == null) {
                    _weather.value = cached
                }
            }
        }
    }

    fun refreshAstronomyNow() {
        val (lat, lon) = _observerCoords.value
        scope.launch {
            updateAstronomyAsync(lat, lon)
        }
    }

    fun syncAstronomyToWeatherCity() {
        _isPreciseDeviceLocation.value = false
        scope.launch {
            val s = repo.settings.first()
            val firstCity = s.savedWeatherCities.firstOrNull()
            if (firstCity != null) {
                _observerCoords.value = firstCity.latitude to firstCity.longitude
                _resolvedCityName.value = firstCity.cityName
                updateAstronomyAsync(firstCity.latitude, firstCity.longitude)
            } else if (s.weatherCityLat != null && s.weatherCityLon != null && s.weatherCityName.isNotBlank()) {
                _observerCoords.value = s.weatherCityLat to s.weatherCityLon
                _resolvedCityName.value = s.weatherCityName
                updateAstronomyAsync(s.weatherCityLat, s.weatherCityLon)
            } else {
                val (lat, lon) = _observerCoords.value
                updateAstronomyAsync(lat, lon)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun locateSkyToDeviceNow() {
        scope.launch {
            val hasFine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            _locationGranted.value = hasFine || hasCoarse
            if (!hasFine && !hasCoarse) return@launch
            val loc = resolveBestDeviceLocation(hasFine)
            if (loc != null) {
                _observerCoords.value = loc.latitude to loc.longitude
                _resolvedCityName.value = "我"
                _isPreciseDeviceLocation.value = true
                updateAstronomyAsync(loc.latitude, loc.longitude)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshLocationAndWeather() {
        scope.launch {
            val s = repo.settings.first()
            val hasFine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            _locationGranted.value = hasFine || hasCoarse

            val firstCity = s.savedWeatherCities.firstOrNull()
            if (firstCity != null) {
                _isPreciseDeviceLocation.value = false
                _observerCoords.value = firstCity.latitude to firstCity.longitude
                _resolvedCityName.value = firstCity.cityName
                updateAstronomyAsync(firstCity.latitude, firstCity.longitude)
                fetchWeatherFor(firstCity.latitude, firstCity.longitude, weatherCityCacheKey(firstCity))
                refreshAllSavedCitiesWeather(s.savedWeatherCities)
            } else {
                val located = resolveCurrentLocatedCityOption(hasFine, hasCoarse)
                repo.upsertLocatedWeatherCity(located, moveToFirstIfEmpty = true)
                _isPreciseDeviceLocation.value = false
                _observerCoords.value = located.latitude to located.longitude
                _resolvedCityName.value = located.cityName
                updateAstronomyAsync(located.latitude, located.longitude)
                fetchWeatherFor(located.latitude, located.longitude, weatherCityCacheKey(located))
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun addCurrentLocationWeatherCity() {
        scope.launch {
            _weatherLoading.value = true
            val hasFine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            _locationGranted.value = hasFine || hasCoarse
            val located = resolveCurrentLocatedCityOption(hasFine, hasCoarse)
            val wasEmpty = repo.settings.first().savedWeatherCities.isEmpty()
            repo.upsertLocatedWeatherCity(located, moveToFirstIfEmpty = true)
            if (wasEmpty) {
                _isPreciseDeviceLocation.value = false
                _observerCoords.value = located.latitude to located.longitude
                _resolvedCityName.value = located.cityName
                updateAstronomyAsync(located.latitude, located.longitude)
            }
            fetchWeatherFor(located.latitude, located.longitude, weatherCityCacheKey(located), updatePrimary = wasEmpty)
            _weatherLoading.value = false
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveCurrentLocatedCityOption(
        hasFine: Boolean,
        hasCoarse: Boolean
    ): WeatherCityOption {
        var resolvedLat: Double? = null
        var resolvedLon: Double? = null
        var resolvedName: String? = null

        if (hasFine || hasCoarse) {
            val loc = resolveBestDeviceLocation(hasFine)
            if (loc != null) {
                resolvedLat = loc.latitude
                resolvedLon = loc.longitude
                resolvedName = WeatherAndRssClient.reverseGeocodeCity(context, loc.latitude, loc.longitude)
            }
        }

        if (resolvedLat == null || resolvedLon == null) {
            val ipLoc = WeatherAndRssClient.detectIpCityLocation()
            if (ipLoc != null) {
                resolvedLat = ipLoc.latitude
                resolvedLon = ipLoc.longitude
                resolvedName = ipLoc.cityName
            }
        }

        val finalLat = resolvedLat ?: 39.9042
        val finalLon = resolvedLon ?: 116.4074
        val cleanName = resolvedName?.takeIf { it.isNotBlank() }
            ?: findNearestPresetCityName(finalLat, finalLon)
            ?: String.format(Locale.US, "%.2f°,%.2f°", finalLat, finalLon)
        return WeatherCityOption(
            cityName = cleanName,
            countryName = "中国",
            latitude = finalLat,
            longitude = finalLon,
            pinyin = hanziToPinyin(cleanName),
            isLocatedCity = true
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveBestDeviceLocation(hasFine: Boolean): Location? {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (hasFine) {
                add(LocationManager.GPS_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        val cachedCandidates = providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }
        val maxCachedAccuracy = if (hasFine) 150f else 600f
        val maxCachedAgeMs = if (hasFine) 2 * 60_000L else 5 * 60_000L
        val bestRecentAccurate = cachedCandidates
            .filter { System.currentTimeMillis() - it.time < maxCachedAgeMs }
            .minWithOrNull(
                compareBy<Location> { if (it.hasAccuracy()) it.accuracy else 9999f }
                    .thenByDescending { it.time }
            )

        if (bestRecentAccurate != null && (!bestRecentAccurate.hasAccuracy() || bestRecentAccurate.accuracy <= maxCachedAccuracy)) {
            return bestRecentAccurate
        }

        val activeProvider = when {
            hasFine && runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false) ->
                LocationManager.FUSED_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            else -> null
        }

        val fresh = if (activeProvider != null) {
            withTimeoutOrNull(5500L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        runCatching {
                            lm.getCurrentLocation(
                                activeProvider,
                                null,
                                ContextCompat.getMainExecutor(context)
                            ) { loc ->
                                if (cont.isActive) cont.resume(loc)
                            }
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        val listener = object : LocationListener {
                            override fun onLocationChanged(location: Location) {
                                lm.removeUpdates(this)
                                if (cont.isActive) cont.resume(location)
                            }
                        }
                        runCatching {
                            @Suppress("DEPRECATION")
                            lm.requestSingleUpdate(activeProvider, listener, Looper.getMainLooper())
                            cont.invokeOnCancellation { lm.removeUpdates(listener) }
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            }
        } else null

        return fresh ?: bestRecentAccurate ?: cachedCandidates.maxByOrNull { it.time }
    }

    private fun findNearestPresetCityName(lat: Double, lon: Double): String? {
        val nearest = WEATHER_CITY_OPTIONS.minByOrNull {
            val dLat = it.latitude - lat
            val dLon = it.longitude - lon
            dLat * dLat + dLon * dLon
        } ?: return null
        return if (abs(nearest.latitude - lat) < 0.8 && abs(nearest.longitude - lon) < 0.8) {
            nearest.cityName
        } else null
    }

    fun selectWeatherCity(option: WeatherCityOption?) {
        scope.launch {
            if (option == null) {
                val hasFine = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                val hasCoarse = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                val located = resolveCurrentLocatedCityOption(hasFine, hasCoarse)
                repo.upsertLocatedWeatherCity(located, moveToFirstIfEmpty = true)
                repo.promoteWeatherCityToFirst(located)
                _isPreciseDeviceLocation.value = false
                _resolvedCityName.value = located.cityName
                _observerCoords.value = located.latitude to located.longitude
                updateAstronomyAsync(located.latitude, located.longitude)
                fetchWeatherFor(located.latitude, located.longitude, weatherCityCacheKey(located))
            } else {
                repo.promoteWeatherCityToFirst(option)
                _isPreciseDeviceLocation.value = false
                _resolvedCityName.value = option.cityName
                _observerCoords.value = option.latitude to option.longitude
                updateAstronomyAsync(option.latitude, option.longitude)
                fetchWeatherFor(option.latitude, option.longitude, weatherCityCacheKey(option))
            }
        }
    }

    fun addSavedWeatherCity(option: WeatherCityOption, moveToFirst: Boolean = false) {
        scope.launch {
            val wasEmpty = repo.settings.first().savedWeatherCities.isEmpty()
            repo.addSavedWeatherCity(option, moveToFirst = moveToFirst)
            if (moveToFirst || wasEmpty) {
                _isPreciseDeviceLocation.value = false
                _resolvedCityName.value = option.cityName
                _observerCoords.value = option.latitude to option.longitude
                updateAstronomyAsync(option.latitude, option.longitude)
            }
            fetchWeatherFor(
                option.latitude,
                option.longitude,
                weatherCityCacheKey(option),
                updatePrimary = moveToFirst || wasEmpty
            )
        }
    }

    fun removeSavedWeatherCity(option: WeatherCityOption) {
        scope.launch {
            val before = repo.settings.first().savedWeatherCities
            val wasFirst = before.firstOrNull()?.cityName == option.cityName
            repo.removeSavedWeatherCity(option)
            if (wasFirst) {
                refreshLocationAndWeather()
            }
        }
    }

    fun reorderWeatherCities(ordered: List<WeatherCityOption>) {
        scope.launch {
            repo.setSavedWeatherCitiesOrder(ordered)
            val newFirst = ordered.firstOrNull()
            if (newFirst == null) {
                refreshLocationAndWeather()
            } else {
                _isPreciseDeviceLocation.value = false
                _resolvedCityName.value = newFirst.cityName
                _observerCoords.value = newFirst.latitude to newFirst.longitude
                updateAstronomyAsync(newFirst.latitude, newFirst.longitude)
                val cachedSnap = _cityWeatherMap.value[weatherCityCacheKey(newFirst)]
                if (cachedSnap != null) {
                    _weather.value = cachedSnap
                }
                fetchWeatherFor(newFirst.latitude, newFirst.longitude, weatherCityCacheKey(newFirst))
            }
        }
    }

    fun refreshAllSavedCitiesWeather(cities: List<WeatherCityOption>? = null) {
        scope.launch {
            val targetCities = cities ?: repo.settings.first().savedWeatherCities
            coroutineScope {
                targetCities.map { city ->
                    async(Dispatchers.IO) {
                        val key = weatherCityCacheKey(city)
                        WeatherAndRssClient.fetchWeather(city.latitude, city.longitude).onSuccess { snap ->
                            _cityWeatherMap.value = _cityWeatherMap.value + (key to snap)
                        }
                    }
                }.awaitAll()
            }
        }
    }

    fun searchWeatherCities(query: String) {
        citySearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _citySearchResults.value = emptyList()
            _citySearching.value = false
            return
        }
        citySearchJob = scope.launch {
            delay(280L)
            _citySearching.value = true
            val localMatches = WEATHER_CITY_OPTIONS.filter { it.matchesCityQuery(trimmed) }
            val remote = WeatherAndRssClient.searchWeatherCities(trimmed).getOrDefault(emptyList())
            val merged = (localMatches + remote).distinctBy {
                "${it.cityName}_${String.format(Locale.US, "%.1f_%.1f", it.latitude, it.longitude)}"
            }
            _citySearchResults.value = merged
            _citySearching.value = false
        }
    }

    private fun fetchWeatherFor(
        lat: Double,
        lon: Double,
        cacheKey: String? = null,
        updatePrimary: Boolean = true
    ) {
        scope.launch {
            if (updatePrimary) {
                _weatherLoading.value = true
                _weatherError.value = null
            }
            WeatherAndRssClient.fetchWeather(lat, lon)
                .onSuccess { snap ->
                    if (cacheKey != null) {
                        _cityWeatherMap.value = _cityWeatherMap.value + (cacheKey to snap)
                    }
                    if (updatePrimary) {
                        _weather.value = snap
                        scope.launch(Dispatchers.IO) { repo.saveCachedWeather(snap) }
                    }
                }
                .onFailure {
                    if (updatePrimary) {
                        _weatherError.value = it.message ?: "天气加载失败"
                    }
                }
            if (updatePrimary) {
                _weatherLoading.value = false
            }
        }
    }

    fun triggerDashboardAutoSpeakIfEnabled(
        clockState: ClockTickState,
        alarms: List<AlarmEntity>,
        schedules: List<ScheduleEventEntity>,
        recurringTasks: List<RecurringTaskEntity>,
        fixedChimes: List<FixedChimeEntity>,
        intervalReminders: List<IntervalReminderEntity>,
        focusTimer: FocusTimerSnapshot,
        rssArticles: List<RssArticleItem>
    ) {
        if (autoBriefingSpokenOnce) return
        scope.launch {
            val s = repo.settings.first()
            if (!s.dashboardAutoSpeak || s.appMuted || com.example.audio.AppMuteState.isMuted) return@launch
            autoBriefingSpokenOnce = true
            delay(800L)
            speakDashboardBriefing(
                clockState, alarms, schedules, recurringTasks,
                fixedChimes, intervalReminders, focusTimer, rssArticles
            )
        }
    }

    fun stopDashboardBriefing() {
        briefingJob?.cancel()
        briefingJob = null
        voicePlayer.stopSpeaking()
    }

    fun toggleDashboardBriefing(
        c: ClockTickState,
        alarms: List<AlarmEntity>,
        schedules: List<ScheduleEventEntity>,
        recurringTasks: List<RecurringTaskEntity>,
        fixedChimes: List<FixedChimeEntity>,
        intervalReminders: List<IntervalReminderEntity>,
        focusSnap: FocusTimerSnapshot,
        rssArticles: List<RssArticleItem>
    ) {
        if (voicePlayer.isSpeaking.value || briefingJob?.isActive == true) {
            stopDashboardBriefing()
        } else {
            speakDashboardBriefing(
                c, alarms, schedules, recurringTasks,
                fixedChimes, intervalReminders, focusSnap, rssArticles
            )
        }
    }

    fun speakDashboardBriefing(
        c: ClockTickState,
        alarms: List<AlarmEntity>,
        schedules: List<ScheduleEventEntity>,
        recurringTasks: List<RecurringTaskEntity>,
        fixedChimes: List<FixedChimeEntity>,
        intervalReminders: List<IntervalReminderEntity>,
        focusSnap: FocusTimerSnapshot,
        rssArticles: List<RssArticleItem>
    ) {
        briefingJob?.cancel()
        briefingJob = scope.launch {
            val s = repo.settings.first()
            if (s.appMuted || com.example.audio.AppMuteState.isMuted) return@launch
            val modules = s.briefingModules
            if (modules.isEmpty()) return@launch

            val w = _weather.value
            val segments = mutableListOf<String>()

            if ("TIME" in modules) {
                segments.add("现在时间${c.hour}点${c.minute}分，农历${c.todayLunar.lunarMonthText}${c.todayLunar.lunarDayText}")
            }

            if ("WEATHER" in modules && w != null) {
                val cityLabel = s.weatherCityName.ifBlank { _resolvedCityName.value.ifBlank { "当地" } }
                segments.add("${cityLabel}今日${w.dailySummary}，气温${w.tempMinC.toInt()}到${w.tempMaxC.toInt()}度")
            }

            if ("OVERVIEW" in modules) {
                val now = System.currentTimeMillis()
                val horizon = now + 24 * 3600_000L

                val nearbyFestParts = mutableListOf<String>()
                if (c.nextFestival != null && c.nextFestival.second <= 7) {
                    val d = c.nextFestival.second
                    val whenStr = if (d == 0) "今天" else "${d}天后"
                    nearbyFestParts.add("${whenStr}是${c.nextFestival.first}")
                }
                if (c.nextSolarTerm.second <= 7) {
                    val d = c.nextSolarTerm.second
                    val whenStr = if (d == 0) "今天" else "${d}天后"
                    nearbyFestParts.add("${whenStr}是节气${c.nextSolarTerm.first}")
                }

                val upcomingSchedules = schedules
                    .filter { it.isEnabled }
                    .mapNotNull { ev ->
                        val nextMs = AlarmScheduler.computeScheduleEventTriggerMillis(ev)
                        if (nextMs in now..horizon) ev to nextMs else null
                    }
                    .sortedBy { it.second }
                    .take(4)

                val scheduleStrs = mutableListOf<String>()
                scheduleStrs.addAll(nearbyFestParts)
                val todayCal = Calendar.getInstance()
                val todayDayOfYear = todayCal.get(Calendar.DAY_OF_YEAR)
                upcomingSchedules.forEach { (ev, nextMs) ->
                    val cal = Calendar.getInstance().apply { timeInMillis = nextMs }
                    val dayPrefix = if (cal.get(Calendar.DAY_OF_YEAR) == todayDayOfYear) "今天" else "明天"
                    val h = cal.get(Calendar.HOUR_OF_DAY)
                    val m = cal.get(Calendar.MINUTE)
                    val evLabel = ev.title.ifBlank { "日程提醒" }
                    scheduleStrs.add("${dayPrefix}${h}点${m}分${evLabel}")
                }
                if (scheduleStrs.isNotEmpty()) {
                    segments.add("临近日程：${scheduleStrs.joinToString("，")}")
                }

                val nextAlarm = alarms
                    .filter { it.isEnabled }
                    .mapNotNull { alarm ->
                        val ms = AlarmScheduler.computeNextAlarmTriggerMillis(alarm.hour, alarm.minute, alarm.repeatDaysMask)
                        if (ms in now..horizon) alarm to ms else null
                    }
                    .minByOrNull { it.second }
                if (nextAlarm != null) {
                    val title = nextAlarm.first.label.ifBlank { "闹钟" }
                    segments.add("下一个闹钟为${nextAlarm.first.hour}点${nextAlarm.first.minute}分${title}")
                }

                val activePlans = recurringTasks.filter { it.isActive }
                if (activePlans.isNotEmpty()) {
                    val runningPlan = if (focusSnap.activePlanIsRunning) {
                        activePlans.firstOrNull { focusSnap.activePlanId == it.id }
                    } else null
                    if (runningPlan != null) {
                        val remMin = (focusSnap.activePlanRemainingSeconds / 60).coerceAtLeast(1)
                        val planTitle = runningPlan.title.ifBlank { "周期计划" }
                        segments.add("${planTitle}正在执行中，剩余约${remMin}分钟")
                    } else {
                        val firstPlan = activePlans.first()
                        val planTitle = firstPlan.title.ifBlank { "周期计划" }
                        segments.add("${planTitle}将在${firstPlan.startHour}点${firstPlan.startMinute}分开始")
                    }
                }

                if (focusSnap.isRunning) {
                    val mins = (focusSnap.remainingSeconds / 60).coerceAtLeast(1)
                    val focusTag = focusSnap.tag.ifBlank { "专注" }
                    segments.add("${focusTag}正在${focusSnap.phase.label}，剩余约${mins}分钟")
                }

                val enabledChimes = fixedChimes.count { it.isEnabled }
                val enabledIntervals = intervalReminders.count { it.isEnabled }
                if (enabledChimes > 0 || enabledIntervals > 0) {
                    val parts = mutableListOf<String>()
                    if (enabledChimes > 0) parts.add("定点报时${enabledChimes}项")
                    if (enabledIntervals > 0) parts.add("间隔提醒${enabledIntervals}项")
                    segments.add("当前开启了${parts.joinToString("和")}")
                }
            }

            if ("RSS" in modules && rssArticles.isNotEmpty()) {
                val cleanedTitles = rssArticles.take(12).mapNotNull { article ->
                    sanitizeRssTitleForSpeech(article.title).takeIf { it.isNotEmpty() }
                }
                if (cleanedTitles.isNotEmpty()) {
                    segments.add("接下来为您播报订阅标题")
                    segments.addAll(cleanedTitles)
                }
            }

            if (segments.isNotEmpty()) {
                voicePlayer.speakSegmentsWithPause(segments, pauseMs = 520L)
            }
        }
    }

    private fun sanitizeRssTitleForSpeech(rawTitle: String): String {
        return rawTitle
            .replace(Regex("""\[([^\]]+)]\((https?://[^)]+)\)"""), "$1")
            .replace(Regex("""https?://\S+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""www\.\S+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b[a-zA-Z0-9.-]+\.(?:com|cn|org|net|io|co|gov|edu|info|me|tv|fm)\b(?:/\S*)?""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[【\[(]?\s*(?:原文链接|链接|来源|网址|URL)[:：]?\s*[】\])]?"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('-', '|', '/', ':', '：', '·')
            .trim()
    }
}
