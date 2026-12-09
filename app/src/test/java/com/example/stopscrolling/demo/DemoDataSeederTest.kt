package com.example.stopscrolling.demo

import com.example.stopscrolling.data.AppGroup
import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.data.GroupApp
import com.example.stopscrolling.data.GroupWithApps
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.data.PendingGroupChange
import com.example.stopscrolling.data.repository.AppGroupRepository
import com.example.stopscrolling.data.repository.DailyUsageRepository
import com.example.stopscrolling.usage.StreakCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** PC-06: putting the sample data in the app without touching the data of the user. */
class DemoDataSeederTest {

    private val zone = TimeZone.getTimeZone("Europe/Helsinki")
    private val now = Calendar.getInstance(zone).apply {
        set(2026, Calendar.DECEMBER, 10, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val usage = FakeDailyUsageRepository()
    private val groups = FakeGroupRepository()

    private fun seeder(installed: List<String>) = DemoDataSeeder(
        dailyUsageRepository = usage,
        appGroupRepository = groups,
        installedPackages = { installed },
        clock = { now },
        timeZoneProvider = { zone },
        ioDispatcher = Dispatchers.Unconfined
    )

    // ---------- Usage history ----------

    @Test
    fun seed_savesTheHistory_andTheStreakIsTheExpectedOne() = runBlocking {
        val result = seeder(emptyList()).seed()

        assertEquals(DemoDataGenerator.HISTORY_DAYS - 1, result.daysSaved)
        assertEquals(result.daysSaved, usage.records.size)
        assertEquals(
            DemoDataGenerator.EXPECTED_STREAK,
            StreakCalculator.currentStreak(usage.getAll(), now, zone)
        )
    }

    @Test
    fun seed_twice_givesTheSameHistory() = runBlocking {
        seeder(emptyList()).seed()
        val first = usage.getAll()

        seeder(emptyList()).seed()

        assertEquals(first, usage.getAll())
    }

    @Test
    fun seed_replacesARealDayWithTheSameDate_andKeepsOtherDays() = runBlocking {
        val expected = DemoDataGenerator.dailyUsage(now, zone)
        val yesterday = expected.maxOf { it.dayStartMillis }
        // A real archived day: yesterday, with other values
        usage.save(DailyUsage(yesterday, totalMillis = 1L, regulatedMillis = 1L))
        // A day that is not part of the demo history (the future)
        val future = DailyUsage(now + 10 * 24 * 3_600_000L, totalMillis = 5L)
        usage.save(future)

        seeder(emptyList()).seed()

        assertEquals(expected.first { it.dayStartMillis == yesterday }, usage.getByDayStart(yesterday))
        assertEquals(future, usage.getByDayStart(future.dayStartMillis))
    }

    // ---------- Groups ----------

    @Test
    fun seed_createsTheSampleGroupsWithTheInstalledApps() = runBlocking {
        val installed = listOf("com.example.other", "com.instagram.android", "com.google.android.youtube")

        val result = seeder(installed).seed()

        assertEquals(2, result.groupsCreated)
        assertEquals(0, result.groupsAlreadyThere)
        assertTrue(result.hasAnyGroup)

        val social = groups.created.first { it.name == "Social Media" }
        assertEquals(listOf("com.instagram.android"), social.packageNames)
        assertEquals(30, social.timeLimit)
        assertEquals(LimitType.HARD, social.limitType)
        assertEquals(150, social.weeklyLimit)

        val video = groups.created.first { it.name == "Video & Streaming" }
        assertEquals(listOf("com.google.android.youtube"), video.packageNames)
        assertEquals(LimitType.SOFT, video.limitType)
    }

    @Test
    fun seed_usesOnlyTheInstalledAppsOfAGroup() = runBlocking {
        val installed = listOf("com.instagram.android", "com.snapchat.android", "com.not.in.the.list")

        seeder(installed).seed()

        assertEquals(
            listOf("com.instagram.android", "com.snapchat.android"),
            groups.created.first { it.name == "Social Media" }.packageNames
        )
    }

    @Test
    fun seed_skipsAGroupWithoutAnyInstalledApp() = runBlocking {
        val result = seeder(listOf("com.instagram.android")).seed()

        assertEquals(1, result.groupsCreated)
        assertEquals(listOf("Social Media"), groups.created.map { it.name })
    }

    @Test
    fun seed_neverTouchesAGroupThatAlreadyHasTheSameName() = runBlocking {
        groups.addExisting("Social Media")

        val result = seeder(listOf("com.instagram.android", "com.google.android.youtube")).seed()

        assertEquals(1, result.groupsAlreadyThere)
        assertEquals(listOf("Video & Streaming"), groups.created.map { it.name })
    }

    @Test
    fun seed_twice_doesNotCreateTheGroupsAgain() = runBlocking {
        val installed = listOf("com.instagram.android", "com.google.android.youtube")

        seeder(installed).seed()
        val second = seeder(installed).seed()

        assertEquals(0, second.groupsCreated)
        assertEquals(2, second.groupsAlreadyThere)
        assertEquals(2, groups.created.size)
    }

    @Test
    fun seed_withoutSampleAppsButWithAGroupOfTheUser_createsNoGroup() = runBlocking {
        groups.addExisting("My group")

        val result = seeder(listOf("com.a", "com.b", "com.c", "com.d")).seed()

        assertEquals(0, result.groupsCreated)
        assertTrue(result.hasAnyGroup)
        assertTrue(groups.created.isEmpty())
    }

    @Test
    fun seed_withoutSampleAppsAndWithoutGroup_usesTheFirstInstalledApps() = runBlocking {
        val result = seeder(listOf("com.a", "com.b", "com.c", "com.d")).seed()

        assertEquals(1, result.groupsCreated)
        assertTrue(result.hasAnyGroup)
        val fallback = groups.created.single()
        assertEquals(DemoDataGenerator.FALLBACK_GROUP_NAME, fallback.name)
        assertEquals(listOf("com.a", "com.b", "com.c"), fallback.packageNames)
        assertEquals(LimitType.SOFT, fallback.limitType)
    }

    @Test
    fun seed_withNoAppAtAll_createsNoGroup_andSaysSo() = runBlocking {
        val result = seeder(emptyList()).seed()

        assertEquals(0, result.groupsCreated)
        assertFalse(result.hasAnyGroup)
        // The history is saved anyway
        assertTrue(result.daysSaved > 0)
    }

    // ---------- Fakes ----------

    private class FakeDailyUsageRepository : DailyUsageRepository {
        val records = mutableMapOf<Long, DailyUsage>()

        override suspend fun getByDayStart(dayStartMillis: Long): DailyUsage? =
            records[dayStartMillis]

        override suspend fun save(dailyUsage: DailyUsage) {
            records[dailyUsage.dayStartMillis] = dailyUsage
        }

        override suspend fun getAll(): List<DailyUsage> =
            records.values.sortedByDescending { it.dayStartMillis }

        override suspend fun getUsageInRange(startMillis: Long, endMillis: Long): List<DailyUsage> =
            records.values
                .filter { it.dayStartMillis in startMillis until endMillis }
                .sortedBy { it.dayStartMillis }

        override suspend fun getUsageForWeek(nowMillis: Long): List<DailyUsage> = emptyList()

        override suspend fun getUsageForMonth(nowMillis: Long): List<DailyUsage> = emptyList()
    }

    private class CreatedGroup(
        val name: String,
        val packageNames: List<String>,
        val timeLimit: Int,
        val limitType: LimitType,
        val weeklyLimit: Int
    )

    private class FakeGroupRepository : AppGroupRepository {
        private val groupsFlow = MutableStateFlow<List<GroupWithApps>>(emptyList())
        val created = mutableListOf<CreatedGroup>()

        fun addExisting(name: String) {
            val id = groupsFlow.value.size + 1
            groupsFlow.value = groupsFlow.value + GroupWithApps(
                group = AppGroup(id = id, name = name),
                apps = emptyList<GroupApp>()
            )
        }

        override fun observeGroups() = groupsFlow

        override fun observePendingChanges() = MutableStateFlow<List<PendingGroupChange>>(emptyList())

        override suspend fun createGroup(
            name: String,
            packageNames: List<String>,
            timeLimit: Int,
            limitType: LimitType,
            weeklyLimit: Int
        ): Int {
            created.add(CreatedGroup(name, packageNames, timeLimit, limitType, weeklyLimit))
            // The group exists from now on, as in the real repository
            addExisting(name)
            return groupsFlow.value.size
        }

        override suspend fun updateLimit(groupId: Int, timeLimit: Int, limitType: LimitType) = false

        override suspend fun updateGroup(
            groupId: Int,
            name: String,
            packageNames: List<String>,
            timeLimit: Int,
            limitType: LimitType
        ) = false

        override suspend fun deleteGroup(groupId: Int) = false

        override suspend fun processDueChanges(nowMillis: Long) = 0

        override suspend fun updateLimits(
            groupId: Int,
            timeLimit: Int,
            limitType: LimitType,
            weeklyLimit: Int
        ) = false

        override suspend fun applyDuePendingChanges() = 0
    }
}
