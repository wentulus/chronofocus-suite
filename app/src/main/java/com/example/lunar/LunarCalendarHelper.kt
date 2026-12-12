package com.example.lunar

import android.icu.util.ChineseCalendar
import android.icu.util.ULocale
import java.util.Calendar

data class LunarDayInfo(
    val gregorianYear: Int,
    val gregorianMonth: Int,
    val gregorianDay: Int,
    val dayOfWeekText: String,
    val lunarYear: Int,
    val lunarMonth: Int,
    val lunarDay: Int,
    val isLeapMonth: Boolean,
    val lunarMonthText: String,
    val lunarDayText: String,
    val yearGanZhi: String,
    val monthGanZhi: String,
    val dayGanZhi: String,
    val hourGanZhi: String,
    val zodiac: String,
    val solarTerm: String?,
    val festival: String?,
    val shortBadgeText: String,
    val isHighlightBadge: Boolean
)

object LunarCalendarHelper {

    private val stems = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    private val branches = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    private val zodiacs = arrayOf("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪")

    private val lunarMonths = arrayOf(
        "正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"
    )

    private val lunarDays = arrayOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    )

    private val weekDays = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")

    private val solarTermNames = arrayOf(
        "小寒", "大寒", "立春", "雨水", "惊蛰", "春分",
        "清明", "谷雨", "立夏", "小满", "芒种", "夏至",
        "小暑", "大暑", "立秋", "处暑", "白露", "秋分",
        "寒露", "霜降", "立冬", "小雪", "大雪", "冬至"
    )

    private val solarTermMinutesOffset = longArrayOf(
        0L, 21208L, 42467L, 63836L, 85337L, 107014L,
        128867L, 150921L, 173149L, 195551L, 218072L, 240693L,
        263343L, 285989L, 308563L, 331033L, 353350L, 375494L,
        397447L, 419210L, 440795L, 462224L, 483532L, 504758L
    )

    fun formatLunarMonthDay(lunarMonth: Int, lunarDay: Int, isLeap: Boolean = false): String {
        val mText = (if (isLeap) "闰" else "") + lunarMonths[(lunarMonth - 1).coerceIn(0, 11)] + "月"
        val dText = lunarDays[(lunarDay - 1).coerceIn(0, 29)]
        return "$mText$dText"
    }

    fun getLunarInfo(year: Int, month1to12: Int, day: Int, hourOfDay: Int = 12): LunarDayInfo {
        val gregCal = Calendar.getInstance().apply {
            set(year, month1to12 - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val chineseCal = ChineseCalendar(ULocale.SIMPLIFIED_CHINESE).apply {
            timeInMillis = gregCal.timeInMillis
        }

        val cycleYear = chineseCal.get(ChineseCalendar.YEAR)
        val stemIdx = (cycleYear - 1).mod(10)
        val branchIdx = (cycleYear - 1).mod(12)
        val yearGanZhi = "${stems[stemIdx]}${branches[branchIdx]}"
        val zodiac = zodiacs[branchIdx]

        val rawMonth = chineseCal.get(ChineseCalendar.MONTH) + 1
        val isLeap = chineseCal.get(ChineseCalendar.IS_LEAP_MONTH) == 1
        val lunarDay = chineseCal.get(ChineseCalendar.DAY_OF_MONTH).coerceIn(1, 30)
        val extendedYear = chineseCal.get(ChineseCalendar.EXTENDED_YEAR) - 2637

        val monthText = (if (isLeap) "闰" else "") + lunarMonths[(rawMonth - 1).coerceIn(0, 11)] + "月"
        val dayText = lunarDays[(lunarDay - 1).coerceIn(0, 29)]

        val firstMonthStem = (stemIdx % 5) * 2 + 2
        val monthStemIdx = (firstMonthStem + rawMonth - 1).mod(10)
        val monthBranchIdx = (rawMonth + 1).mod(12)
        val monthGanZhi = "${stems[monthStemIdx]}${branches[monthBranchIdx]}"

        val jdn = julianDayNumber(year, month1to12, day)
        val dayStemIdx = (jdn + 9).mod(10)
        val dayBranchIdx = (jdn + 1).mod(12)
        val dayGanZhi = "${stems[dayStemIdx]}${branches[dayBranchIdx]}"

        // Hour Gan-Zhi (五鼠遁元)
        val effectiveDayStemIdx = if (hourOfDay == 23) (dayStemIdx + 1).mod(10) else dayStemIdx
        val hourBranchIdx = ((hourOfDay + 1) / 2).mod(12)
        val ziHourStem = (effectiveDayStemIdx % 5) * 2
        val hourStemIdx = (ziHourStem + hourBranchIdx).mod(10)
        val hourGanZhi = "${stems[hourStemIdx]}${branches[hourBranchIdx]}"

        val solarTerm = getSolarTermForDate(year, month1to12, day)
        val festival = getFestival(month1to12, day, rawMonth, lunarDay, isLeap, gregCal)

        val shortBadge = when {
            festival != null -> festival
            solarTerm != null -> solarTerm
            lunarDay == 1 -> monthText
            else -> dayText
        }

        val isHighlight = festival != null || solarTerm != null || lunarDay == 1
        val dowText = weekDays[gregCal.get(Calendar.DAY_OF_WEEK) - 1]

        return LunarDayInfo(
            gregorianYear = year,
            gregorianMonth = month1to12,
            gregorianDay = day,
            dayOfWeekText = dowText,
            lunarYear = extendedYear,
            lunarMonth = rawMonth,
            lunarDay = lunarDay,
            isLeapMonth = isLeap,
            lunarMonthText = monthText,
            lunarDayText = dayText,
            yearGanZhi = yearGanZhi,
            monthGanZhi = monthGanZhi,
            dayGanZhi = dayGanZhi,
            hourGanZhi = hourGanZhi,
            zodiac = zodiac,
            solarTerm = solarTerm,
            festival = festival,
            shortBadgeText = shortBadge,
            isHighlightBadge = isHighlight
        )
    }

    private fun julianDayNumber(year: Int, month: Int, day: Int): Int {
        val a = (14 - month) / 12
        val y = year + 4800 - a
        val m = month + 12 * a - 3
        return day + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045
    }

    fun getSolarTermForDate(year: Int, month1to12: Int, day: Int): String? {
        val baseUtcMillis = -2208549300000L
        val tropicalYearMillis = 31556925974.7
        val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai"))

        for (index in 0 until 24) {
            val termMillis = baseUtcMillis +
                ((year - 1900) * tropicalYearMillis).toLong() +
                solarTermMinutesOffset[index] * 60000L
            cal.timeInMillis = termMillis
            val tMonth = cal.get(Calendar.MONTH) + 1
            val tDay = cal.get(Calendar.DAY_OF_MONTH)
            if (tMonth == month1to12 && tDay == day) {
                return solarTermNames[index]
            }
        }
        return null
    }

    private fun getFestival(
        gMonth: Int,
        gDay: Int,
        lMonth: Int,
        lDay: Int,
        isLeap: Boolean,
        gregCal: Calendar
    ): String? {
        if (!isLeap && lMonth == 12 && (lDay == 29 || lDay == 30)) {
            val tomorrow = Calendar.getInstance().apply {
                timeInMillis = gregCal.timeInMillis + 86_400_000L
            }
            val tomorrowChinese = ChineseCalendar(ULocale.SIMPLIFIED_CHINESE).apply {
                timeInMillis = tomorrow.timeInMillis
            }
            if (tomorrowChinese.get(ChineseCalendar.MONTH) == 0 &&
                tomorrowChinese.get(ChineseCalendar.DAY_OF_MONTH) == 1 &&
                tomorrowChinese.get(ChineseCalendar.IS_LEAP_MONTH) == 0
            ) {
                return "除夕"
            }
        }

        if (!isLeap) {
            when (lMonth to lDay) {
                1 to 1 -> return "春节"
                1 to 15 -> return "元宵节"
                2 to 2 -> return "龙抬头"
                5 to 5 -> return "端午节"
                7 to 7 -> return "七夕节"
                7 to 15 -> return "中元节"
                8 to 15 -> return "中秋节"
                9 to 9 -> return "重阳节"
                12 to 8 -> return "腊八节"
                12 to 23 -> return "小年"
            }
        }

        return when (gMonth to gDay) {
            1 to 1 -> "元旦"
            2 to 14 -> "情人节"
            3 to 8 -> "妇女节"
            5 to 1 -> "劳动节"
            5 to 4 -> "青年节"
            6 to 1 -> "儿童节"
            9 to 10 -> "教师节"
            10 to 1 -> "国庆节"
            else -> null
        }
    }

    fun findNextSolarTerm(fromCal: Calendar = Calendar.getInstance()): Pair<String, Int> {
        val probe = Calendar.getInstance().apply {
            set(
                fromCal.get(Calendar.YEAR),
                fromCal.get(Calendar.MONTH),
                fromCal.get(Calendar.DAY_OF_MONTH),
                12, 0, 0
            )
        }
        for (offset in 0..30) {
            val y = probe.get(Calendar.YEAR)
            val m = probe.get(Calendar.MONTH) + 1
            val d = probe.get(Calendar.DAY_OF_MONTH)
            val term = getSolarTermForDate(y, m, d)
            if (term != null) return term to offset
            probe.add(Calendar.DAY_OF_MONTH, 1)
        }
        return "节气" to 0
    }

    fun findNextFestival(fromCal: Calendar = Calendar.getInstance()): Pair<String, Int>? {
        val probe = Calendar.getInstance().apply {
            set(
                fromCal.get(Calendar.YEAR),
                fromCal.get(Calendar.MONTH),
                fromCal.get(Calendar.DAY_OF_MONTH),
                12, 0, 0
            )
        }
        for (offset in 0..90) {
            val info = getLunarInfo(
                probe.get(Calendar.YEAR),
                probe.get(Calendar.MONTH) + 1,
                probe.get(Calendar.DAY_OF_MONTH)
            )
            if (info.festival != null) {
                return info.festival to offset
            }
            probe.add(Calendar.DAY_OF_MONTH, 1)
        }
        return null
    }

    /**
     * Finds the next Gregorian occurrence of a given Chinese Lunar (month, day).
     */
    fun findNextLunarBirthdayOccurrence(
        lunarMonth: Int,
        lunarDay: Int,
        fromMillis: Long = System.currentTimeMillis()
    ): Triple<Int, Int, Int> {
        val probe = Calendar.getInstance().apply {
            timeInMillis = fromMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }
        for (i in 0..400) {
            val chinese = ChineseCalendar(ULocale.SIMPLIFIED_CHINESE).apply {
                timeInMillis = probe.timeInMillis
            }
            val m = chinese.get(ChineseCalendar.MONTH) + 1
            val d = chinese.get(ChineseCalendar.DAY_OF_MONTH)
            val leap = chinese.get(ChineseCalendar.IS_LEAP_MONTH) == 1
            if (!leap && m == lunarMonth && d == lunarDay) {
                return Triple(
                    probe.get(Calendar.YEAR),
                    probe.get(Calendar.MONTH) + 1,
                    probe.get(Calendar.DAY_OF_MONTH)
                )
            }
            probe.add(Calendar.DAY_OF_YEAR, 1)
        }
        return Triple(probe.get(Calendar.YEAR), probe.get(Calendar.MONTH) + 1, probe.get(Calendar.DAY_OF_MONTH))
    }
}
