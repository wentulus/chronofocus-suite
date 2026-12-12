package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.AppMuteState
import com.example.network.HourlyWeatherPoint
import com.example.network.RssArticleItem
import com.example.network.WeatherSnapshot
import com.example.ui.WeatherCityOption
import com.example.ui.hanziToPinyin
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.AppearanceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

import androidx.datastore.preferences.core.doublePreferencesKey

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chronos_settings")

val DEFAULT_FOCUS_TAGS = listOf("工作研发", "深度学习", "阅读写作", "冥想思考", "日常事务")

enum class BriefingModule(val id: String, val label: String) {
    TIME("TIME", "时间与农历"),
    WEATHER("WEATHER", "城市天气"),
    OVERVIEW("OVERVIEW", "日程与执行概览"),
    RSS("RSS", "RSS 订阅标题")
}

val DEFAULT_BRIEFING_MODULES = setOf("TIME", "WEATHER", "OVERVIEW", "RSS")

data class UserSettings(
    val appearanceMode: AppearanceMode = AppearanceMode.AUTO,
    val accentTheme: AccentTheme = AccentTheme.VERMILION,
    val ttsVoiceName: String = "",
    val dashboardAutoSpeak: Boolean = false,
    val briefingModules: Set<String> = DEFAULT_BRIEFING_MODULES,
    val weatherCityName: String = "",
    val weatherCityCountry: String = "",
    val weatherCityLat: Double? = null,
    val weatherCityLon: Double? = null,
    val savedWeatherCities: List<WeatherCityOption> = emptyList(),
    val mainTabsOrder: List<String> = DEFAULT_MAIN_TABS,
    val pomodoroFocusMinutes: Int = 25,
    val pomodoroShortBreakMinutes: Int = 5,
    val pomodoroLongBreakMinutes: Int = 15,
    val pomodoroCyclesBeforeLongBreak: Int = 4,
    val pomodoroSoundType: String = "CHIME",
    val pomodoroSoundUri: String? = null,
    val pomodoroSoundName: String? = null,
    val pomodoroAudioMode: String = "SOUND_ONLY",
    val pomodoroVibrate: Boolean = false,
    val pomodoroRepeatCount: Int = 1,
    val pomodoroSelfDisciplineMode: Boolean = false,
    val customFocusTags: List<String> = DEFAULT_FOCUS_TAGS,
    val metronomeSoundType: String = "WOODBLOCK",
    val metronomeSoundUri: String? = null,
    val metronomeSoundName: String? = null,
    val appMuted: Boolean = false
)

class ChronosRepository(
    private val db: ChronosDatabase,
    private val context: Context
) {
    private object Keys {
        val APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val TTS_VOICE_NAME = stringPreferencesKey("tts_voice_name")
        val DASHBOARD_AUTO_SPEAK = booleanPreferencesKey("dashboard_auto_speak")
        val BRIEFING_MODULES = stringSetPreferencesKey("briefing_modules")
        val WEATHER_CITY_NAME = stringPreferencesKey("weather_city_name")
        val WEATHER_CITY_COUNTRY = stringPreferencesKey("weather_city_country")
        val WEATHER_CITY_LAT = doublePreferencesKey("weather_city_lat")
        val WEATHER_CITY_LON = doublePreferencesKey("weather_city_lon")
        val SAVED_WEATHER_CITIES_JSON = stringPreferencesKey("saved_weather_cities_json")
        val MAIN_TABS_ORDER = stringPreferencesKey("main_tabs_order")
        val DEFAULTS_SEEDED_V3 = booleanPreferencesKey("defaults_seeded_v3")
        val FOCUS_TAGS_SEEDED_V1 = booleanPreferencesKey("focus_tags_seeded_v1")
        val FOCUS_TAGS_LIST = stringPreferencesKey("focus_tags_list")
        val POMODORO_FOCUS = intPreferencesKey("pomodoro_focus_minutes")
        val POMODORO_SHORT_BREAK = intPreferencesKey("pomodoro_short_break_minutes")
        val POMODORO_LONG_BREAK = intPreferencesKey("pomodoro_long_break_minutes")
        val POMODORO_CYCLES = intPreferencesKey("pomodoro_cycles")
        val POMODORO_SOUND = stringPreferencesKey("pomodoro_sound_type")
        val POMODORO_SOUND_URI = stringPreferencesKey("pomodoro_sound_uri")
        val POMODORO_SOUND_NAME = stringPreferencesKey("pomodoro_sound_name")
        val POMODORO_AUDIO_MODE = stringPreferencesKey("pomodoro_audio_mode")
        val POMODORO_VIBRATE = booleanPreferencesKey("pomodoro_vibrate")
        val POMODORO_REPEAT_COUNT = intPreferencesKey("pomodoro_repeat_count")
        val POMODORO_SELF_DISCIPLINE = booleanPreferencesKey("pomodoro_self_discipline")
        val CUSTOM_FOCUS_TAGS = stringSetPreferencesKey("custom_focus_tags")
        val WEATHER_CACHE_JSON = stringPreferencesKey("weather_cache_json")
        val RSS_CACHE_JSON = stringPreferencesKey("rss_cache_json")
        val RSS_FEED_ORDER_IDS = stringPreferencesKey("rss_feed_order_ids")
        val DELETED_RSS_LIBRARIES = stringSetPreferencesKey("deleted_rss_libraries")
        val IMPORTED_RSS_LIBRARIES_JSON = stringPreferencesKey("imported_rss_libraries_json")
        val VERIFIED_RSS_URLS = stringSetPreferencesKey("verified_rss_urls")
        val INVALID_RSS_URLS = stringSetPreferencesKey("invalid_rss_urls")
        val REMOVED_RSS_URLS = stringSetPreferencesKey("removed_rss_urls")
        val METRONOME_SOUND_TYPE = stringPreferencesKey("metronome_sound_type")
        val METRONOME_SOUND_URI = stringPreferencesKey("metronome_sound_uri")
        val METRONOME_SOUND_NAME = stringPreferencesKey("metronome_sound_name")
        val APP_MUTED = booleanPreferencesKey("app_muted")
    }

    val alarms: Flow<List<AlarmEntity>> = db.alarmDao().observeAlarms()
    val schedules: Flow<List<ScheduleEventEntity>> = db.scheduleEventDao().observeAllSchedules()
    val worldCities: Flow<List<WorldCityEntity>> = db.worldCityDao().observeCities()
    val recurringTasks: Flow<List<RecurringTaskEntity>> = db.recurringTaskDao().observeTasks()
    val fixedChimes: Flow<List<FixedChimeEntity>> = db.fixedChimeDao().observeFixedChimes()
    val intervalReminders: Flow<List<IntervalReminderEntity>> = db.intervalReminderDao().observeIntervalReminders()
    val planExecutions: Flow<List<PlanExecutionEntity>> = db.planExecutionDao().observeExecutions()
    val focusSessions: Flow<List<FocusSessionEntity>> = db.focusSessionDao().observeSessions()
    val rssFeeds: Flow<List<RssFeedEntity>> = combine(
        db.rssFeedDao().observeFeeds(),
        context.dataStore.data.map { prefs ->
            prefs[Keys.RSS_FEED_ORDER_IDS]
                ?.split(",")
                ?.mapNotNull { it.trim().toLongOrNull() }
                ?: emptyList()
        }
    ) { feeds, orderedIds ->
        if (orderedIds.isEmpty()) feeds
        else {
            val rankMap = orderedIds.withIndex().associate { (idx, id) -> id to idx }
            feeds.sortedWith(
                compareBy<RssFeedEntity> { rankMap[it.id] ?: -1 }
                    .thenByDescending { it.createdAt }
            )
        }
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val appMode = prefs[Keys.APPEARANCE_MODE]?.let {
            runCatching { AppearanceMode.valueOf(it) }.getOrNull()
        } ?: AppearanceMode.AUTO
        val accent = prefs[Keys.ACCENT_THEME]?.let {
            runCatching { AccentTheme.valueOf(it) }.getOrNull()
        } ?: AccentTheme.VERMILION

        val seededTags = prefs[Keys.FOCUS_TAGS_SEEDED_V1] == true
        val tagsList = if (seededTags) {
            prefs[Keys.FOCUS_TAGS_LIST]
                ?.split("\n")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList()
        } else {
            val legacySaved = prefs[Keys.CUSTOM_FOCUS_TAGS] ?: emptySet()
            (DEFAULT_FOCUS_TAGS + legacySaved).distinct()
        }

        val rawTabs = prefs[Keys.MAIN_TABS_ORDER]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: DEFAULT_MAIN_TABS
        val sanitizedTabs = ChronosNavItem.sanitizeMainTabs(rawTabs)

        val validBriefingIds = BriefingModule.entries.map { it.id }.toSet()
        val rawBriefing = prefs[Keys.BRIEFING_MODULES]
        val briefingSet = if (rawBriefing == null) {
            DEFAULT_BRIEFING_MODULES
        } else {
            val mapped = rawBriefing.map { id ->
                when (id) {
                    "FESTIVAL", "SCHEDULE", "ALARM", "PLAN", "POMODORO" -> "OVERVIEW"
                    else -> id
                }
            }.filter { it in validBriefingIds }.toSet()
            mapped
        }

        val weatherCityName = prefs[Keys.WEATHER_CITY_NAME] ?: ""
        val weatherCityCountry = prefs[Keys.WEATHER_CITY_COUNTRY] ?: ""
        val weatherCityLat = prefs[Keys.WEATHER_CITY_LAT]
        val weatherCityLon = prefs[Keys.WEATHER_CITY_LON]
        val rawSavedCities = parseSavedWeatherCities(prefs[Keys.SAVED_WEATHER_CITIES_JSON])
        val savedCities = normalizeSavedCities(
            list = rawSavedCities,
            activeName = weatherCityName,
            activeCountry = weatherCityCountry,
            activeLat = weatherCityLat,
            activeLon = weatherCityLon
        )

        UserSettings(
            appearanceMode = appMode,
            accentTheme = accent,
            ttsVoiceName = prefs[Keys.TTS_VOICE_NAME] ?: "",
            dashboardAutoSpeak = prefs[Keys.DASHBOARD_AUTO_SPEAK] ?: false,
            briefingModules = briefingSet,
            weatherCityName = weatherCityName,
            weatherCityCountry = weatherCityCountry,
            weatherCityLat = weatherCityLat,
            weatherCityLon = weatherCityLon,
            savedWeatherCities = savedCities,
            mainTabsOrder = sanitizedTabs,
            pomodoroFocusMinutes = prefs[Keys.POMODORO_FOCUS] ?: 25,
            pomodoroShortBreakMinutes = prefs[Keys.POMODORO_SHORT_BREAK] ?: 5,
            pomodoroLongBreakMinutes = prefs[Keys.POMODORO_LONG_BREAK] ?: 15,
            pomodoroCyclesBeforeLongBreak = prefs[Keys.POMODORO_CYCLES] ?: 4,
            pomodoroSoundType = prefs[Keys.POMODORO_SOUND] ?: "CHIME",
            pomodoroSoundUri = prefs[Keys.POMODORO_SOUND_URI]?.takeIf { it.isNotBlank() },
            pomodoroSoundName = prefs[Keys.POMODORO_SOUND_NAME]?.takeIf { it.isNotBlank() },
            pomodoroAudioMode = prefs[Keys.POMODORO_AUDIO_MODE] ?: "SOUND_ONLY",
            pomodoroVibrate = prefs[Keys.POMODORO_VIBRATE] ?: false,
            pomodoroRepeatCount = prefs[Keys.POMODORO_REPEAT_COUNT] ?: 1,
            pomodoroSelfDisciplineMode = prefs[Keys.POMODORO_SELF_DISCIPLINE] ?: false,
            customFocusTags = tagsList,
            metronomeSoundType = prefs[Keys.METRONOME_SOUND_TYPE] ?: "WOODBLOCK",
            metronomeSoundUri = prefs[Keys.METRONOME_SOUND_URI]?.takeIf { it.isNotBlank() },
            metronomeSoundName = prefs[Keys.METRONOME_SOUND_NAME]?.takeIf { it.isNotBlank() },
            appMuted = prefs[Keys.APP_MUTED] ?: false
        )
    }

    suspend fun ensureDefaultsSeeded() {
        val prefs = context.dataStore.data.first()
        if (prefs[Keys.FOCUS_TAGS_SEEDED_V1] != true) {
            val legacySaved = prefs[Keys.CUSTOM_FOCUS_TAGS] ?: emptySet()
            val initial = (DEFAULT_FOCUS_TAGS + legacySaved).distinct()
            context.dataStore.edit {
                it[Keys.FOCUS_TAGS_LIST] = initial.joinToString("\n")
                it[Keys.FOCUS_TAGS_SEEDED_V1] = true
            }
        }
        if (prefs[Keys.DEFAULTS_SEEDED_V3] == true) return
        if (db.fixedChimeDao().observeFixedChimes().first().isEmpty()) {
            db.fixedChimeDao().insertFixedChime(
                FixedChimeEntity(
                    title = "",
                    minuteOfHour = 0,
                    startHour = 0,
                    endHour = 23,
                    repeatDaysMask = 127,
                    repeatMode = "DAILY",
                    soundType = "CHIME",
                    audioMode = "SOUND_ONLY",
                    vibrate = false,
                    repeatCount = 1,
                    isEnabled = false
                )
            )
        }
        if (db.intervalReminderDao().observeIntervalReminders().first().isEmpty()) {
            db.intervalReminderDao().insertIntervalReminder(
                IntervalReminderEntity(
                    title = "",
                    intervalMinutes = 30,
                    maxOccurrences = 0,
                    completedOccurrences = 0,
                    repeatDaysMask = 127,
                    repeatMode = "DAILY",
                    soundType = "CHIME",
                    audioMode = "SOUND_ONLY",
                    vibrate = false,
                    repeatCount = 1,
                    isEnabled = false,
                    nextTriggerAtMillis = 0L
                )
            )
        }
        context.dataStore.edit { it[Keys.DEFAULTS_SEEDED_V3] = true }
    }

    suspend fun setAppearanceMode(mode: AppearanceMode) {
        context.dataStore.edit { it[Keys.APPEARANCE_MODE] = mode.name }
    }

    suspend fun setAccentTheme(theme: AccentTheme) {
        context.dataStore.edit { it[Keys.ACCENT_THEME] = theme.name }
    }

    suspend fun setTtsVoiceName(voiceName: String) {
        context.dataStore.edit { it[Keys.TTS_VOICE_NAME] = voiceName }
    }

    suspend fun setDashboardAutoSpeak(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DASHBOARD_AUTO_SPEAK] = enabled }
    }

    suspend fun setAppMuted(muted: Boolean) {
        AppMuteState.isMuted = muted
        context.dataStore.edit { it[Keys.APP_MUTED] = muted }
    }

    suspend fun setBriefingModuleEnabled(moduleId: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val validIds = BriefingModule.entries.map { it.id }.toSet()
            val raw = prefs[Keys.BRIEFING_MODULES] ?: DEFAULT_BRIEFING_MODULES
            val current = raw.map { id ->
                when (id) {
                    "FESTIVAL", "SCHEDULE", "ALARM", "PLAN", "POMODORO" -> "OVERVIEW"
                    else -> id
                }
            }.filter { it in validIds }.toMutableSet()
            if (enabled) current.add(moduleId) else current.remove(moduleId)
            prefs[Keys.BRIEFING_MODULES] = current
        }
    }

    suspend fun setWeatherCity(cityName: String, countryName: String, lat: Double?, lon: Double?) {
        context.dataStore.edit { prefs ->
            if (cityName.isBlank() || lat == null || lon == null) {
                prefs.remove(Keys.WEATHER_CITY_NAME)
                prefs.remove(Keys.WEATHER_CITY_COUNTRY)
                prefs.remove(Keys.WEATHER_CITY_LAT)
                prefs.remove(Keys.WEATHER_CITY_LON)
            } else {
                prefs[Keys.WEATHER_CITY_NAME] = cityName
                prefs[Keys.WEATHER_CITY_COUNTRY] = countryName
                prefs[Keys.WEATHER_CITY_LAT] = lat
                prefs[Keys.WEATHER_CITY_LON] = lon
            }
        }
    }

    suspend fun setSavedWeatherCitiesOrder(ordered: List<WeatherCityOption>) {
        context.dataStore.edit { prefs ->
            val deduped = ordered
                .filter { it.cityName.isNotBlank() && it.cityName != "自动定位" }
                .distinctBy { cityUniqueKey(it) }
            prefs[Keys.SAVED_WEATHER_CITIES_JSON] = encodeSavedWeatherCities(deduped)
            val first = deduped.firstOrNull()
            if (first == null) {
                prefs.remove(Keys.WEATHER_CITY_NAME)
                prefs.remove(Keys.WEATHER_CITY_COUNTRY)
                prefs.remove(Keys.WEATHER_CITY_LAT)
                prefs.remove(Keys.WEATHER_CITY_LON)
            } else {
                prefs[Keys.WEATHER_CITY_NAME] = first.cityName
                prefs[Keys.WEATHER_CITY_COUNTRY] = first.countryName
                prefs[Keys.WEATHER_CITY_LAT] = first.latitude
                prefs[Keys.WEATHER_CITY_LON] = first.longitude
            }
        }
    }

    suspend fun addSavedWeatherCity(city: WeatherCityOption, moveToFirst: Boolean = false) {
        if (city.cityName.isBlank() || city.cityName == "自动定位") return
        val normalizedCity = if (city.pinyin.isBlank()) city.copy(pinyin = hanziToPinyin(city.cityName)) else city
        context.dataStore.edit { prefs ->
            val current = normalizeSavedCities(
                parseSavedWeatherCities(prefs[Keys.SAVED_WEATHER_CITIES_JSON]),
                prefs[Keys.WEATHER_CITY_NAME] ?: "",
                prefs[Keys.WEATHER_CITY_COUNTRY] ?: "",
                prefs[Keys.WEATHER_CITY_LAT],
                prefs[Keys.WEATHER_CITY_LON]
            ).toMutableList()
            val shouldBeFirst = moveToFirst || current.isEmpty()
            val existingIdx = current.indexOfFirst { isSameCityCoord(it, normalizedCity) }
            if (existingIdx >= 0) {
                val merged = current[existingIdx].let {
                    normalizedCity.copy(isLocatedCity = normalizedCity.isLocatedCity || it.isLocatedCity)
                }
                current.removeAt(existingIdx)
                if (shouldBeFirst) current.add(0, merged) else current.add(existingIdx.coerceAtMost(current.size), merged)
            } else {
                if (shouldBeFirst) current.add(0, normalizedCity) else current.add(normalizedCity)
            }
            prefs[Keys.SAVED_WEATHER_CITIES_JSON] = encodeSavedWeatherCities(current)
            val first = current.firstOrNull()
            if (first != null && shouldBeFirst) {
                prefs[Keys.WEATHER_CITY_NAME] = first.cityName
                prefs[Keys.WEATHER_CITY_COUNTRY] = first.countryName
                prefs[Keys.WEATHER_CITY_LAT] = first.latitude
                prefs[Keys.WEATHER_CITY_LON] = first.longitude
            }
        }
    }

    suspend fun upsertLocatedWeatherCity(city: WeatherCityOption, moveToFirstIfEmpty: Boolean = true) {
        if (city.cityName.isBlank() || city.cityName == "自动定位") return
        val located = city.copy(
            pinyin = city.pinyin.ifBlank { hanziToPinyin(city.cityName) },
            isLocatedCity = true
        )
        context.dataStore.edit { prefs ->
            val current = normalizeSavedCities(
                parseSavedWeatherCities(prefs[Keys.SAVED_WEATHER_CITIES_JSON]),
                prefs[Keys.WEATHER_CITY_NAME] ?: "",
                prefs[Keys.WEATHER_CITY_COUNTRY] ?: "",
                prefs[Keys.WEATHER_CITY_LAT],
                prefs[Keys.WEATHER_CITY_LON]
            ).map { it.copy(isLocatedCity = false) }.toMutableList()
            val shouldMakeFirst = moveToFirstIfEmpty && current.isEmpty()
            val existingIdx = current.indexOfFirst { isSameCityCoord(it, located) }
            if (existingIdx >= 0) {
                current[existingIdx] = located
                if (shouldMakeFirst && existingIdx > 0) {
                    val item = current.removeAt(existingIdx)
                    current.add(0, item)
                }
            } else {
                if (shouldMakeFirst) current.add(0, located) else current.add(located)
            }
            prefs[Keys.SAVED_WEATHER_CITIES_JSON] = encodeSavedWeatherCities(current)
            val active = if (shouldMakeFirst) current.firstOrNull() else null
            if (active != null) {
                prefs[Keys.WEATHER_CITY_NAME] = active.cityName
                prefs[Keys.WEATHER_CITY_COUNTRY] = active.countryName
                prefs[Keys.WEATHER_CITY_LAT] = active.latitude
                prefs[Keys.WEATHER_CITY_LON] = active.longitude
            }
        }
    }

    suspend fun promoteWeatherCityToFirst(city: WeatherCityOption?) {
        if (city == null || city.cityName.isBlank() || city.cityName == "自动定位") return
        context.dataStore.edit { prefs ->
            val current = normalizeSavedCities(
                parseSavedWeatherCities(prefs[Keys.SAVED_WEATHER_CITIES_JSON]),
                prefs[Keys.WEATHER_CITY_NAME] ?: "",
                prefs[Keys.WEATHER_CITY_COUNTRY] ?: "",
                prefs[Keys.WEATHER_CITY_LAT],
                prefs[Keys.WEATHER_CITY_LON]
            ).toMutableList()
            val existing = current.firstOrNull { isSameCityCoord(it, city) }
            val resolvedCity = existing ?: city.copy(pinyin = city.pinyin.ifBlank { hanziToPinyin(city.cityName) })
            current.removeAll { isSameCityCoord(it, resolvedCity) }
            current.add(0, resolvedCity)
            prefs[Keys.WEATHER_CITY_NAME] = resolvedCity.cityName
            prefs[Keys.WEATHER_CITY_COUNTRY] = resolvedCity.countryName
            prefs[Keys.WEATHER_CITY_LAT] = resolvedCity.latitude
            prefs[Keys.WEATHER_CITY_LON] = resolvedCity.longitude
            prefs[Keys.SAVED_WEATHER_CITIES_JSON] = encodeSavedWeatherCities(current)
        }
    }

    suspend fun removeSavedWeatherCity(city: WeatherCityOption) {
        context.dataStore.edit { prefs ->
            val updated = normalizeSavedCities(
                parseSavedWeatherCities(prefs[Keys.SAVED_WEATHER_CITIES_JSON]),
                prefs[Keys.WEATHER_CITY_NAME] ?: "",
                prefs[Keys.WEATHER_CITY_COUNTRY] ?: "",
                prefs[Keys.WEATHER_CITY_LAT],
                prefs[Keys.WEATHER_CITY_LON]
            ).filterNot { isSameCityCoord(it, city) }
            prefs[Keys.SAVED_WEATHER_CITIES_JSON] = encodeSavedWeatherCities(updated)
            val first = updated.firstOrNull()
            if (first == null) {
                prefs.remove(Keys.WEATHER_CITY_NAME)
                prefs.remove(Keys.WEATHER_CITY_COUNTRY)
                prefs.remove(Keys.WEATHER_CITY_LAT)
                prefs.remove(Keys.WEATHER_CITY_LON)
            } else {
                prefs[Keys.WEATHER_CITY_NAME] = first.cityName
                prefs[Keys.WEATHER_CITY_COUNTRY] = first.countryName
                prefs[Keys.WEATHER_CITY_LAT] = first.latitude
                prefs[Keys.WEATHER_CITY_LON] = first.longitude
            }
        }
    }

    // Baseline timezone follows system default automatically.

    private fun isSameCityCoord(a: WeatherCityOption, b: WeatherCityOption): Boolean {
        return a.cityName == b.cityName &&
            kotlin.math.abs(a.latitude - b.latitude) < 0.02 &&
            kotlin.math.abs(a.longitude - b.longitude) < 0.02
    }

    private fun cityUniqueKey(city: WeatherCityOption): String {
        return "${city.cityName}_${String.format(java.util.Locale.US, "%.2f_%.2f", city.latitude, city.longitude)}"
    }

    private fun normalizeSavedCities(
        list: List<WeatherCityOption>,
        activeName: String,
        activeCountry: String,
        activeLat: Double?,
        activeLon: Double?
    ): List<WeatherCityOption> {
        val out = list.filter { it.cityName.isNotBlank() && it.cityName != "自动定位" }.toMutableList()
        if (activeName.isNotBlank() && activeName != "自动定位" && activeLat != null && activeLon != null) {
            val activeOpt = WeatherCityOption(
                cityName = activeName,
                countryName = activeCountry,
                latitude = activeLat,
                longitude = activeLon,
                pinyin = hanziToPinyin(activeName)
            )
            if (out.none { isSameCityCoord(it, activeOpt) }) {
                out.add(0, activeOpt)
            }
        }
        return out.distinctBy { cityUniqueKey(it) }
    }

    private fun parseSavedWeatherCities(raw: String?): List<WeatherCityOption> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val isAutoLegacy = obj.optBoolean("isAutoLocation", false)
                    val name = obj.optString("cityName")
                    if (isAutoLegacy || name.isBlank() || name == "自动定位") continue
                    val lat = obj.optDouble("latitude", Double.NaN)
                    val lon = obj.optDouble("longitude", Double.NaN)
                    if (lat.isNaN() || lon.isNaN()) continue
                    val storedPinyin = obj.optString("pinyin").ifBlank { hanziToPinyin(name) }
                    add(
                        WeatherCityOption(
                            cityName = name,
                            countryName = obj.optString("countryName"),
                            latitude = lat,
                            longitude = lon,
                            adminRegion = obj.optString("adminRegion"),
                            pinyin = storedPinyin,
                            isLocatedCity = obj.optBoolean("isLocatedCity", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSavedWeatherCities(list: List<WeatherCityOption>): String {
        val arr = JSONArray()
        list.forEach { city ->
            arr.put(
                JSONObject().apply {
                    put("cityName", city.cityName)
                    put("countryName", city.countryName)
                    put("latitude", city.latitude)
                    put("longitude", city.longitude)
                    put("adminRegion", city.adminRegion)
                    put("pinyin", city.pinyin)
                    put("isLocatedCity", city.isLocatedCity)
                }
            )
        }
        return arr.toString()
    }

    suspend fun setMainTabsOrder(tabs: List<String>) {
        val sanitized = ChronosNavItem.sanitizeMainTabs(tabs)
        context.dataStore.edit { it[Keys.MAIN_TABS_ORDER] = sanitized.joinToString(",") }
    }

    suspend fun addFocusTag(tag: String) {
        val clean = tag.trim()
        if (clean.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = if (prefs[Keys.FOCUS_TAGS_SEEDED_V1] == true) {
                prefs[Keys.FOCUS_TAGS_LIST]?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
            } else {
                DEFAULT_FOCUS_TAGS
            }
            val updated = (current + clean).distinct()
            prefs[Keys.FOCUS_TAGS_LIST] = updated.joinToString("\n")
            prefs[Keys.FOCUS_TAGS_SEEDED_V1] = true
        }
    }

    suspend fun removeCustomFocusTag(tag: String) {
        context.dataStore.edit { prefs ->
            val current = if (prefs[Keys.FOCUS_TAGS_SEEDED_V1] == true) {
                prefs[Keys.FOCUS_TAGS_LIST]?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
            } else {
                DEFAULT_FOCUS_TAGS
            }
            val updated = current.filterNot { it == tag }
            prefs[Keys.FOCUS_TAGS_LIST] = updated.joinToString("\n")
            prefs[Keys.FOCUS_TAGS_SEEDED_V1] = true
        }
    }

    suspend fun restoreDefaultFocusTags() {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.FOCUS_TAGS_LIST]?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
            val updated = (DEFAULT_FOCUS_TAGS + current).distinct()
            prefs[Keys.FOCUS_TAGS_LIST] = updated.joinToString("\n")
            prefs[Keys.FOCUS_TAGS_SEEDED_V1] = true
        }
    }

    suspend fun setPomodoroSelfDisciplineMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.POMODORO_SELF_DISCIPLINE] = enabled }
    }

    suspend fun updatePomodoroDefaults(
        focusMin: Int,
        shortBreakMin: Int,
        longBreakMin: Int,
        cycles: Int,
        soundType: String,
        soundUri: String? = null,
        soundName: String? = null,
        audioMode: String = "SOUND_ONLY",
        vibrate: Boolean = false,
        repeatCount: Int = 1
    ) {
        context.dataStore.edit {
            it[Keys.POMODORO_FOCUS] = focusMin.coerceIn(1, 120)
            it[Keys.POMODORO_SHORT_BREAK] = shortBreakMin.coerceIn(1, 60)
            it[Keys.POMODORO_LONG_BREAK] = longBreakMin.coerceIn(1, 90)
            it[Keys.POMODORO_CYCLES] = cycles.coerceIn(1, 12)
            it[Keys.POMODORO_SOUND] = soundType
            it[Keys.POMODORO_SOUND_URI] = soundUri ?: ""
            it[Keys.POMODORO_SOUND_NAME] = soundName ?: ""
            it[Keys.POMODORO_AUDIO_MODE] = audioMode
            it[Keys.POMODORO_VIBRATE] = vibrate
            it[Keys.POMODORO_REPEAT_COUNT] = repeatCount.coerceIn(0, 10)
        }
    }

    suspend fun resetPomodoroDefaults() {
        updatePomodoroDefaults(
            focusMin = 25,
            shortBreakMin = 5,
            longBreakMin = 15,
            cycles = 4,
            soundType = "CHIME",
            soundUri = null,
            soundName = null,
            audioMode = "SOUND_ONLY",
            vibrate = false,
            repeatCount = 1
        )
    }

    suspend fun setMetronomeSound(soundType: String, soundUri: String?, soundName: String?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.METRONOME_SOUND_TYPE] = soundType
            prefs[Keys.METRONOME_SOUND_URI] = soundUri ?: ""
            prefs[Keys.METRONOME_SOUND_NAME] = soundName ?: ""
        }
    }

    // Alarms
    suspend fun getEnabledAlarms(): List<AlarmEntity> = db.alarmDao().getEnabledAlarms()
    suspend fun getAlarmById(id: Long): AlarmEntity? = db.alarmDao().getAlarmById(id)
    suspend fun saveAlarm(alarm: AlarmEntity): Long = db.alarmDao().insertAlarm(alarm)
    suspend fun updateAlarm(alarm: AlarmEntity) = db.alarmDao().updateAlarm(alarm)
    suspend fun deleteAlarm(alarm: AlarmEntity) = db.alarmDao().deleteAlarm(alarm)

    // Schedules
    suspend fun getEnabledSchedules(): List<ScheduleEventEntity> = db.scheduleEventDao().getEnabledSchedules()
    suspend fun getScheduleById(id: Long): ScheduleEventEntity? = db.scheduleEventDao().getScheduleById(id)
    suspend fun saveSchedule(event: ScheduleEventEntity): Long = db.scheduleEventDao().insertSchedule(event)
    suspend fun updateSchedule(event: ScheduleEventEntity) = db.scheduleEventDao().updateSchedule(event)
    suspend fun deleteSchedule(event: ScheduleEventEntity) = db.scheduleEventDao().deleteSchedule(event)
    suspend fun importSchedulesDedup(imported: List<ScheduleEventEntity>): List<ScheduleEventEntity> {
        if (imported.isEmpty()) return emptyList()
        val existing = db.scheduleEventDao().observeAllSchedules().first()
        val existingKeys = existing.map {
            "${it.title}_${it.year}_${it.month}_${it.day}_${it.hour}_${it.minute}_${it.repeatMode}"
        }.toMutableSet()
        val saved = mutableListOf<ScheduleEventEntity>()
        imported.forEach { ev ->
            val key = "${ev.title}_${ev.year}_${ev.month}_${ev.day}_${ev.hour}_${ev.minute}_${ev.repeatMode}"
            if (existingKeys.add(key)) {
                val id = db.scheduleEventDao().insertSchedule(ev)
                saved.add(ev.copy(id = id))
            }
        }
        return saved
    }

    // World Cities
    suspend fun addWorldCity(city: WorldCityEntity): Long = db.worldCityDao().insertCity(city)
    suspend fun deleteWorldCity(city: WorldCityEntity) = db.worldCityDao().deleteCity(city)

    // Recurring Plans
    suspend fun getActiveTasks(): List<RecurringTaskEntity> = db.recurringTaskDao().getActiveTasks()
    suspend fun getTaskById(id: Long): RecurringTaskEntity? = db.recurringTaskDao().getTaskById(id)
    suspend fun saveTask(task: RecurringTaskEntity): Long = db.recurringTaskDao().insertTask(task)
    suspend fun updateTask(task: RecurringTaskEntity) = db.recurringTaskDao().updateTask(task)
    suspend fun deleteTask(task: RecurringTaskEntity) = db.recurringTaskDao().deleteTask(task)

    // Fixed Chimes (定点报时)
    suspend fun getEnabledFixedChimes(): List<FixedChimeEntity> = db.fixedChimeDao().getEnabledFixedChimes()
    suspend fun getFixedChimeById(id: Long): FixedChimeEntity? = db.fixedChimeDao().getFixedChimeById(id)
    suspend fun saveFixedChime(chime: FixedChimeEntity): Long = db.fixedChimeDao().insertFixedChime(chime)
    suspend fun updateFixedChime(chime: FixedChimeEntity) = db.fixedChimeDao().updateFixedChime(chime)
    suspend fun deleteFixedChime(chime: FixedChimeEntity) = db.fixedChimeDao().deleteFixedChime(chime)

    // Interval Reminders (间隔提醒)
    suspend fun getEnabledIntervalReminders(): List<IntervalReminderEntity> = db.intervalReminderDao().getEnabledIntervalReminders()
    suspend fun getIntervalReminderById(id: Long): IntervalReminderEntity? = db.intervalReminderDao().getIntervalReminderById(id)
    suspend fun saveIntervalReminder(reminder: IntervalReminderEntity): Long = db.intervalReminderDao().insertIntervalReminder(reminder)
    suspend fun updateIntervalReminder(reminder: IntervalReminderEntity) = db.intervalReminderDao().updateIntervalReminder(reminder)
    suspend fun deleteIntervalReminder(reminder: IntervalReminderEntity) = db.intervalReminderDao().deleteIntervalReminder(reminder)

    suspend fun recordPlanExecution(exec: PlanExecutionEntity): Long =
        db.planExecutionDao().insertExecution(exec)

    suspend fun clearPlanExecutions() = db.planExecutionDao().clearAll()

    // Focus Sessions
    suspend fun recordFocusSession(session: FocusSessionEntity): Long =
        db.focusSessionDao().insertSession(session)

    suspend fun clearFocusHistory() = db.focusSessionDao().clearAll()

    // RSS Feeds
    suspend fun addRssFeed(feed: RssFeedEntity): Long = db.rssFeedDao().insertFeed(feed)
    suspend fun addRssFeedsDedup(feeds: List<RssFeedEntity>): Int {
        if (feeds.isEmpty()) return 0
        val existingUrls = db.rssFeedDao().observeFeeds().first().map { it.url.trim().lowercase() }.toMutableSet()
        val toAdd = feeds.filter { existingUrls.add(it.url.trim().lowercase()) }
        if (toAdd.isEmpty()) return 0
        db.rssFeedDao().insertFeeds(toAdd)
        return toAdd.size
    }
    suspend fun deleteRssFeed(feed: RssFeedEntity) = db.rssFeedDao().deleteFeed(feed)

    suspend fun saveRssFeedsOrder(orderedIds: List<Long>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.RSS_FEED_ORDER_IDS] = orderedIds.joinToString(",")
        }
    }

    suspend fun getDeletedRssLibraries(): Set<String> {
        return context.dataStore.data.first()[Keys.DELETED_RSS_LIBRARIES] ?: emptySet()
    }

    suspend fun saveDeletedRssLibraries(groups: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DELETED_RSS_LIBRARIES] = groups
        }
    }

    suspend fun getImportedRssLibraries(): List<com.example.network.TopRssSuggestion> {
        val raw = context.dataStore.data.first()[Keys.IMPORTED_RSS_LIBRARIES_JSON] ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.isBlank()) continue
                    add(
                        com.example.network.TopRssSuggestion(
                            category = obj.optString("category", "导入源"),
                            title = obj.optString("title").ifBlank { url },
                            url = url,
                            libraryGroup = obj.optString("libraryGroup", "导入源库")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveImportedRssLibraries(items: List<com.example.network.TopRssSuggestion>) {
        val encoded = runCatching {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("category", item.category)
                        put("title", item.title)
                        put("url", item.url)
                        put("libraryGroup", item.libraryGroup)
                    }
                )
            }
            arr.toString()
        }.getOrNull() ?: return
        context.dataStore.edit { it[Keys.IMPORTED_RSS_LIBRARIES_JSON] = encoded }
    }

    suspend fun getVerifiedRssUrls(): Set<String> {
        return context.dataStore.data.first()[Keys.VERIFIED_RSS_URLS] ?: emptySet()
    }

    suspend fun saveVerifiedRssUrls(urls: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.VERIFIED_RSS_URLS] = urls
        }
    }

    suspend fun getInvalidRssUrls(): Set<String> {
        return context.dataStore.data.first()[Keys.INVALID_RSS_URLS] ?: emptySet()
    }

    suspend fun saveInvalidRssUrls(urls: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.INVALID_RSS_URLS] = urls
        }
    }

    suspend fun getRemovedRssUrls(): Set<String> {
        return context.dataStore.data.first()[Keys.REMOVED_RSS_URLS] ?: emptySet()
    }

    suspend fun saveRemovedRssUrls(urls: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMOVED_RSS_URLS] = urls
        }
    }

    // Weather & RSS Cache
    suspend fun getCachedWeather(): WeatherSnapshot? {
        val raw = context.dataStore.data.first()[Keys.WEATHER_CACHE_JSON] ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val pointsArr = obj.optJSONArray("hourlyPoints") ?: JSONArray()
            val points = buildList {
                for (i in 0 until pointsArr.length()) {
                    val p = pointsArr.optJSONObject(i) ?: continue
                    add(
                        HourlyWeatherPoint(
                            hourLabel = p.optString("hourLabel"),
                            tempC = p.optInt("tempC"),
                            description = p.optString("description")
                        )
                    )
                }
            }
            WeatherSnapshot(
                temperatureC = obj.getDouble("temperatureC"),
                tempMinC = obj.getDouble("tempMinC"),
                tempMaxC = obj.getDouble("tempMaxC"),
                humidityPercent = obj.getInt("humidityPercent"),
                pm25 = if (obj.has("pm25") && !obj.isNull("pm25")) obj.getDouble("pm25") else null,
                pm10 = if (obj.has("pm10") && !obj.isNull("pm10")) obj.getDouble("pm10") else null,
                weatherCode = obj.getInt("weatherCode"),
                description = obj.optString("description"),
                dailySummary = obj.optString("dailySummary"),
                hourlyPoints = points,
                sourceUrl = obj.optString("sourceUrl", "https://open-meteo.com/"),
                fetchedAtMillis = obj.optLong("fetchedAtMillis", System.currentTimeMillis())
            )
        }.getOrNull()
    }

    suspend fun saveCachedWeather(snapshot: WeatherSnapshot) {
        val encoded = runCatching {
            val arr = JSONArray()
            snapshot.hourlyPoints.forEach { p ->
                arr.put(
                    JSONObject().apply {
                        put("hourLabel", p.hourLabel)
                        put("tempC", p.tempC)
                        put("description", p.description)
                    }
                )
            }
            JSONObject().apply {
                put("temperatureC", snapshot.temperatureC)
                put("tempMinC", snapshot.tempMinC)
                put("tempMaxC", snapshot.tempMaxC)
                put("humidityPercent", snapshot.humidityPercent)
                if (snapshot.pm25 != null) put("pm25", snapshot.pm25)
                if (snapshot.pm10 != null) put("pm10", snapshot.pm10)
                put("weatherCode", snapshot.weatherCode)
                put("description", snapshot.description)
                put("dailySummary", snapshot.dailySummary)
                put("hourlyPoints", arr)
                put("sourceUrl", snapshot.sourceUrl)
                put("fetchedAtMillis", snapshot.fetchedAtMillis)
            }.toString()
        }.getOrNull() ?: return
        context.dataStore.edit { it[Keys.WEATHER_CACHE_JSON] = encoded }
    }

    suspend fun getCachedRssArticles(): List<RssArticleItem> {
        val raw = context.dataStore.data.first()[Keys.RSS_CACHE_JSON] ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title")
                    if (title.isBlank()) continue
                    add(
                        RssArticleItem(
                            title = title,
                            summary = obj.optString("summary"),
                            link = obj.optString("link"),
                            pubDate = obj.optString("pubDate"),
                            sourceTitle = obj.optString("sourceTitle"),
                            feedUrl = obj.optString("feedUrl")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveCachedRssArticles(articles: List<RssArticleItem>) {
        val encoded = runCatching {
            val arr = JSONArray()
            articles.take(60).forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("title", item.title)
                        put("summary", item.summary)
                        put("link", item.link)
                        put("pubDate", item.pubDate)
                        put("sourceTitle", item.sourceTitle)
                        put("feedUrl", item.feedUrl)
                    }
                )
            }
            arr.toString()
        }.getOrNull() ?: return
        context.dataStore.edit { it[Keys.RSS_CACHE_JSON] = encoded }
    }
}

