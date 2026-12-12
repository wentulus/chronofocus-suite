package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 兼容 Google 日历的 RFC 5545 (.ics) 导入/导出工具。
 * 仅保留标准 VEVENT 核心日历字段（UID / DTSTAMP / DTSTART / DTEND / SUMMARY / RRULE / TZID），
 * 不包含闹钟铃声、震动、语音播报、农历专用扩展等自定义信息。
 */
object CalendarIcsSync {

    fun exportSchedulesToIcs(schedules: List<ScheduleEventEntity>): String {
        val sb = StringBuilder()
        sb.append("BEGIN:VCALENDAR\r\n")
        sb.append("VERSION:2.0\r\n")
        sb.append("PRODID:-//ChronosClock//Schedule//CN\r\n")
        sb.append("CALSCALE:GREGORIAN\r\n")
        sb.append("METHOD:PUBLISH\r\n")

        val utcFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val stamp = utcFmt.format(Date())

        schedules.forEach { ev ->
            val tzId = ev.timezoneId?.takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id
            val tz = TimeZone.getTimeZone(tzId)
            val startCal = Calendar.getInstance(tz).apply {
                set(Calendar.YEAR, ev.year)
                set(Calendar.MONTH, (ev.month - 1).coerceIn(0, 11))
                set(Calendar.DAY_OF_MONTH, ev.day.coerceIn(1, 31))
                set(Calendar.HOUR_OF_DAY, ev.hour.coerceIn(0, 23))
                set(Calendar.MINUTE, ev.minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = (startCal.clone() as Calendar).apply {
                add(Calendar.HOUR_OF_DAY, 1)
            }
            val localFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).apply {
                timeZone = tz
            }
            val summary = escapeIcsText(ev.title.ifBlank { "日程" })
            val uid = "chronos-${ev.id}-${ev.year}${ev.month}${ev.day}${ev.hour}${ev.minute}@chronos.local"

            sb.append("BEGIN:VEVENT\r\n")
            sb.append("UID:$uid\r\n")
            sb.append("DTSTAMP:$stamp\r\n")
            sb.append("DTSTART;TZID=$tzId:${localFmt.format(startCal.time)}\r\n")
            sb.append("DTEND;TZID=$tzId:${localFmt.format(endCal.time)}\r\n")
            sb.append("SUMMARY:$summary\r\n")
            buildRrule(ev)?.let { rrule ->
                sb.append("RRULE:$rrule\r\n")
            }
            sb.append("END:VEVENT\r\n")
        }

        sb.append("END:VCALENDAR\r\n")
        return sb.toString()
    }

    fun parseIcsToSchedules(rawContent: String): List<ScheduleEventEntity> {
        if (rawContent.isBlank()) return emptyList()
        val unfolded = unfoldIcsLines(rawContent)
        val result = mutableListOf<ScheduleEventEntity>()

        var inEvent = false
        var summary = ""
        var dtStartRaw = ""
        var dtStartTzId: String? = null
        var rruleRaw = ""

        fun flushEvent() {
            val parsedDate = parseDtStart(dtStartRaw, dtStartTzId) ?: return
            val (repeatMode, repeatDaysMask) = parseRrule(rruleRaw)
            result.add(
                ScheduleEventEntity(
                    title = summary.trim(),
                    year = parsedDate.year,
                    month = parsedDate.month,
                    day = parsedDate.day,
                    hour = parsedDate.hour,
                    minute = parsedDate.minute,
                    repeatMode = repeatMode,
                    repeatDaysMask = repeatDaysMask,
                    customRepeatMinutes = 0,
                    reminderMask = 0,
                    soundType = "CHIME",
                    soundUri = null,
                    soundDisplayName = null,
                    audioMode = "SOUND_ONLY",
                    repeatCount = 0,
                    speakContent = false,
                    vibrate = true,
                    isEnabled = true,
                    cityId = null,
                    timezoneId = dtStartTzId?.takeIf { it.isNotBlank() }
                )
            )
        }

        for (line in unfolded) {
            val trimmed = line.trim()
            when {
                trimmed.equals("BEGIN:VEVENT", ignoreCase = true) -> {
                    inEvent = true
                    summary = ""
                    dtStartRaw = ""
                    dtStartTzId = null
                    rruleRaw = ""
                }
                trimmed.equals("END:VEVENT", ignoreCase = true) -> {
                    if (inEvent) flushEvent()
                    inEvent = false
                }
                inEvent -> {
                    val colonIdx = line.indexOf(':')
                    if (colonIdx <= 0) continue
                    val left = line.substring(0, colonIdx)
                    val value = line.substring(colonIdx + 1)
                    val parts = left.split(';')
                    val propName = parts.first().uppercase(Locale.US)
                    when (propName) {
                        "SUMMARY" -> summary = unescapeIcsText(value)
                        "DTSTART" -> {
                            dtStartRaw = value.trim()
                            dtStartTzId = parts.drop(1)
                                .firstOrNull { it.startsWith("TZID=", ignoreCase = true) }
                                ?.substringAfter('=')
                                ?.trim()
                        }
                        "RRULE" -> rruleRaw = value.trim()
                    }
                }
            }
        }
        return result
    }

    private fun buildRrule(ev: ScheduleEventEntity): String? {
        return when (ev.repeatMode) {
            "DAILY" -> "FREQ=DAILY"
            "WORKDAYS" -> "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
            "WEEKEND" -> "FREQ=WEEKLY;BYDAY=SA,SU"
            "WEEKLY_DAYS" -> {
                val days = maskToByDay(ev.repeatDaysMask)
                if (days.isEmpty()) "FREQ=WEEKLY" else "FREQ=WEEKLY;BYDAY=${days.joinToString(",")}"
            }
            "MONTHLY" -> "FREQ=MONTHLY"
            "SOLAR_YEARLY", "LUNAR_YEARLY" -> "FREQ=YEARLY"
            else -> null
        }
    }

    private fun maskToByDay(mask: Int): List<String> {
        val codes = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
        return buildList {
            for (i in codes.indices) {
                if ((mask and (1 shl i)) != 0) add(codes[i])
            }
        }
    }

    private fun parseRrule(rrule: String): Pair<String, Int> {
        if (rrule.isBlank()) return "ONCE" to 0
        val kv = rrule.split(';').mapNotNull { token ->
            val idx = token.indexOf('=')
            if (idx <= 0) null
            else token.substring(0, idx).uppercase(Locale.US) to token.substring(idx + 1).uppercase(Locale.US)
        }.toMap()
        val freq = kv["FREQ"] ?: return "ONCE" to 0
        return when (freq) {
            "DAILY" -> "DAILY" to 127
            "WEEKLY" -> {
                val byDay = kv["BYDAY"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
                var mask = 0
                byDay.forEach { d ->
                    val code = d.takeLast(2)
                    val bit = when (code) {
                        "MO" -> 1
                        "TU" -> 2
                        "WE" -> 4
                        "TH" -> 8
                        "FR" -> 16
                        "SA" -> 32
                        "SU" -> 64
                        else -> 0
                    }
                    mask = mask or bit
                }
                when (mask) {
                    31 -> "WORKDAYS" to 31
                    96 -> "WEEKEND" to 96
                    127 -> "DAILY" to 127
                    0 -> "WEEKLY_DAYS" to 1
                    else -> "WEEKLY_DAYS" to mask
                }
            }
            "MONTHLY" -> "MONTHLY" to 0
            "YEARLY" -> "SOLAR_YEARLY" to 0
            else -> "ONCE" to 0
        }
    }

    private data class ParsedIcsDate(
        val year: Int,
        val month: Int,
        val day: Int,
        val hour: Int,
        val minute: Int
    )

    private fun parseDtStart(raw: String, tzId: String?): ParsedIcsDate? {
        if (raw.isBlank()) return null
        val clean = raw.trim()
        return try {
            when {
                clean.endsWith("Z", ignoreCase = true) && clean.length >= 16 -> {
                    val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    val date = fmt.parse(clean) ?: return null
                    val cal = Calendar.getInstance(TimeZone.getDefault()).apply { time = date }
                    ParsedIcsDate(
                        year = cal.get(Calendar.YEAR),
                        month = cal.get(Calendar.MONTH) + 1,
                        day = cal.get(Calendar.DAY_OF_MONTH),
                        hour = cal.get(Calendar.HOUR_OF_DAY),
                        minute = cal.get(Calendar.MINUTE)
                    )
                }
                clean.contains('T') && clean.length >= 15 -> {
                    val tz = tzId?.takeIf { it.isNotBlank() }?.let { TimeZone.getTimeZone(it) }
                        ?: TimeZone.getDefault()
                    val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).apply {
                        timeZone = tz
                    }
                    val date = fmt.parse(clean.take(15)) ?: return null
                    val cal = Calendar.getInstance(tz).apply { time = date }
                    ParsedIcsDate(
                        year = cal.get(Calendar.YEAR),
                        month = cal.get(Calendar.MONTH) + 1,
                        day = cal.get(Calendar.DAY_OF_MONTH),
                        hour = cal.get(Calendar.HOUR_OF_DAY),
                        minute = cal.get(Calendar.MINUTE)
                    )
                }
                clean.length >= 8 -> {
                    val y = clean.substring(0, 4).toIntOrNull() ?: return null
                    val m = clean.substring(4, 6).toIntOrNull() ?: return null
                    val d = clean.substring(6, 8).toIntOrNull() ?: return null
                    ParsedIcsDate(y, m, d, 9, 0)
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun unfoldIcsLines(raw: String): List<String> {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val out = mutableListOf<String>()
        normalized.split('\n').forEach { line ->
            if ((line.startsWith(" ") || line.startsWith("\t")) && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + line.drop(1)
            } else if (line.isNotEmpty()) {
                out.add(line)
            }
        }
        return out
    }

    private fun escapeIcsText(text: String): String {
        return text
            .replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")
    }

    private fun unescapeIcsText(text: String): String {
        return text
            .replace("\\n", "\n")
            .replace("\\N", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")
    }
}
