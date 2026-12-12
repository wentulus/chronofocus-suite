package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.lunar.SkyAstronomySnapshot
import com.example.network.WeatherSnapshot
import com.example.ui.WEATHER_CITY_OPTIONS
import com.example.ui.WeatherCityOption
import com.example.ui.resolvedPinyin
import com.example.ui.theme.AppIcons
import com.example.ui.theme.TabularNumeralStyle
import com.example.ui.weatherCityCacheKey
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun DashboardWeatherAndAstroSection(
    displayCityName: String,
    savedCities: List<WeatherCityOption>,
    weather: WeatherSnapshot?,
    loading: Boolean,
    error: String?,
    astronomy: SkyAstronomySnapshot,
    onSelectSavedCity: (WeatherCityOption?) -> Unit,
    onOpenCityPicker: () -> Unit,
    onOpenDetails: () -> Unit,
    onOpenSky: () -> Unit,
    onRefresh: () -> Unit
) {
    val safeCity = displayCityName.ifBlank { "北京" }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "天气",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onOpenCityPicker,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("manage_weather_cities_btn")
                ) {
                    Text("管理城市", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新天气", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f))
                .border(
                    width = 0.9.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (savedCities.isEmpty()) {
                    CitySwitchChip(
                        label = safeCity,
                        isLocated = true,
                        selected = true,
                        onClick = onRefresh
                    )
                } else {
                    savedCities.forEachIndexed { index, city ->
                        CitySwitchChip(
                            label = city.cityName.ifBlank { safeCity },
                            isLocated = city.isLocatedCity,
                            selected = index == 0,
                            onClick = { onSelectSavedCity(city) }
                        )
                    }
                }
            }

            if (weather != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricItemColumn(
                        icon = AppIcons.Filled.WbSunny,
                        label = weather.dailySummary,
                        value = "${weather.tempMinC.toInt()}~${weather.tempMaxC.toInt()}°C",
                        onClick = onOpenDetails,
                        modifier = Modifier.weight(1.15f)
                    )
                    MetricItemColumn(
                        icon = AppIcons.Filled.WaterDrop,
                        label = "相对湿度",
                        value = "${weather.humidityPercent}%",
                        onClick = onOpenDetails,
                        modifier = Modifier.weight(0.92f)
                    )
                    MetricItemColumn(
                        icon = AppIcons.Filled.Air,
                        label = "PM2.5",
                        value = weather.pm25?.let { String.format(Locale.US, "%.0f μg", it) } ?: "--",
                        onClick = onOpenDetails,
                        modifier = Modifier.weight(0.93f)
                    )
                }
            } else {
                Text(
                    text = error ?: "正在连接气象数据...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenSky() }
                    .testTag("open_3d_sky_astro")
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        AppIcons.Filled.WbSunny,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("日出 / 日落", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${astronomy.sunrise?.timeText ?: "--:--"} / ${astronomy.sunset?.timeText ?: "--:--"}",
                            style = TabularNumeralStyle.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        AppIcons.Filled.NightsStay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            "月出 / 月落 · ${astronomy.moonPhaseName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${astronomy.moonrise?.timeText ?: "--:--"} / ${astronomy.moonset?.timeText ?: "--:--"}",
                            style = TabularNumeralStyle.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CitySwitchChip(
    label: String,
    isLocated: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .border(
                width = if (selected) 1.dp else 0.7.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                shape = RoundedCornerShape(50)
            )
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLocated) {
                Icon(
                    Icons.Default.LocationOn,
                    contentDescription = "定位城市",
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MetricItemColumn(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
            .clickable { onClick() }
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddWeatherCityFullScreen(
    locationGranted: Boolean,
    savedCities: List<WeatherCityOption>,
    searchResults: List<WeatherCityOption>,
    searching: Boolean,
    onSearchQueryChanged: (String) -> Unit,
    onRequestLocation: () -> Unit,
    onAddCurrentLocation: () -> Unit,
    onAddCity: (WeatherCityOption, Boolean) -> Unit,
    onRemoveSavedCity: (WeatherCityOption) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    var query by remember { mutableStateOf("") }

    LaunchedEffect(query) {
        onSearchQueryChanged(query)
    }

    val displayCandidates = remember(query, searchResults) {
        if (query.isBlank()) WEATHER_CITY_OPTIONS else searchResults
    }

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
                    title = { Text("添加城市") },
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
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.2.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text(
                                text = "输入城市名或拼音搜索 (如 杭州 / Hangzhou)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
                            )
                        },
                        trailingIcon = {
                            if (searching) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "清除搜索")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("weather_city_search_input")
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (!locationGranted) {
                            onRequestLocation()
                        } else {
                            onAddCurrentLocation()
                        }
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_city_by_location_btn")
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("根据定位添加")
                }

                if (savedCities.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "已添加城市（在看板点击可设为默认显示）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            savedCities.forEachIndexed { idx, city ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (idx == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (city.isLocatedCity) {
                                            Icon(
                                                Icons.Default.LocationOn,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(Modifier.width(3.dp))
                                        }
                                        Text(
                                            text = city.cityName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium
                                        )
                                        if (savedCities.size > 1) {
                                            IconButton(
                                                onClick = { onRemoveSavedCity(city) },
                                                modifier = Modifier.size(22.dp)
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = "移除${city.cityName}", modifier = Modifier.size(13.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }

                Text(
                    text = if (query.isBlank()) "常用城市（点击添加）" else "搜索结果（点击添加）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (displayCandidates.isEmpty() && query.isNotBlank() && !searching) {
                        item {
                            Text(
                                text = "未找到“$query”相关城市，请换个关键字或拼音试试。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = displayCandidates,
                            key = { idx, c -> "${weatherCityCacheKey(c)}_$idx" }
                        ) { _, city ->
                            val isSaved = savedCities.any {
                                it.cityName == city.cityName &&
                                    abs(it.latitude - city.latitude) < 0.05 &&
                                    abs(it.longitude - city.longitude) < 0.05
                            }
                            val pinyinText = city.resolvedPinyin()
                            val titleWithPinyin = if (pinyinText.isNotBlank() && !city.cityName.equals(pinyinText, ignoreCase = true)) {
                                "${city.cityName}  $pinyinText"
                            } else {
                                city.cityName
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                                    .clickable {
                                        onAddCity(city, false)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = titleWithPinyin,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOf(city.adminRegion, city.countryName)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (isSaved) Icons.Default.Check else Icons.Default.Add,
                                    contentDescription = if (isSaved) "已添加" else "添加",
                                    tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WeatherDetailsDialog(
    cityName: String,
    weather: WeatherSnapshot?,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val sourceUrl = weather?.sourceUrl ?: "https://open-meteo.com/"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$cityName · 今日气象详情") },
        text = {
            if (weather == null) {
                Text("暂无气象数据，请先刷新或检查网络连接。")
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "全天演变：${weather.dailySummary} · ${weather.tempMinC.toInt()}~${weather.tempMaxC.toInt()}°C",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "实时：${weather.description} ${String.format(Locale.US, "%.1f°C", weather.temperatureC)} · 湿度 ${weather.humidityPercent}%" +
                            (weather.pm25?.let { " · PM2.5 ${it.toInt()}" } ?: "") +
                            (weather.pm10?.let { " · PM10 ${it.toInt()}" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (weather.hourlyPoints.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Text("今日分时段变化", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        weather.hourlyPoints.forEach { pt ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(pt.hourLabel, style = TabularNumeralStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(pt.description, style = MaterialTheme.typography.bodyMedium)
                                Text("${pt.tempC}°C", style = TabularNumeralStyle.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sourceUrl)))
                }
                onDismiss()
            }) {
                Icon(AppIcons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("查看数据源")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}
