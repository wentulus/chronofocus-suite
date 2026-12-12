package com.example.ui

import android.os.Build

data class WorldCityPreset(
    val cityName: String,
    val countryName: String,
    val timezoneId: String
)

val GLOBAL_CITY_PRESETS = listOf(
    // 亚太
    WorldCityPreset("北京 / 上海", "中国", "Asia/Shanghai"),
    WorldCityPreset("香港", "中国香港", "Asia/Hong_Kong"),
    WorldCityPreset("台北", "中国台湾", "Asia/Taipei"),
    WorldCityPreset("东京", "日本", "Asia/Tokyo"),
    WorldCityPreset("首尔", "韩国", "Asia/Seoul"),
    WorldCityPreset("新加坡", "新加坡", "Asia/Singapore"),
    WorldCityPreset("吉隆坡", "马来西亚", "Asia/Kuala_Lumpur"),
    WorldCityPreset("曼谷", "泰国", "Asia/Bangkok"),
    WorldCityPreset("河内 / 胡志明市", "越南", "Asia/Ho_Chi_Minh"),
    WorldCityPreset("雅加达", "印度尼西亚", "Asia/Jakarta"),
    WorldCityPreset("马尼拉", "菲律宾", "Asia/Manila"),
    WorldCityPreset("新德里 / 孟买", "印度", "Asia/Kolkata"),
    WorldCityPreset("卡拉奇", "巴基斯坦", "Asia/Karachi"),
    WorldCityPreset("阿拉木图", "哈萨克斯坦", "Asia/Almaty"),
    WorldCityPreset("悉尼", "澳大利亚", "Australia/Sydney"),
    WorldCityPreset("墨尔本", "澳大利亚", "Australia/Melbourne"),
    WorldCityPreset("珀斯", "澳大利亚", "Australia/Perth"),
    WorldCityPreset("奥克兰", "新西兰", "Pacific/Auckland"),
    // 中东与非洲
    WorldCityPreset("迪拜", "阿联酋", "Asia/Dubai"),
    WorldCityPreset("利雅得", "沙特阿拉伯", "Asia/Riyadh"),
    WorldCityPreset("多哈", "卡塔尔", "Asia/Qatar"),
    WorldCityPreset("德黑兰", "伊朗", "Asia/Tehran"),
    WorldCityPreset("耶路撒冷", "以色列", "Asia/Jerusalem"),
    WorldCityPreset("伊斯坦布尔", "土耳其", "Europe/Istanbul"),
    WorldCityPreset("开罗", "埃及", "Africa/Cairo"),
    WorldCityPreset("内罗毕", "肯尼亚", "Africa/Nairobi"),
    WorldCityPreset("约翰内斯堡", "南非", "Africa/Johannesburg"),
    WorldCityPreset("拉各斯", "尼日利亚", "Africa/Lagos"),
    WorldCityPreset("卡萨布兰卡", "摩洛哥", "Africa/Casablanca"),
    // 欧洲
    WorldCityPreset("伦敦", "英国", "Europe/London"),
    WorldCityPreset("都柏林", "爱尔兰", "Europe/Dublin"),
    WorldCityPreset("里斯本", "葡萄牙", "Europe/Lisbon"),
    WorldCityPreset("马德里", "西班牙", "Europe/Madrid"),
    WorldCityPreset("巴黎", "法国", "Europe/Paris"),
    WorldCityPreset("阿姆斯特丹", "荷兰", "Europe/Amsterdam"),
    WorldCityPreset("布鲁塞尔", "比利时", "Europe/Brussels"),
    WorldCityPreset("苏黎世", "瑞士", "Europe/Zurich"),
    WorldCityPreset("柏林 / 法兰克福", "德国", "Europe/Berlin"),
    WorldCityPreset("罗马 / 米兰", "意大利", "Europe/Rome"),
    WorldCityPreset("维也纳", "奥地利", "Europe/Vienna"),
    WorldCityPreset("布拉格", "捷克", "Europe/Prague"),
    WorldCityPreset("华沙", "波兰", "Europe/Warsaw"),
    WorldCityPreset("斯德哥尔摩", "瑞典", "Europe/Stockholm"),
    WorldCityPreset("赫尔辛基", "芬兰", "Europe/Helsinki"),
    WorldCityPreset("雅典", "希腊", "Europe/Athens"),
    WorldCityPreset("莫斯科", "俄罗斯", "Europe/Moscow"),
    // 美洲
    WorldCityPreset("纽约", "美国", "America/New_York"),
    WorldCityPreset("芝加哥", "美国", "America/Chicago"),
    WorldCityPreset("丹佛", "美国", "America/Denver"),
    WorldCityPreset("洛杉矶 / 旧金山", "美国", "America/Los_Angeles"),
    WorldCityPreset("安克雷奇", "美国", "America/Anchorage"),
    WorldCityPreset("火奴鲁鲁", "美国夏威夷", "Pacific/Honolulu"),
    WorldCityPreset("多伦多", "加拿大", "America/Toronto"),
    WorldCityPreset("温哥华", "加拿大", "America/Vancouver"),
    WorldCityPreset("墨西哥城", "墨西哥", "America/Mexico_City"),
    WorldCityPreset("波哥大", "哥伦比亚", "America/Bogota"),
    WorldCityPreset("利马", "秘鲁", "America/Lima"),
    WorldCityPreset("圣地亚哥", "智利", "America/Santiago"),
    WorldCityPreset("圣保罗", "巴西", "America/Sao_Paulo"),
    WorldCityPreset("布宜诺斯艾利斯", "阿根廷", "America/Argentina/Buenos_Aires")
)

data class WeatherCityOption(
    val cityName: String,
    val countryName: String,
    val latitude: Double,
    val longitude: Double,
    val adminRegion: String = "",
    val pinyin: String = "",
    val isLocatedCity: Boolean = false
)

fun hanziToPinyin(text: String): String {
    if (text.isBlank()) return ""
    val presetMatch = WEATHER_CITY_OPTIONS.firstOrNull {
        it.cityName.equals(text.trim(), ignoreCase = true) && it.pinyin.isNotBlank()
    }?.pinyin
    if (!presetMatch.isNullOrBlank()) return presetMatch

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val converted = runCatching {
            val trans = android.icu.text.Transliterator.getInstance("Han-Latin; NFD; [:Nonspacing Mark:] Remove; NFC")
            trans.transliterate(text)
        }.getOrNull()
        if (!converted.isNullOrBlank()) {
            return converted
                .replace("ü", "v")
                .trim()
                .split(Regex("\\s+"))
                .joinToString(" ") { part ->
                    part.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
                }
        }
    }
    return ""
}

fun WeatherCityOption.resolvedPinyin(): String {
    if (pinyin.isNotBlank()) return pinyin
    return hanziToPinyin(cityName)
}

fun WeatherCityOption.matchesCityQuery(rawQuery: String): Boolean {
    val q = rawQuery.trim()
    if (q.isBlank()) return true
    val qCompact = q.replace(" ", "")
    val py = resolvedPinyin()
    val pyCompact = py.replace(" ", "")
    return cityName.contains(q, ignoreCase = true) ||
        countryName.contains(q, ignoreCase = true) ||
        adminRegion.contains(q, ignoreCase = true) ||
        (py.isNotBlank() && (py.contains(q, ignoreCase = true) || pyCompact.contains(qCompact, ignoreCase = true)))
}

fun resolveTimezoneDisplayName(timezoneId: String): String {
    val (city, country) = resolveTimezoneCityCountry(timezoneId)
    return if (country.isNotBlank()) "$city · $country" else city
}

fun resolveTimezoneCityCountry(timezoneId: String): Pair<String, String> {
    val preset = GLOBAL_CITY_PRESETS.firstOrNull { it.timezoneId == timezoneId }
    if (preset != null) return preset.cityName to preset.countryName
    return when (timezoneId) {
        "Asia/Chongqing" -> "重庆" to "中国"
        "Asia/Harbin" -> "哈尔滨" to "中国"
        "Asia/Urumqi" -> "乌鲁木齐" to "中国"
        "Asia/Macau" -> "澳门" to "中国澳门"
        "UTC", "GMT", "Etc/UTC", "Etc/GMT" -> "协调世界时" to "国际标准"
        else -> {
            val cityFallback = timezoneId.substringAfterLast('/').replace('_', ' ')
            val regionCode = runCatching { android.icu.util.TimeZone.getRegion(timezoneId) }.getOrNull()
                ?.takeIf { it.isNotBlank() && it != "001" }
            val countryFallback = if (regionCode != null) {
                java.util.Locale("", regionCode).getDisplayCountry(java.util.Locale.SIMPLIFIED_CHINESE)
            } else {
                ""
            }
            cityFallback to countryFallback
        }
    }
}

val WEATHER_CITY_OPTIONS = listOf(
    WeatherCityOption("北京", "中国", 39.9042, 116.4074, "北京市", "Beijing"),
    WeatherCityOption("上海", "中国", 31.2304, 121.4737, "上海市", "Shanghai"),
    WeatherCityOption("广州", "中国", 23.1291, 113.2644, "广东", "Guangzhou"),
    WeatherCityOption("深圳", "中国", 22.5431, 114.0579, "广东", "Shenzhen"),
    WeatherCityOption("杭州", "中国", 30.2741, 120.1551, "浙江", "Hangzhou"),
    WeatherCityOption("南京", "中国", 32.0603, 118.7969, "江苏", "Nanjing"),
    WeatherCityOption("苏州", "中国", 31.2990, 120.5853, "江苏", "Suzhou"),
    WeatherCityOption("成都", "中国", 30.5728, 104.0668, "四川", "Chengdu"),
    WeatherCityOption("重庆", "中国", 29.5630, 106.5516, "重庆市", "Chongqing"),
    WeatherCityOption("武汉", "中国", 30.5928, 114.3055, "湖北", "Wuhan"),
    WeatherCityOption("西安", "中国", 34.3416, 108.9398, "陕西", "Xian"),
    WeatherCityOption("长沙", "中国", 28.2282, 112.9388, "湖南", "Changsha"),
    WeatherCityOption("郑州", "中国", 34.7466, 113.6253, "河南", "Zhengzhou"),
    WeatherCityOption("天津", "中国", 39.3434, 117.3616, "天津市", "Tianjin"),
    WeatherCityOption("青岛", "中国", 36.0671, 120.3826, "山东", "Qingdao"),
    WeatherCityOption("大连", "中国", 38.9140, 121.6147, "辽宁", "Dalian"),
    WeatherCityOption("沈阳", "中国", 41.8057, 123.4315, "辽宁", "Shenyang"),
    WeatherCityOption("哈尔滨", "中国", 45.8038, 126.5350, "黑龙江", "Harbin"),
    WeatherCityOption("厦门", "中国", 24.4798, 118.0894, "福建", "Xiamen"),
    WeatherCityOption("福州", "中国", 26.0745, 119.2965, "福建", "Fuzhou"),
    WeatherCityOption("昆明", "中国", 25.0389, 102.7183, "云南", "Kunming"),
    WeatherCityOption("三亚", "中国", 18.2528, 109.5119, "海南", "Sanya"),
    WeatherCityOption("拉萨", "中国", 29.6500, 91.1000, "西藏", "Lhasa"),
    WeatherCityOption("乌鲁木齐", "中国", 43.8256, 87.6168, "新疆", "Urumqi"),
    WeatherCityOption("香港", "中国香港", 22.3193, 114.1694, "香港", "Hong Kong"),
    WeatherCityOption("台北", "中国台湾", 25.0330, 121.5654, "台湾", "Taipei"),
    WeatherCityOption("东京", "日本", 35.6762, 139.6503, "东京都", "Tokyo"),
    WeatherCityOption("首尔", "韩国", 37.5665, 126.9780, "首尔", "Seoul"),
    WeatherCityOption("新加坡", "新加坡", 1.3521, 103.8198, "", "Singapore"),
    WeatherCityOption("曼谷", "泰国", 13.7563, 100.5018, "", "Bangkok"),
    WeatherCityOption("迪拜", "阿联酋", 25.2048, 55.2708, "", "Dubai"),
    WeatherCityOption("伦敦", "英国", 51.5072, -0.1276, "", "London"),
    WeatherCityOption("巴黎", "法国", 48.8566, 2.3522, "", "Paris"),
    WeatherCityOption("柏林", "德国", 52.5200, 13.4050, "", "Berlin"),
    WeatherCityOption("纽约", "美国", 40.7128, -74.0060, "纽约州", "New York"),
    WeatherCityOption("洛杉矶", "美国", 34.0522, -118.2437, "加利福尼亚", "Los Angeles"),
    WeatherCityOption("多伦多", "加拿大", 43.6532, -79.3832, "安大略", "Toronto"),
    WeatherCityOption("悉尼", "澳大利亚", -33.8688, 151.2093, "新南威尔士", "Sydney")
)
