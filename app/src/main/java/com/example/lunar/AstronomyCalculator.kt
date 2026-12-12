package com.example.lunar

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

data class CelestialPosition(
    val azimuthDeg: Double,  // 0=North, 90=East, 180=South, 270=West
    val altitudeDeg: Double  // -90..+90
)

data class RiseSetEvent(
    val timeText: String,
    val azimuthDeg: Double,
    val hourDecimal: Double
)

data class SkyAstronomySnapshot(
    val latitude: Double,
    val longitude: Double,
    val sunPos: CelestialPosition,
    val moonPos: CelestialPosition,
    val sunrise: RiseSetEvent?,
    val sunset: RiseSetEvent?,
    val moonrise: RiseSetEvent?,
    val moonset: RiseSetEvent?,
    val moonPhaseAngleDeg: Double, // 0=New, 90=First Quarter, 180=Full, 270=Last Quarter
    val moonIllumination: Double,  // 0.0..1.0
    val moonPhaseName: String,
    val sunOrbitPoints: List<CelestialPosition> = emptyList(),
    val moonOrbitPoints: List<CelestialPosition> = emptyList()
)

object AstronomyCalculator {

    private const val RAD = PI / 180.0
    private const val DEG = 180.0 / PI

    fun computeSnapshot(
        latitude: Double,
        longitude: Double,
        timeMillis: Long = System.currentTimeMillis()
    ): SkyAstronomySnapshot {
        val sunNow = sunHorizontal(timeMillis, latitude, longitude)
        val moonResult = moonHorizontalAndPhase(timeMillis, latitude, longitude)

        val dayStart = Calendar.getInstance().apply {
            timeInMillis = timeMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val (sunrise, sunset) = findRiseAndSet(dayStart, horizonAltDeg = -0.833) { t ->
            sunHorizontal(t, latitude, longitude)
        }
        val (moonrise, moonset) = findRiseAndSet(dayStart, horizonAltDeg = -0.58) { t ->
            moonHorizontalAndPhase(t, latitude, longitude).first
        }

        val sunOrbit = (0..96).map { step ->
            val t = dayStart + step * 15 * 60_000L
            sunHorizontal(t, latitude, longitude)
        }
        val moonOrbit = (0..96).map { step ->
            val t = dayStart + step * 15 * 60_000L
            moonHorizontalAndPhase(t, latitude, longitude).first
        }

        val phaseDeg = moonResult.second
        val illum = (1.0 - cos(phaseDeg * RAD)) / 2.0
        val phaseName = moonPhaseName(phaseDeg)

        return SkyAstronomySnapshot(
            latitude = latitude,
            longitude = longitude,
            sunPos = sunNow,
            moonPos = moonResult.first,
            sunrise = sunrise,
            sunset = sunset,
            moonrise = moonrise,
            moonset = moonset,
            moonPhaseAngleDeg = phaseDeg,
            moonIllumination = illum,
            moonPhaseName = phaseName,
            sunOrbitPoints = sunOrbit,
            moonOrbitPoints = moonOrbit
        )
    }

    private fun toJulianDaysSinceJ2000(timeMillis: Long): Double {
        val jd = timeMillis / 86_400_000.0 + 2440587.5
        return jd - 2451545.0
    }

    private fun sunHorizontal(timeMillis: Long, latDeg: Double, lonDeg: Double): CelestialPosition {
        val d = toJulianDaysSinceJ2000(timeMillis)
        val g = (357.529 + 0.98560028 * d) * RAD
        val q = 280.459 + 0.98564736 * d
        val lambda = (q + 1.915 * sin(g) + 0.020 * sin(2 * g)) * RAD
        val eps = (23.439 - 0.00000036 * d) * RAD

        val ra = atan2(cos(eps) * sin(lambda), cos(lambda))
        val dec = asin(sin(eps) * sin(lambda))
        return equatorialToHorizontal(d, ra, dec, latDeg, lonDeg)
    }

    private fun moonHorizontalAndPhase(
        timeMillis: Long,
        latDeg: Double,
        lonDeg: Double
    ): Pair<CelestialPosition, Double> {
        val d = toJulianDaysSinceJ2000(timeMillis)
        val lMean = (218.316 + 13.176396 * d).mod(360.0) // Mean longitude (deg)
        val m = (134.963 + 13.064993 * d).mod(360.0) * RAD // Moon mean anomaly
        val f = (93.272 + 13.229350 * d).mod(360.0) * RAD  // Argument of latitude

        // Sun mean longitude & anomaly for lunar elongation (evection + variation)
        val gSun = (357.529 + 0.98560028 * d) * RAD
        val qSun = 280.459 + 0.98564736 * d
        val sunLonDeg = (qSun + 1.915 * sin(gSun) + 0.020 * sin(2 * gSun)).mod(360.0)
        val elongD = (lMean - sunLonDeg) * RAD

        val moonLonDeg = (
            lMean +
                6.289 * sin(m) +
                1.274 * sin(2 * elongD - m) +
                0.658 * sin(2 * elongD) -
                0.186 * sin(gSun) -
                0.114 * sin(2 * f)
            ).mod(360.0)
        val moonLatDeg = 5.128 * sin(f) + 0.280 * sin(m + f) - 0.277 * sin(f - m)

        val lon = moonLonDeg * RAD
        val lat = moonLatDeg * RAD
        val eps = (23.439 - 0.00000036 * d) * RAD

        val ra = atan2(sin(lon) * cos(eps) - kotlin.math.tan(lat) * sin(eps), cos(lon))
        val dec = asin(sin(lat) * cos(eps) + cos(lat) * sin(eps) * sin(lon))

        val geocentric = equatorialToHorizontal(d, ra, dec, latDeg, lonDeg)
        // Topocentric parallax correction (~0.951 deg horizontal parallax)
        val parallaxDeg = 0.951 * cos(geocentric.altitudeDeg * RAD)
        val topocentric = geocentric.copy(altitudeDeg = geocentric.altitudeDeg - parallaxDeg)
        val phaseAngle = (moonLonDeg - sunLonDeg).mod(360.0)

        return topocentric to phaseAngle
    }

    private fun equatorialToHorizontal(
        d: Double,
        raRad: Double,
        decRad: Double,
        latDeg: Double,
        lonDeg: Double
    ): CelestialPosition {
        val gmstDeg = (280.46061837 + 360.98564736629 * d).mod(360.0)
        val lstRad = (gmstDeg + lonDeg) * RAD
        val ha = lstRad - raRad
        val latRad = latDeg * RAD

        val sinAlt = sin(latRad) * sin(decRad) + cos(latRad) * cos(decRad) * cos(ha)
        val altRad = asin(sinAlt.coerceIn(-1.0, 1.0))

        // Azimuth clockwise from North (0=N, 90=E, 180=S, 270=W)
        val y = -sin(ha) * cos(decRad)
        val x = sin(decRad) * cos(latRad) - cos(decRad) * sin(latRad) * cos(ha)
        val azDeg = (atan2(y, x) * DEG).mod(360.0)

        return CelestialPosition(azimuthDeg = azDeg, altitudeDeg = altRad * DEG)
    }

    private fun findRiseAndSet(
        dayStartMillis: Long,
        horizonAltDeg: Double,
        compute: (Long) -> CelestialPosition
    ): Pair<RiseSetEvent?, RiseSetEvent?> {
        var rise: RiseSetEvent? = null
        var set: RiseSetEvent? = null
        val stepMinutes = 10
        var prevPos = compute(dayStartMillis)
        val cal = Calendar.getInstance()

        for (m in stepMinutes..1440 step stepMinutes) {
            val t = dayStartMillis + m * 60_000L
            val curPos = compute(t)
            if (prevPos.altitudeDeg < horizonAltDeg && curPos.altitudeDeg >= horizonAltDeg && rise == null) {
                val frac = (horizonAltDeg - prevPos.altitudeDeg) / (curPos.altitudeDeg - prevPos.altitudeDeg)
                val exactT = dayStartMillis + ((m - stepMinutes + frac * stepMinutes) * 60_000L).toLong()
                val exactPos = compute(exactT)
                cal.timeInMillis = exactT
                rise = RiseSetEvent(
                    timeText = String.format(
                        Locale.US,
                        "%02d:%02d",
                        cal.get(Calendar.HOUR_OF_DAY),
                        cal.get(Calendar.MINUTE)
                    ),
                    azimuthDeg = exactPos.azimuthDeg,
                    hourDecimal = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
                )
            }
            if (prevPos.altitudeDeg >= horizonAltDeg && curPos.altitudeDeg < horizonAltDeg && set == null) {
                val frac = (prevPos.altitudeDeg - horizonAltDeg) / (prevPos.altitudeDeg - curPos.altitudeDeg)
                val exactT = dayStartMillis + ((m - stepMinutes + frac * stepMinutes) * 60_000L).toLong()
                val exactPos = compute(exactT)
                cal.timeInMillis = exactT
                set = RiseSetEvent(
                    timeText = String.format(
                        Locale.US,
                        "%02d:%02d",
                        cal.get(Calendar.HOUR_OF_DAY),
                        cal.get(Calendar.MINUTE)
                    ),
                    azimuthDeg = exactPos.azimuthDeg,
                    hourDecimal = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
                )
            }
            prevPos = curPos
        }
        return rise to set
    }

    fun moonPhaseName(phaseAngleDeg: Double): String {
        val p = phaseAngleDeg.mod(360.0)
        return when {
            p < 22.5 || p >= 337.5 -> "新月 (朔)"
            p < 67.5 -> "娥眉月"
            p < 112.5 -> "上弦月"
            p < 157.5 -> "盈凸月"
            p < 202.5 -> "满月 (望)"
            p < 247.5 -> "亏凸月"
            p < 292.5 -> "下弦月"
            else -> "残月"
        }
    }

    fun azimuthToDirectionLabel(azDeg: Double): String {
        val dirs = arrayOf("正北", "东北", "正东", "东南", "正南", "西南", "正西", "西北")
        val idx = floor(((azDeg + 22.5).mod(360.0)) / 45.0).toInt().coerceIn(0, 7)
        return dirs[idx]
    }
}
