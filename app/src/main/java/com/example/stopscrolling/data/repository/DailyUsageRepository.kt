package com.example.stopscrolling.data.repository

import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.data.DailyUsageDao
import com.example.stopscrolling.usage.MonthBoundary
import com.example.stopscrolling.usage.WeekBoundary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.TimeZone

interface DailyUsageRepository {
    suspend fun getByDayStart(dayStartMillis: Long): DailyUsage?
    suspend fun save(dailyUsage: DailyUsage)
    suspend fun getAll(): List<DailyUsage>
    suspend fun getUsageInRange(startMillis: Long, endMillis: Long): List<DailyUsage>
    suspend fun getUsageForWeek(nowMillis: Long = System.currentTimeMillis()): List<DailyUsage>
    suspend fun getUsageForMonth(nowMillis: Long = System.currentTimeMillis()): List<DailyUsage>
}

class RoomDailyUsageRepository(
    private val dao: DailyUsageDao,
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : DailyUsageRepository {

    override suspend fun getByDayStart(dayStartMillis: Long): DailyUsage? =
        withContext(ioDispatcher) {
            dao.getByDayStart(dayStartMillis)
        }

    override suspend fun save(dailyUsage: DailyUsage) =
        withContext(ioDispatcher) {
            dao.upsert(dailyUsage)
        }

    override suspend fun getAll(): List<DailyUsage> =
        withContext(ioDispatcher) {
            dao.getAll()
        }

    override suspend fun getUsageInRange(
        startMillis: Long,
        endMillis: Long
    ): List<DailyUsage> = withContext(ioDispatcher) {
        if (endMillis <= startMillis) {
            emptyList()
        } else {
            dao.getUsageInRange(startMillis, endMillis)
        }
    }

    override suspend fun getUsageForWeek(nowMillis: Long): List<DailyUsage> {
        val zone = timeZoneProvider()
        val weekStart = WeekBoundary.startOfWeekMillis(nowMillis, zone)
        val nextWeekStart = WeekBoundary.startOfNextWeekMillis(nowMillis, zone)
        return getUsageInRange(weekStart, nextWeekStart)
    }

    override suspend fun getUsageForMonth(nowMillis: Long): List<DailyUsage> {
        val zone = timeZoneProvider()
        val monthStart = MonthBoundary.startOfMonthMillis(nowMillis, zone)
        val nextMonthStart = MonthBoundary.startOfNextMonthMillis(nowMillis, zone)
        return getUsageInRange(monthStart, nextMonthStart)
    }
}