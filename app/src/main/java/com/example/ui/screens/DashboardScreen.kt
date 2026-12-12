package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AlarmEntity
import com.example.data.FixedChimeEntity
import com.example.data.IntervalReminderEntity
import com.example.data.RecurringTaskEntity
import com.example.data.RssFeedEntity
import com.example.data.ScheduleEventEntity
import com.example.data.WorldCityEntity
import com.example.lunar.SkyAstronomySnapshot
import com.example.network.RssArticleItem
import com.example.network.TopRssSuggestion
import com.example.network.WeatherSnapshot
import com.example.service.FocusTimerSnapshot
import com.example.ui.ClockTickState
import com.example.ui.CountdownState
import com.example.ui.FocusAnalyticsSummary
import com.example.ui.MetronomeState
import com.example.ui.StopwatchState
import com.example.ui.WeatherCityOption
import com.example.ui.components.CelestialSkyDialog
import com.example.ui.theme.TabularNumeralStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DashboardScreen(
    clockState: ClockTickState,
    astronomy: SkyAstronomySnapshot,
    locationGranted: Boolean,
    isPreciseDeviceLocation: Boolean,
    selectedCityName: String,
    resolvedCityName: String,
    savedWeatherCities: List<WeatherCityOption>,
    citySearchResults: List<WeatherCityOption>,
    citySearching: Boolean,
    weather: WeatherSnapshot?,
    weatherLoading: Boolean,
    weatherError: String?,
    alarms: List<AlarmEntity>,
    schedules: List<ScheduleEventEntity>,
    worldCities: List<WorldCityEntity>,
    recurringTasks: List<RecurringTaskEntity>,
    fixedChimes: List<FixedChimeEntity>,
    intervalReminders: List<IntervalReminderEntity>,
    focusTimer: FocusTimerSnapshot,
    focusAnalytics: FocusAnalyticsSummary,
    stopwatchState: StopwatchState,
    countdownState: CountdownState,
    metronomeState: MetronomeState,
    rssFeeds: List<RssFeedEntity>,
    topRssList: List<TopRssSuggestion>,
    invalidRssUrls: Set<String>,
    verifiedRssUrls: Set<String>,
    filteringRssLibrary: String?,
    rssArticles: List<RssArticleItem>,
    rssLoading: Boolean,
    rssError: String?,
    rssImportStatus: String?,
    onRequestLocation: () -> Unit,
    onResetSkyToWeatherCity: () -> Unit,
    onLocateSkyDevice: () -> Unit,
    onRefreshWeather: () -> Unit,
    onAddCurrentLocationWeatherCity: () -> Unit,
    onSelectWeatherCity: (WeatherCityOption?) -> Unit,
    onSearchWeatherCities: (String) -> Unit,
    onAddSavedWeatherCity: (WeatherCityOption, Boolean) -> Unit,
    onRemoveSavedWeatherCity: (WeatherCityOption) -> Unit,
    onLoadTopRss: (Boolean) -> Unit,
    onFilterInvalidRss: (String) -> Unit,
    onSubscribeRss: (String, String, String) -> Unit,
    onImportRssLibrary: (String, String) -> Unit,
    onClearRssImportStatus: () -> Unit,
    onReorderRssFeeds: (List<RssFeedEntity>) -> Unit,
    onDeleteRssLibrary: (String) -> Unit,
    onDeleteRssFeed: (RssFeedEntity) -> Unit,
    onRefreshRssArticles: () -> Unit,
    onOpenNewAlarm: () -> Unit,
    onNavigateTab: (String) -> Unit,
    onDashboardMount: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSkyDialog by remember { mutableStateOf(false) }
    var showRssDialog by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }
    var showWeatherDetails by remember { mutableStateOf(false) }

    val activeCityOption = savedWeatherCities.firstOrNull()
    val effectiveCityName = activeCityOption?.cityName?.takeIf { it.isNotBlank() }
        ?: selectedCityName.takeIf { it.isNotBlank() && it != "自动定位" }
        ?: resolvedCityName.takeIf { it.isNotBlank() && it != "自动定位" }
        ?: "北京"

    LaunchedEffect(Unit) {
        onDashboardMount()
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                DashboardClockAndZodiacSection(clockState = clockState)
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) }

            item {
                DashboardWeatherAndAstroSection(
                    displayCityName = effectiveCityName,
                    savedCities = savedWeatherCities,
                    weather = weather,
                    loading = weatherLoading,
                    error = weatherError,
                    astronomy = astronomy,
                    onSelectSavedCity = onSelectWeatherCity,
                    onOpenCityPicker = { showCityPicker = true },
                    onOpenDetails = { showWeatherDetails = true },
                    onOpenSky = {
                        onResetSkyToWeatherCity()
                        showSkyDialog = true
                    },
                    onRefresh = onRefreshWeather
                )
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) }

            item {
                DashboardSummaryOverviewSection(
                    clockState = clockState,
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
                    onNavigateTab = onNavigateTab
                )
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) }

            item {
                DashboardRssSection(
                    feeds = rssFeeds,
                    invalidUrls = invalidRssUrls,
                    articles = rssArticles,
                    loading = rssLoading,
                    error = rssError,
                    onOpenAddRss = {
                        onLoadTopRss(false)
                        showRssDialog = true
                    },
                    onRefresh = onRefreshRssArticles,
                    onReorderFeeds = onReorderRssFeeds,
                    onDeleteFeed = onDeleteRssFeed
                )
            }
        }

        FloatingActionButton(
            onClick = onOpenNewAlarm,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("dashboard_add_alarm_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = "添加闹钟")
        }
    }

    if (showSkyDialog) {
        CelestialSkyDialog(
            astronomy = astronomy,
            cityName = if (isPreciseDeviceLocation) "我" else effectiveCityName,
            isPreciseDeviceLocation = isPreciseDeviceLocation,
            onLocateDevice = onLocateSkyDevice,
            onDismiss = { showSkyDialog = false }
        )
    }

    if (showCityPicker) {
        AddWeatherCityFullScreen(
            locationGranted = locationGranted,
            savedCities = savedWeatherCities,
            searchResults = citySearchResults,
            searching = citySearching,
            onSearchQueryChanged = onSearchWeatherCities,
            onRequestLocation = onRequestLocation,
            onAddCurrentLocation = onAddCurrentLocationWeatherCity,
            onAddCity = onAddSavedWeatherCity,
            onRemoveSavedCity = onRemoveSavedWeatherCity,
            onDismiss = { showCityPicker = false }
        )
    }

    if (showWeatherDetails) {
        WeatherDetailsDialog(
            cityName = effectiveCityName,
            weather = weather,
            onDismiss = { showWeatherDetails = false }
        )
    }

    if (showRssDialog) {
        RssSubscribeDialog(
            topRssList = topRssList,
            invalidUrls = invalidRssUrls,
            verifiedUrls = verifiedRssUrls,
            filteringLibrary = filteringRssLibrary,
            subscribedUrls = remember(rssFeeds) { rssFeeds.map { it.url.trim().lowercase(Locale.US) }.toSet() },
            loading = rssLoading,
            importStatus = rssImportStatus,
            onClearImportStatus = onClearRssImportStatus,
            onFilterInvalidSources = onFilterInvalidRss,
            onDeleteLibrary = onDeleteRssLibrary,
            onSubscribe = { title, url, cat ->
                onSubscribeRss(title, url, cat)
            },
            onImportLibrary = onImportRssLibrary,
            onDismiss = { showRssDialog = false }
        )
    }
}

@Composable
private fun DashboardClockAndZodiacSection(
    clockState: ClockTickState
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val tickColor = MaterialTheme.colorScheme.outline
    val handMainColor = MaterialTheme.colorScheme.onBackground

    var showAnalogDial by remember { mutableStateOf(false) }

    val formattedTime = buildAnnotatedString {
        append(String.format(Locale.US, "%02d:%02d:", clockState.hour, clockState.minute))
        withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold)) {
            append(String.format(Locale.US, "%02d", clockState.second))
        }
    }

    val lunarInfo = clockState.todayLunar
    val weekdayText = lunarInfo.dayOfWeekText
    val weekdayStyled = buildAnnotatedString {
        if (weekdayText.length >= 2) {
            append(weekdayText.dropLast(1))
            withStyle(SpanStyle(color = tertiaryColor, fontWeight = FontWeight.Bold)) {
                append(weekdayText.takeLast(1))
            }
        } else {
            withStyle(SpanStyle(color = tertiaryColor, fontWeight = FontWeight.Bold)) {
                append(weekdayText)
            }
        }
    }
    val gregorianDateText = "${lunarInfo.gregorianYear}年${lunarInfo.gregorianMonth}月${lunarInfo.gregorianDay}日"
    val lunarDateText = "农历 ${lunarInfo.lunarMonthText}${lunarInfo.lunarDayText}"
    var leftStackHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .widthIn(min = 156.dp)
                .onSizeChanged { if (it.height > 0) leftStackHeightPx = it.height },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(primaryColor.copy(alpha = 0.10f))
                    .border(0.9.dp, primaryColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showAnalogDial = !showAnalogDial }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("dashboard_clock_toggle")
            ) {
                AnimatedContent(
                    targetState = showAnalogDial,
                    transitionSpec = {
                        (fadeIn() + scaleIn(initialScale = 0.92f)) togetherWith
                            (fadeOut() + scaleOut(targetScale = 0.92f))
                    },
                    label = "clock_dial_switch"
                ) { analog ->
                    if (!analog) {
                        Text(
                            text = formattedTime,
                            style = TabularNumeralStyle.copy(
                                fontSize = 32.sp,
                                lineHeight = 38.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val radius = size.minDimension / 2f - 4.dp.toPx()

                                drawCircle(
                                    color = tickColor.copy(alpha = 0.45f),
                                    radius = radius,
                                    center = center,
                                    style = Stroke(width = 2.dp.toPx())
                                )

                                for (i in 0 until 60) {
                                    val angleRad = (i * 6.0 - 90.0) * PI / 180.0
                                    val isHourMark = i % 5 == 0
                                    val innerR = radius - if (isHourMark) 7.5.dp.toPx() else 3.2.dp.toPx()
                                    drawLine(
                                        color = if (isHourMark) primaryColor else tickColor,
                                        start = Offset(
                                            center.x + (innerR * cos(angleRad)).toFloat(),
                                            center.y + (innerR * sin(angleRad)).toFloat()
                                        ),
                                        end = Offset(
                                            center.x + (radius * cos(angleRad)).toFloat(),
                                            center.y + (radius * sin(angleRad)).toFloat()
                                        ),
                                        strokeWidth = if (isHourMark) 1.7.dp.toPx() else 0.9.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }

                                val hourAngle = (((clockState.hour % 12) + clockState.minute / 60f) * 30f - 90f) * PI / 180.0
                                val minAngle = ((clockState.minute + clockState.second / 60f) * 6f - 90f) * PI / 180.0
                                val secAngle = ((clockState.second + clockState.millis / 1000f) * 6f - 90f) * PI / 180.0

                                drawLine(
                                    color = handMainColor,
                                    start = center,
                                    end = Offset(
                                        center.x + (radius * 0.52f * cos(hourAngle)).toFloat(),
                                        center.y + (radius * 0.52f * sin(hourAngle)).toFloat()
                                    ),
                                    strokeWidth = 2.8.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = handMainColor,
                                    start = center,
                                    end = Offset(
                                        center.x + (radius * 0.74f * cos(minAngle)).toFloat(),
                                        center.y + (radius * 0.74f * sin(minAngle)).toFloat()
                                    ),
                                    strokeWidth = 1.7.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = secondaryColor,
                                    start = center,
                                    end = Offset(
                                        center.x + (radius * 0.85f * cos(secAngle)).toFloat(),
                                        center.y + (radius * 0.85f * sin(secAngle)).toFloat()
                                    ),
                                    strokeWidth = 1.2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawCircle(color = tertiaryColor, radius = 2.8.dp.toPx(), center = center)
                            }
                        }
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tertiaryColor.copy(alpha = 0.11f))
                    .border(0.9.dp, tertiaryColor.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = weekdayStyled,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (leftStackHeightPx > 0) {
                        Modifier.heightIn(min = with(density) { leftStackHeightPx.toDp() })
                    } else {
                        Modifier
                    }
                )
                .clip(RoundedCornerShape(14.dp))
                .background(secondaryColor.copy(alpha = 0.11f))
                .border(0.9.dp, secondaryColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = gregorianDateText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = lunarDateText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
