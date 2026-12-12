package com.example.network

import android.content.Context
import android.location.Geocoder
import android.os.Build
import android.util.Xml
import com.example.ui.WeatherCityOption
import com.example.ui.hanziToPinyin
import com.example.ui.matchesCityQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class HourlyWeatherPoint(
    val hourLabel: String,
    val tempC: Int,
    val description: String
)

data class WeatherSnapshot(
    val temperatureC: Double,
    val tempMinC: Double,
    val tempMaxC: Double,
    val humidityPercent: Int,
    val pm25: Double?,
    val pm10: Double?,
    val weatherCode: Int,
    val description: String,
    val dailySummary: String,
    val hourlyPoints: List<HourlyWeatherPoint> = emptyList(),
    val sourceUrl: String = "https://open-meteo.com/",
    val fetchedAtMillis: Long = System.currentTimeMillis()
)

data class TopRssSuggestion(
    val category: String,
    val title: String,
    val url: String,
    val libraryGroup: String = "中文最热门库"
)

data class RssArticleItem(
    val title: String,
    val summary: String,
    val link: String,
    val pubDate: String,
    val sourceTitle: String,
    val feedUrl: String = ""
)

object WeatherAndRssClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun searchWeatherCities(query: String): Result<List<WeatherCityOption>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                if (trimmed.isBlank()) return@runCatching emptyList()
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                coroutineScope {
                    val zhDeferred = async {
                        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=15&language=zh&format=json"
                        client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                            if (!resp.isSuccessful) error("城市搜索返回 ${resp.code}")
                            resp.body?.string() ?: "{}"
                        }
                    }
                    val enDeferred = async {
                        runCatching {
                            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=15&language=en&format=json"
                            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                                if (resp.isSuccessful) resp.body?.string() ?: "{}" else "{}"
                            }
                        }.getOrDefault("{}")
                    }
                    val zhBody = zhDeferred.await()
                    val enBody = enDeferred.await()

                    val enNameById = HashMap<Long, String>()
                    val enArr = JSONObject(enBody).optJSONArray("results")
                    if (enArr != null) {
                        for (i in 0 until enArr.length()) {
                            val obj = enArr.optJSONObject(i) ?: continue
                            val id = obj.optLong("id", -1L)
                            val enName = obj.optString("name").trim()
                            if (id > 0L && enName.isNotBlank()) {
                                enNameById[id] = enName
                            }
                        }
                    }

                    val arr = JSONObject(zhBody).optJSONArray("results") ?: return@coroutineScope emptyList()
                    val out = mutableListOf<WeatherCityOption>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("name").trim()
                        if (name.isBlank()) continue
                        val id = obj.optLong("id", -1L)
                        val country = obj.optString("country").ifBlank { obj.optString("country_code") }.trim()
                        val admin1 = obj.optString("admin1").trim()
                        val lat = obj.optDouble("latitude", Double.NaN)
                        val lon = obj.optDouble("longitude", Double.NaN)
                        if (lat.isNaN() || lon.isNaN()) continue
                        val py = hanziToPinyin(name).ifBlank { enNameById[id].orEmpty() }
                        out.add(
                            WeatherCityOption(
                                cityName = name,
                                countryName = country,
                                latitude = lat,
                                longitude = lon,
                                adminRegion = if (admin1.equals(name, true)) "" else admin1,
                                pinyin = py
                            )
                        )
                    }
                    out
                }
            }
        }

    suspend fun reverseGeocodeCity(context: Context, latitude: Double, longitude: Double): String? =
        withContext(Dispatchers.IO) {
            val fromAndroidGeocoder = if (Geocoder.isPresent()) {
                withTimeoutOrNull(2500L) {
                    runCatching {
                        val geocoder = Geocoder(context, Locale.SIMPLIFIED_CHINESE)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            suspendCancellableCoroutine<String?> { cont ->
                                geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                                    val addr = addresses.firstOrNull()
                                    val city = addr?.locality
                                        ?: addr?.subAdminArea
                                        ?: addr?.adminArea
                                    if (cont.isActive) cont.resume(city?.takeIf { it.isNotBlank() })
                                }
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            val addr = geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                            (addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea)?.takeIf { it.isNotBlank() }
                        }
                    }.getOrNull()
                }
            } else null

            if (!fromAndroidGeocoder.isNullOrBlank()) {
                return@withContext fromAndroidGeocoder
            }

            // Network reverse geocoding fallback when emulator/device lacks GMS Geocoder
            runCatching {
                val url = "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=$latitude&longitude=$longitude&localityLanguage=zh"
                val jsonStr = client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                } ?: return@runCatching null
                val obj = JSONObject(jsonStr)
                val city = obj.optString("city").trim()
                val locality = obj.optString("locality").trim()
                val admin = obj.optString("principalSubdivision").trim()
                when {
                    city.isNotBlank() -> city
                    locality.isNotBlank() -> locality
                    admin.isNotBlank() -> admin
                    else -> null
                }
            }.getOrNull()
        }

    suspend fun detectIpCityLocation(): WeatherCityOption? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://ipwho.is/?lang=zh-CN")
                    .header("User-Agent", "ChronosClock/1.0")
                    .build()
                val body = client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                } ?: return@runCatching null
                val obj = JSONObject(body)
                if (!obj.optBoolean("success", true)) return@runCatching null
                val lat = obj.optDouble("latitude", Double.NaN)
                val lon = obj.optDouble("longitude", Double.NaN)
                val city = obj.optString("city").ifBlank { obj.optString("region") }.trim()
                val country = obj.optString("country").trim()
                if (lat.isNaN() || lon.isNaN() || city.isBlank()) null
                else WeatherCityOption(cityName = city, countryName = country, latitude = lat, longitude = lon)
            }.getOrNull()
        }

    suspend fun fetchWeather(latitude: Double, longitude: Double): Result<WeatherSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val weatherUrl =
                    "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=temperature_2m,relative_humidity_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min&hourly=temperature_2m,weather_code&forecast_days=1&timezone=auto"
                val airUrl =
                    "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$latitude&longitude=$longitude&current=pm2_5,pm10"

                val weatherReq = Request.Builder().url(weatherUrl).build()
                val weatherJsonStr = client.newCall(weatherReq).execute().use { resp ->
                    if (!resp.isSuccessful) error("天气接口返回 ${resp.code}")
                    resp.body?.string() ?: error("空天气响应")
                }
                val root = JSONObject(weatherJsonStr)
                val current = root.getJSONObject("current")
                val temp = current.getDouble("temperature_2m")
                val humidity = current.getInt("relative_humidity_2m")
                val code = current.getInt("weather_code")

                val daily = root.optJSONObject("daily")
                val tempMin = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, temp) ?: temp
                val tempMax = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, temp) ?: temp
                val dailyCode = daily?.optJSONArray("weather_code")?.optInt(0, code) ?: code

                val hourlyObj = root.optJSONObject("hourly")
                val hourlyPoints = mutableListOf<HourlyWeatherPoint>()
                var morningDesc: String? = null
                var afternoonDesc: String? = null
                var eveningDesc: String? = null

                if (hourlyObj != null) {
                    val times = hourlyObj.optJSONArray("time")
                    val temps = hourlyObj.optJSONArray("temperature_2m")
                    val codes = hourlyObj.optJSONArray("weather_code")
                    if (times != null && temps != null && codes != null) {
                        val count = minOf(times.length(), temps.length(), codes.length())
                        for (i in 0 until count) {
                            val timeStr = times.optString(i, "")
                            val hh = timeStr.substringAfter("T", "").take(2).toIntOrNull() ?: i
                            val hTemp = temps.optDouble(i, temp).toInt()
                            val hCode = codes.optInt(i, code)
                            val hDesc = mapWmoCodeToChinese(hCode)
                            if (hh in 7..11 && morningDesc == null) morningDesc = hDesc
                            if (hh in 13..17 && afternoonDesc == null) afternoonDesc = hDesc
                            if (hh in 18..22 && eveningDesc == null) eveningDesc = hDesc
                            if (hh % 3 == 0) {
                                hourlyPoints.add(
                                    HourlyWeatherPoint(
                                        hourLabel = String.format(Locale.US, "%02d:00", hh),
                                        tempC = hTemp,
                                        description = hDesc
                                    )
                                )
                            }
                        }
                    }
                }

                val dayStart = morningDesc ?: mapWmoCodeToChinese(code)
                val dayEnd = eveningDesc ?: afternoonDesc ?: mapWmoCodeToChinese(dailyCode)
                val dailySummary = if (dayStart != dayEnd) {
                    "${dayStart}转${dayEnd}"
                } else {
                    mapWmoCodeToChinese(dailyCode)
                }

                var pm25: Double? = null
                var pm10: Double? = null
                runCatching {
                    val airReq = Request.Builder().url(airUrl).build()
                    val airStr = client.newCall(airReq).execute().use { it.body?.string() }
                    if (!airStr.isNullOrBlank()) {
                        val airCur = JSONObject(airStr).optJSONObject("current")
                        if (airCur != null) {
                            if (airCur.has("pm2_5") && !airCur.isNull("pm2_5")) {
                                pm25 = airCur.getDouble("pm2_5")
                            }
                            if (airCur.has("pm10") && !airCur.isNull("pm10")) {
                                pm10 = airCur.getDouble("pm10")
                            }
                        }
                    }
                }

                val coordStr = String.format(Locale.US, "%.2f,%.2f", latitude, longitude)
                WeatherSnapshot(
                    temperatureC = temp,
                    tempMinC = tempMin,
                    tempMaxC = tempMax,
                    humidityPercent = humidity,
                    pm25 = pm25,
                    pm10 = pm10,
                    weatherCode = code,
                    description = mapWmoCodeToChinese(code),
                    dailySummary = dailySummary,
                    hourlyPoints = hourlyPoints,
                    sourceUrl = "https://wttr.in/$coordStr?lang=zh"
                )
            }
        }

    val DEFAULT_CHINESE_TOP_RSS: List<TopRssSuggestion> = listOf(
        TopRssSuggestion("科技数码", "少数派 sspai", "https://sspai.com/feed", "中文最热门库"),
        TopRssSuggestion("科技数码", "36氪 36Kr", "https://36kr.com/feed", "中文最热门库"),
        TopRssSuggestion("科技数码", "爱范儿 ifanr", "https://www.ifanr.com/feed", "中文最热门库"),
        TopRssSuggestion("科技数码", "V2EX 热门", "https://www.v2ex.com/index.xml", "中文最热门库"),
        TopRssSuggestion("科技数码", "Solidot 奇客", "https://www.solidot.org/index.rss", "中文最热门库"),
        TopRssSuggestion("专栏深度", "阮一峰的网络日志", "https://www.ruanyifeng.com/blog/atom.xml", "中文最热门库"),
        TopRssSuggestion("专栏深度", "虎嗅网 Huxiu", "https://www.huxiu.com/rss/0.xml", "中文最热门库"),
        TopRssSuggestion("专栏深度", "机核 GCORES", "https://www.gcores.com/rss", "中文最热门库"),
        TopRssSuggestion("资讯阅读", "知乎每日精选", "https://www.zhihu.com/rss", "中文最热门库"),
        TopRssSuggestion("资讯阅读", "豆瓣最受欢迎书评", "https://www.douban.com/feed/review/book", "中文最热门库"),
        TopRssSuggestion("资讯阅读", "联合早报即时", "https://plink.anyfeeder.com/zaobao/realtime/china", "中文最热门库")
    )

    val DEFAULT_ENGLISH_TOP_RSS: List<TopRssSuggestion> = listOf(
        TopRssSuggestion("Tech & Dev", "Hacker News", "https://hnrss.org/frontpage", "英文最热门库"),
        TopRssSuggestion("Tech & Dev", "Ars Technica", "https://feeds.arstechnica.com/arstechnica/index", "英文最热门库"),
        TopRssSuggestion("Tech & Dev", "The Verge", "https://www.theverge.com/rss/index.xml", "英文最热门库"),
        TopRssSuggestion("Tech & Dev", "TechCrunch", "https://techcrunch.com/feed/", "英文最热门库"),
        TopRssSuggestion("Tech & Dev", "MIT Tech Review", "https://www.technologyreview.com/feed/", "英文最热门库"),
        TopRssSuggestion("World News", "BBC World News", "https://feeds.bbci.co.uk/news/world/rss.xml", "英文最热门库"),
        TopRssSuggestion("World News", "NYTimes World", "https://rss.nytimes.com/services/xml/rss/nyt/World.xml", "英文最热门库"),
        TopRssSuggestion("World News", "The Guardian World", "https://www.theguardian.com/world/rss", "英文最热门库"),
        TopRssSuggestion("Science", "NASA Breaking News", "https://www.nasa.gov/rss/dyn/breaking_news.rss", "英文最热门库"),
        TopRssSuggestion("Science", "Nature Journal", "https://www.nature.com/nature.rss", "英文最热门库"),
        TopRssSuggestion("Science", "Wired", "https://www.wired.com/feed/rss", "英文最热门库")
    )

    val DEFAULT_TOP_RSS_LIBRARY: List<TopRssSuggestion> = DEFAULT_CHINESE_TOP_RSS + DEFAULT_ENGLISH_TOP_RSS

    suspend fun fetchTopRssDirectory(): Result<List<TopRssSuggestion>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val zhUrls = listOf(
                    "https://raw.githubusercontent.com/weekend-project-space/top-rss-list/main/README.md",
                    "https://raw.githubusercontent.com/weekend-project-space/top-rss-list/master/README.md"
                )
                var zhMarkdown: String? = null
                for (u in zhUrls) {
                    val body = runCatching {
                        client.newCall(Request.Builder().url(u).build()).execute().use { resp ->
                            if (resp.isSuccessful) resp.body?.string() else null
                        }
                    }.getOrNull()
                    if (!body.isNullOrBlank()) {
                        zhMarkdown = body
                        break
                    }
                }
                val merged = LinkedHashMap<String, TopRssSuggestion>()
                DEFAULT_TOP_RSS_LIBRARY.forEach { item ->
                    merged.putIfAbsent(item.url.trim().lowercase(Locale.US), item)
                }
                if (!zhMarkdown.isNullOrBlank()) {
                    parseTopRssMarkdown(zhMarkdown, libraryGroup = "中文最热门库").forEach { item ->
                        merged.putIfAbsent(item.url.trim().lowercase(Locale.US), item)
                    }
                }
                merged.values.toList()
            }
        }

    private fun parseTopRssMarkdown(
        markdown: String,
        libraryGroup: String = "中文最热门库"
    ): List<TopRssSuggestion> {
        val result = mutableListOf<TopRssSuggestion>()
        var currentCategory = "推荐订阅"
        val headingRegex = Regex("^#{2,4}\\s+(.+)$")
        val linkRegex = Regex("\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)")
        val rawUrlRegex = Regex("(https?://[^\\s|<>]+)")

        val seenUrls = HashSet<String>()

        markdown.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            val hMatch = headingRegex.matchEntire(line)
            if (hMatch != null) {
                currentCategory = hMatch.groupValues[1]
                    .replace(Regex("[#*`\\[\\]]"), "")
                    .trim()
                    .ifBlank { "推荐订阅" }
                return@forEach
            }

            if (line.contains("http") && !line.contains("shields.io") && !line.contains("github.com/weekend-project-space")) {
                val links = linkRegex.findAll(line).toList()
                val feedMatch = links.firstOrNull { m ->
                    val u = m.groupValues[2].lowercase()
                    u.contains("rss") || u.contains("feed") || u.contains("atom") || u.endsWith(".xml")
                } ?: links.lastOrNull()

                if (feedMatch != null) {
                    val labelFromLink = feedMatch.groupValues[1].trim()
                    val url = feedMatch.groupValues[2].trim()
                    val title = if (labelFromLink.equals("RSS", true) || labelFromLink.startsWith("http")) {
                        val cols = line.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                        cols.firstOrNull()?.replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1") ?: url
                    } else {
                        labelFromLink
                    }
                    if (seenUrls.add(url)) {
                        result.add(TopRssSuggestion(currentCategory, title.take(32), url, libraryGroup))
                    }
                } else if (line.startsWith("|")) {
                    val cols = line.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                    val url = rawUrlRegex.find(line)?.groupValues?.get(1)
                    if (url != null && seenUrls.add(url)) {
                        val title = cols.firstOrNull()?.replace(Regex("[*`\\[\\]]"), "") ?: url
                        result.add(TopRssSuggestion(currentCategory, title.take(32), url, libraryGroup))
                    }
                }
            }
        }
        return result.take(150)
    }

    fun parseImportedRssLibrary(
        raw: String,
        defaultCategory: String = "导入源",
        libraryGroup: String = "导入源库"
    ): List<TopRssSuggestion> {
        val text = raw.trimStart('\uFEFF').trim()
        if (text.isBlank()) return emptyList()
        val seen = HashSet<String>()
        val results = mutableListOf<TopRssSuggestion>()
        val targetGroup = libraryGroup.trim().ifBlank { "导入源库" }

        fun addItem(category: String, title: String, url: String) {
            val cleanUrl = url.trim()
            if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) return
            if (seen.add(cleanUrl.lowercase(Locale.US))) {
                val cleanTitle = title.trim().ifBlank { cleanUrl.substringAfter("://").substringBefore('/') }
                val cleanCat = category.trim().ifBlank { defaultCategory }
                results.add(TopRssSuggestion(cleanCat.take(24), cleanTitle.take(40), cleanUrl, targetGroup))
            }
        }

        // 1. Try OPML / XML
        if (text.contains("<opml", ignoreCase = true) || text.contains("xmlUrl", ignoreCase = true)) {
            runCatching {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(StringReader(text))
                var event = parser.eventType
                val categoryStack = ArrayDeque<String>()
                var inBody = false
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            val tag = parser.name.lowercase(Locale.US)
                            if (tag == "body") inBody = true
                            else if (inBody && tag == "outline") {
                                val xmlUrl = parser.getAttributeValue(null, "xmlUrl")
                                    ?: parser.getAttributeValue(null, "xmlurl")
                                    ?: parser.getAttributeValue(null, "url")
                                val title = parser.getAttributeValue(null, "title")
                                    ?: parser.getAttributeValue(null, "text")
                                    ?: ""
                                val catAttr = parser.getAttributeValue(null, "category")
                                if (!xmlUrl.isNullOrBlank()) {
                                    val cat = catAttr?.takeIf { it.isNotBlank() }
                                        ?: categoryStack.lastOrNull()
                                        ?: defaultCategory
                                    addItem(cat, title, xmlUrl)
                                    categoryStack.addLast(cat)
                                } else {
                                    categoryStack.addLast(title.ifBlank { categoryStack.lastOrNull() ?: defaultCategory })
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            val tag = parser.name.lowercase(Locale.US)
                            if (inBody && tag == "outline" && categoryStack.isNotEmpty()) {
                                categoryStack.removeLast()
                            } else if (tag == "body") {
                                inBody = false
                            }
                        }
                    }
                    event = parser.next()
                }
            }
            if (results.isNotEmpty()) return results
        }

        // 2. Try JSON array or object
        if (text.startsWith("[") || text.startsWith("{")) {
            runCatching {
                val arr = if (text.startsWith("[")) {
                    JSONArray(text)
                } else {
                    val obj = JSONObject(text)
                    obj.optJSONArray("feeds")
                        ?: obj.optJSONArray("sources")
                        ?: obj.optJSONArray("items")
                        ?: obj.optJSONArray("data")
                        ?: JSONArray()
                }
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val u = item.optString("url").ifBlank { item.optString("xmlUrl").ifBlank { item.optString("feedUrl") } }
                    val t = item.optString("title").ifBlank { item.optString("name") }
                    val c = item.optString("category").ifBlank { item.optString("group").ifBlank { defaultCategory } }
                    addItem(c, t, u)
                }
            }
            if (results.isNotEmpty()) return results
        }

        // 3. Markdown or plain lines ("分类 | 标题 | url" / "标题 | url" / raw URL)
        val mdItems = parseTopRssMarkdown(text)
        if (mdItems.isNotEmpty()) {
            mdItems.forEach { addItem(it.category.ifBlank { defaultCategory }, it.title, it.url) }
            if (results.isNotEmpty()) return results
        }

        val urlRegex = Regex("https?://[^\\s<>\"'\\)]+")
        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isBlank()) return@forEach
            val urlMatch = urlRegex.find(trimmed) ?: return@forEach
            val foundUrl = urlMatch.value
            val parts = trimmed.split('|', '\t').map { it.trim() }.filter { it.isNotEmpty() && it != foundUrl }
            when {
                parts.size >= 2 -> addItem(parts[0], parts[1], foundUrl)
                parts.size == 1 -> addItem(defaultCategory, parts[0], foundUrl)
                else -> addItem(defaultCategory, "", foundUrl)
            }
        }
        return results
    }

    suspend fun validateRssFeed(feedUrl: String): Boolean =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(6500L) {
                fetchRssFeedArticlesInternal(feedUrl, feedUrl, enforceTwoDays = false).isSuccess
            } ?: false
        }

    suspend fun fetchRssFeedArticles(feedUrl: String, sourceTitle: String): Result<List<RssArticleItem>> =
        fetchRssFeedArticlesInternal(feedUrl, sourceTitle, enforceTwoDays = true)

    private suspend fun fetchRssFeedArticlesInternal(
        feedUrl: String,
        sourceTitle: String,
        enforceTwoDays: Boolean
    ): Result<List<RssArticleItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalized = feedUrl.trim()
                val candidateUrls = if (normalized.startsWith("http://", ignoreCase = true)) {
                    listOf("https://" + normalized.substring(7), normalized)
                } else if (!normalized.startsWith("https://", ignoreCase = true)) {
                    listOf("https://$normalized", "http://$normalized")
                } else {
                    listOf(normalized)
                }
                var lastError: Throwable? = null
                var xmlBody: String? = null
                for (candidate in candidateUrls) {
                    val result = runCatching {
                        val req = Request.Builder()
                            .url(candidate)
                            .header("User-Agent", "Mozilla/5.0 (Android) ChronosClock/1.0")
                            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.8")
                            .build()
                        client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("订阅源返回 HTTP ${resp.code}")
                            resp.body?.string() ?: error("空订阅内容")
                        }
                    }
                    if (result.isSuccess) {
                        val text = result.getOrNull()?.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
                        if (!text.isNullOrBlank()) {
                            xmlBody = text
                            break
                        }
                    } else {
                        lastError = result.exceptionOrNull()
                    }
                }
                val body = xmlBody ?: throw (lastError ?: IllegalStateException("订阅加载失败"))
                val (totalCount, recentItems) = parseXmlFeed(body, sourceTitle, normalized, enforceTwoDays)
                if (totalCount == 0) error("未解析到文章条目")
                recentItems
            }
        }

    fun isWithinTwoDays(rawDate: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val parsed = parseRssDateMillis(rawDate) ?: return false
        return parsed >= nowMillis - 48L * 3600_000L
    }

    private fun parseRssDateMillis(rawDate: String): Long? {
        val raw = rawDate.trim()
        if (raw.isBlank()) return null
        val normalizedIso = raw
            .replace(Regex("([+-]\\d{2}):(\\d{2})$"), "$1$2")
            .replace(Regex("\\.\\d+(Z|[+-]\\d{4})?$"), "$1")
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z" to Locale.US,
            "EEE, d MMM yyyy HH:mm:ss Z" to Locale.US,
            "EEE, dd MMM yyyy HH:mm:ss z" to Locale.US,
            "EEE, dd MMM yyyy HH:mm:ss" to Locale.US,
            "dd MMM yyyy HH:mm:ss Z" to Locale.US,
            "yyyy-MM-dd'T'HH:mm:ssZ" to Locale.US,
            "yyyy-MM-dd'T'HH:mm:ss'Z'" to Locale.US,
            "yyyy-MM-dd'T'HH:mm:ss" to Locale.US,
            "yyyy-MM-dd HH:mm:ss Z" to Locale.US,
            "yyyy-MM-dd HH:mm:ss" to Locale.US,
            "yyyy-MM-dd HH:mm" to Locale.US,
            "yyyy-MM-dd" to Locale.US,
            "yyyy/MM/dd HH:mm:ss" to Locale.US,
            "yyyy/MM/dd" to Locale.US,
            "yyyy年M月d日 HH:mm" to Locale.SIMPLIFIED_CHINESE,
            "yyyy年M月d日" to Locale.SIMPLIFIED_CHINESE
        )
        for ((pattern, locale) in patterns) {
            val candidate = if (pattern.contains("Z") || pattern.endsWith("'Z'")) normalizedIso else raw
            val parsed = runCatching {
                SimpleDateFormat(pattern, locale).apply {
                    isLenient = true
                    if (pattern.endsWith("'Z'") || candidate.endsWith("Z")) {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                }.parse(candidate)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseXmlFeed(
        xml: String,
        sourceTitle: String,
        feedUrl: String,
        withinTwoDays: Boolean
    ): Pair<Int, List<RssArticleItem>> {
        val items = mutableListOf<RssArticleItem>()
        var totalParsed = 0
        val cutoffMillis = System.currentTimeMillis() - 48L * 3600_000L
        val sanitizedXml = xml.trimStart('\uFEFF').trim()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(sanitizedXml))

        var eventType = parser.eventType
        var insideItem = false
        var insideChannelHeader = false
        var detectedSourceTitle = sourceTitle
        var title = ""
        var summary = ""
        var link = ""
        var fallbackGuid = ""
        var pubDate = ""

        while (eventType != XmlPullParser.END_DOCUMENT && items.size < 30) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.lowercase(Locale.US)
                    if (tag == "channel" || tag == "feed") {
                        insideChannelHeader = true
                    } else if (tag == "item" || tag == "entry") {
                        insideItem = true
                        insideChannelHeader = false
                        title = ""
                        summary = ""
                        link = ""
                        fallbackGuid = ""
                        pubDate = ""
                    } else if (insideChannelHeader && tag == "title" && detectedSourceTitle == feedUrl) {
                        val feedName = stripHtml(runCatching { parser.nextText() }.getOrDefault("")).trim()
                        if (feedName.isNotBlank()) detectedSourceTitle = feedName.take(28)
                    } else if (insideItem) {
                        when (tag) {
                            "title" -> title = runCatching { parser.nextText() }.getOrDefault("")
                            "description", "summary", "content", "content:encoded" -> {
                                if (summary.isBlank()) {
                                    summary = runCatching { parser.nextText() }.getOrDefault("")
                                }
                            }
                            "link" -> {
                                val rel = parser.getAttributeValue(null, "rel")?.lowercase(Locale.US)
                                val href = parser.getAttributeValue(null, "href")
                                val candidate = if (!href.isNullOrBlank()) href else runCatching { parser.nextText() }.getOrDefault("")
                                if (candidate.isNotBlank() && (link.isBlank() || rel == null || rel == "alternate")) {
                                    link = candidate
                                }
                            }
                            "guid", "id" -> {
                                val isPermaLink = parser.getAttributeValue(null, "isPermaLink")
                                val text = runCatching { parser.nextText() }.getOrDefault("").trim()
                                if (text.startsWith("http", ignoreCase = true) && isPermaLink != "false") {
                                    fallbackGuid = text
                                }
                            }
                            "pubdate", "published", "updated", "dc:date" -> {
                                if (pubDate.isBlank()) {
                                    pubDate = runCatching { parser.nextText() }.getOrDefault("")
                                }
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val tag = parser.name.lowercase(Locale.US)
                    if ((tag == "item" || tag == "entry") && insideItem) {
                        val cleanTitle = stripHtml(title).trim()
                        val cleanSummary = stripHtml(summary).trim().take(160)
                        val resolvedLink = link.trim().ifBlank { fallbackGuid }
                        val trimmedDate = pubDate.trim()
                        if (cleanTitle.isNotBlank()) {
                            totalParsed++
                            val parsedTs = parseRssDateMillis(trimmedDate)
                            val keepItem = !withinTwoDays || (parsedTs != null && parsedTs >= cutoffMillis)
                            if (keepItem) {
                                items.add(
                                    RssArticleItem(
                                        title = cleanTitle,
                                        summary = cleanSummary,
                                        link = resolvedLink,
                                        pubDate = trimmedDate.take(40),
                                        sourceTitle = detectedSourceTitle,
                                        feedUrl = feedUrl
                                    )
                                )
                            }
                        }
                        insideItem = false
                    }
                }
            }
            eventType = parser.next()
        }
        return totalParsed to items
    }

    private fun stripHtml(raw: String): String {
        val noTags = raw.replace(Regex("<[^>]*>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
        val decodedNumeric = Regex("&#(\\d+);").replace(noTags) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..65535) code.toChar().toString() else ""
        }
        return decodedNumeric.replace(Regex("\\s+"), " ")
    }

    private fun mapWmoCodeToChinese(code: Int): String {
        return when (code) {
            0 -> "晴朗"
            1, 2 -> "少云"
            3 -> "多云转阴"
            45, 48 -> "雾/霜雾"
            51, 53, 55 -> "毛毛雨"
            61, 63, 65 -> "降雨"
            66, 67 -> "冻雨"
            71, 73, 75, 77 -> "降雪"
            80, 81, 82 -> "阵雨"
            85, 86 -> "阵雪"
            95, 96, 99 -> "雷暴"
            else -> "多云"
        }
    }
}

