package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlarmScheduler
import com.example.lunar.LunarCalendarHelper
import com.example.ui.theme.isNightTimeByClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Chinese brand`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("天枢时钟", appName)
    }

    @Test
    fun `lunar calendar resolves 2026 spring festival accurately`() {
        // 2026-02-17 is Lunar 正月初一 (丙午年 马年)
        val info = LunarCalendarHelper.getLunarInfo(2026, 2, 17)
        assertEquals(1, info.lunarMonth)
        assertEquals(1, info.lunarDay)
        assertEquals("春节", info.festival)
        assertEquals("丙午", info.yearGanZhi)
        assertEquals("马", info.zodiac)
    }

    @Test
    fun `time based theme switches day and night`() {
        assertFalse(isNightTimeByClock(6))
        assertFalse(isNightTimeByClock(12))
        assertFalse(isNightTimeByClock(17))
        assertTrue(isNightTimeByClock(18))
        assertTrue(isNightTimeByClock(23))
        assertTrue(isNightTimeByClock(5))
    }

    @Test
    fun `alarm scheduler computes future trigger`() {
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
}
