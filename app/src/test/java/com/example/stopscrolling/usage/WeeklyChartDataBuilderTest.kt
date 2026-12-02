package com.example.stopscrolling.usage

import com.example.stopscrolling.data.DailyUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WeeklyChartDataBuilderTest {

    private val zone = TimeZone.getTimeZone("Europe/Helsinki")

    private fun dayStart(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance(zone).apply {
            set(year, month, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun timeOf(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(zone).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun build_combinesArchivedDaysTodayLiveAndNoDataForMissingOrFutureDays() {
        // Week: Mon Nov 30, 2026 to Sun Dec 6, 2026. Now: Wed Dec 2 at 14:00.
        val monStart = dayStart(2026, Calendar.NOVEMBER, 30)
        val wedNoon = timeOf(2026, Calendar.DECEMBER, 2, 14, 0)

        val data = WeeklyChartDataBuilder.build(
            archivedDays = listOf(
                DailyUsage(monStart, 60 * 60_000L) // Mon archived
                // Tue missing -> no data
            ),
            todayLiveMillis = 120 * 60_000L, // Wed live (max)
            nowMillis = wedNoon,
            timeZone = zone
        )

        assertEquals(7, data.days.size)
        assertTrue(data.hasAnyData)
        assertEquals(2, data.recordedDaysCount)
        assertEquals(180 * 60_000L, data.totalRecordedMillis)
        assertEquals(120 * 60_000L, data.maxDayMillis)

        // Monday: archived 60m -> 0.5 of 120m
        val mon = data.days[0]
        assertEquals(WeekdaySlot.MONDAY, mon.weekday)
        assertEquals(60 * 60_000L, mon.totalMillis)
        assertEquals(0.5f, mon.barFraction, 0.0001f)
        assertFalse(mon.isToday)
        assertFalse(mon.isFuture)

        // Tuesday: missing archive -> null (no data, NOT 0)
        val tue = data.days[1]
        assertNull(tue.totalMillis)
        assertFalse(tue.hasData)
        assertEquals(0f, tue.barFraction, 0.0001f)
        assertFalse(tue.isToday)
        assertFalse(tue.isFuture)

        // Wednesday: today live 120m -> full bar (1.0)
        val wed = data.days[2]
        assertEquals(120 * 60_000L, wed.totalMillis)
        assertEquals(1.0f, wed.barFraction, 0.0001f)
        assertTrue(wed.isToday)
        assertFalse(wed.isFuture)

        // Thursday to Sunday: future days -> null (no data)
        for (i in 3..6) {
            assertNull(data.days[i].totalMillis)
            assertTrue(data.days[i].isFuture)
            assertFalse(data.days[i].isToday)
        }
    }

    @Test
    fun build_distinguishesRealZeroFromNoData() {
        val monStart = dayStart(2026, Calendar.NOVEMBER, 30)
        val wedNoon = timeOf(2026, Calendar.DECEMBER, 2, 12, 0)

        val data = WeeklyChartDataBuilder.build(
            archivedDays = listOf(
                DailyUsage(monStart, 0L) // Real 0 min archived
            ),
            todayLiveMillis = 30 * 60_000L,
            nowMillis = wedNoon,
            timeZone = zone
        )

        val mon = data.days[0]
        val tue = data.days[1]

        assertTrue(mon.hasData)
        assertEquals(0L, mon.totalMillis)
        assertEquals(0f, mon.barFraction, 0.0001f)

        assertFalse(tue.hasData)
        assertNull(tue.totalMillis)
        assertEquals(2, data.recordedDaysCount)
    }

    @Test
    fun build_todayUsesLiveValueEvenIfArchiveRowExistsForToday() {
        val wedStart = dayStart(2026, Calendar.DECEMBER, 2)
        val wedEvening = timeOf(2026, Calendar.DECEMBER, 2, 20, 0)

        val data = WeeklyChartDataBuilder.build(
            archivedDays = listOf(DailyUsage(wedStart, 5 * 60_000L)),
            todayLiveMillis = 45 * 60_000L,
            nowMillis = wedEvening,
            timeZone = zone
        )

        assertEquals(45 * 60_000L, data.days[2].totalMillis)
    }

    @Test
    fun build_whenNoArchivedDataAndTodayUnavailable_returnsNoDataState() {
        val monMorning = timeOf(2026, Calendar.NOVEMBER, 30, 8, 0)

        val data = WeeklyChartDataBuilder.build(
            archivedDays = emptyList(),
            todayLiveMillis = null,
            nowMillis = monMorning,
            timeZone = zone
        )

        assertEquals(7, data.days.size)
        assertFalse(data.hasAnyData)
        assertEquals(0, data.recordedDaysCount)
        assertEquals(0L, data.totalRecordedMillis)
        assertTrue(data.days.all { it.totalMillis == null })
    }

    @Test
    fun build_acrossDstTransitionWeek_keepsAllSevenDaysAtLocalMidnight() {
        // Week of Mon Oct 19, 2026 to Sun Oct 25, 2026 (DST fall-back in Europe/Helsinki on Oct 25).
        val sunEvening = timeOf(2026, Calendar.OCTOBER, 25, 20, 0)
        val satStart = dayStart(2026, Calendar.OCTOBER, 24)

        val data = WeeklyChartDataBuilder.build(
            archivedDays = listOf(DailyUsage(satStart, 50 * 60_000L)),
            todayLiveMillis = 25 * 60_000L,
            nowMillis = sunEvening,
            timeZone = zone
        )

        assertEquals(satStart, data.days[5].dayStartMillis)
        assertEquals(50 * 60_000L, data.days[5].totalMillis)
        assertEquals(dayStart(2026, Calendar.OCTOBER, 25), data.days[6].dayStartMillis)
        assertTrue(data.days[6].isToday)
        assertEquals(25 * 60_000L, data.days[6].totalMillis)
    }
}