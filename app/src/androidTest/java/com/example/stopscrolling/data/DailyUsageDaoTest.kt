package com.example.stopscrolling.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.stopscrolling.data.repository.RoomDailyUsageRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
class DailyUsageDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: DailyUsageDao
    private lateinit var repository: RoomDailyUsageRepository
    private val utc = TimeZone.getTimeZone("UTC")

    private fun dayStart(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(year, month, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Before
    fun setup() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).build()
        dao = database.dailyUsageDao()
        repository = RoomDailyUsageRepository(
            dao = dao,
            timeZoneProvider = { utc }
        )
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun getUsageInRange_respectsHalfOpenBoundsAndChronologicalOrder() = runBlocking {
        val day1 = DailyUsage(dayStart(2026, Calendar.DECEMBER, 1), 10 * 60_000L)
        val day2 = DailyUsage(dayStart(2026, Calendar.DECEMBER, 2), 20 * 60_000L)
        val day3 = DailyUsage(dayStart(2026, Calendar.DECEMBER, 3), 30 * 60_000L)

        dao.upsert(day3)
        dao.upsert(day1)
        dao.upsert(day2)

        val result = dao.getUsageInRange(
            startMillis = day1.dayStartMillis,
            endMillis = day3.dayStartMillis
        )

        assertEquals(listOf(day1, day2), result)
    }

    @Test
    fun repository_getUsageForWeekAndMonth_queriesRoomCorrectly() = runBlocking {
        val nov30 = DailyUsage(dayStart(2026, Calendar.NOVEMBER, 30), 45 * 60_000L) // Monday
        val dec1 = DailyUsage(dayStart(2026, Calendar.DECEMBER, 1), 60 * 60_000L)   // Tuesday
        val dec10 = DailyUsage(dayStart(2026, Calendar.DECEMBER, 10), 90 * 60_000L) // Next week

        repository.save(nov30)
        repository.save(dec1)
        repository.save(dec10)

        val dec2Noon = dayStart(2026, Calendar.DECEMBER, 2) + 12 * 60 * 60_000L

        assertEquals(listOf(nov30, dec1), repository.getUsageForWeek(dec2Noon))
        assertEquals(listOf(dec1, dec10), repository.getUsageForMonth(dec2Noon))
    }
}