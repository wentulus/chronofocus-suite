package com.example

import com.example.alarm.AlarmScheduler
import com.example.lunar.AstronomyCalculator
import com.example.lunar.LunarCalendarHelper
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.isNightTimeByClock
import com.example.ui.theme.resolveIsDark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {

    @Test
    fun solarTermCalculationMatchesKnownDates() {
        assertEquals("立春", LunarCalendarHelper.getSolarTermForDate(2026, 2, 4))
        assertEquals("清明", LunarCalendarHelper.getSolarTermForDate(2026, 4, 5))
        assertEquals("冬至", LunarCalendarHelper.getSolarTermForDate(2026, 12, 22))
    }

    @Test
    fun timeBasedThemeSwitchesDayAndNight() {
        assertFalse(isNightTimeByClock(6))
        assertFalse(isNightTimeByClock(12))
        assertFalse(isNightTimeByClock(17))
        assertTrue(isNightTimeByClock(18))
        assertTrue(isNightTimeByClock(23))
        assertTrue(isNightTimeByClock(5))

        assertTrue(resolveIsDark(AppearanceMode.DARK, 12))
        assertFalse(resolveIsDark(AppearanceMode.LIGHT, 23))
        assertTrue(resolveIsDark(AppearanceMode.AUTO, 20))
        assertFalse(resolveIsDark(AppearanceMode.AUTO, 10))
    }

    @Test
    fun alarmSchedulerComputesFutureTrigger() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 2, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val next = AlarmScheduler.computeNextAlarmTriggerMillis(
            hour = 7,
            minute = 30,
            repeatDaysMask = 0,
            nowMillis = nowCal.timeInMillis
        )
        assertTrue(next > nowCal.timeInMillis)
    }

    @Test
    fun astronomySnapshotComputesSunAndMoonAndPhaseName() {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
            set(2026, Calendar.JUNE, 21, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val snapshot = AstronomyCalculator.computeSnapshot(
            latitude = 39.9042,
            longitude = 116.4074,
            timeMillis = cal.timeInMillis
        )
        assertTrue(snapshot.sunPos.altitudeDeg > 40.0)
        assertTrue(snapshot.sunPos.azimuthDeg in 0.0..360.0)
        assertTrue(snapshot.moonPos.azimuthDeg in 0.0..360.0)
        assertEquals(97, snapshot.sunOrbitPoints.size)
        assertEquals(97, snapshot.moonOrbitPoints.size)
        assertEquals("满月 (望)", AstronomyCalculator.moonPhaseName(180.0))
        assertEquals("新月 (朔)", AstronomyCalculator.moonPhaseName(0.0))
    }

    @Test
    fun azimuthFollowsNorthClockwiseConventionAcrossSeasonsAndHemispheres() {
        // 1. Vernal Equinox 2026-03-20 at Beijing (39.9N, 116.4E)
        val eqCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
            set(2026, Calendar.MARCH, 20, 12, 22, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val eqSnap = AstronomyCalculator.computeSnapshot(39.9042, 116.4074, eqCal.timeInMillis)
        assertEquals(180.0, eqSnap.sunPos.azimuthDeg, 3.0) // Solar noon due South
        assertEquals(90.0, eqSnap.sunrise!!.azimuthDeg, 2.0) // Equinox sunrise due East
        assertEquals(270.0, eqSnap.sunset!!.azimuthDeg, 2.0) // Equinox sunset due West

        // 2. Summer Solstice 2026-06-21 at Beijing: NE sunrise (~59 deg), NW sunset (~301 deg)
        val sumCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
            set(2026, Calendar.JUNE, 21, 12, 16, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sumSnap = AstronomyCalculator.computeSnapshot(39.9042, 116.4074, sumCal.timeInMillis)
        assertTrue(sumSnap.sunrise!!.azimuthDeg in 55.0..65.0)
        assertTrue(sumSnap.sunset!!.azimuthDeg in 295.0..305.0)

        // 3. Southern Hemisphere (Sydney -33.87, 151.21) at solar noon (~13:02 AEDT due to DST): Sun is due North
        val sydCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Australia/Sydney")).apply {
            set(2026, Calendar.MARCH, 20, 13, 2, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sydSnap = AstronomyCalculator.computeSnapshot(-33.8688, 151.2093, sydCal.timeInMillis)
        val distFromNorth = minOf(sydSnap.sunPos.azimuthDeg, 360.0 - sydSnap.sunPos.azimuthDeg)
        assertTrue("Expected noon sun due North in Sydney, got ${sydSnap.sunPos.azimuthDeg}", distFromNorth < 5.0)
    }
}
