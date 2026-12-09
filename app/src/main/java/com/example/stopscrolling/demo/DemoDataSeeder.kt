package com.example.stopscrolling.demo

import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.data.repository.AppGroupRepository
import com.example.stopscrolling.data.repository.DailyUsageRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.TimeZone

/** What [DemoDataSeeder.seed] did. */
data class DemoSeedResult(
    /** Finished days that were saved (they replace the real days with the same date). */
    val daysSaved: Int,
    /** Groups that were created. */
    val groupsCreated: Int,
    /** Sample groups that were not touched, because a group with this name already exists. */
    val groupsAlreadyThere: Int,
    /** False when there is still no group: the streak card then asks to create one. */
    val hasAnyGroup: Boolean
)

/**
 * Puts the sample data of [DemoDataGenerator] in the app, for the live demo (PC-06).
 *
 * - The finished days are saved in the daily usage table. A day that already exists is
 *   replaced, so running it again always gives the same history. Nothing is deleted.
 * - The sample groups are created only if no group has the same name, and only with apps
 *   that are installed on this phone. A group of the user is never changed.
 * - If the phone has no sample app and no group at all, one group with the first installed
 *   apps is created, so that the streak card has a group to show.
 *
 * [installedPackages] gives the package names of the apps that can be opened, in the order of
 * their names, without this app. It is called on [ioDispatcher].
 */
class DemoDataSeeder(
    private val dailyUsageRepository: DailyUsageRepository,
    private val appGroupRepository: AppGroupRepository,
    private val installedPackages: () -> List<String>,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun seed(): DemoSeedResult {
        val days = DemoDataGenerator.dailyUsage(clock(), timeZoneProvider())
        days.forEach { dailyUsageRepository.save(it) }

        val installed = withContext(ioDispatcher) { installedPackages() }
        val installedSet = installed.toSet()

        val existingNames = appGroupRepository.observeGroups().first()
            .map { it.group.name }
            .toSet()

        var created = 0
        var alreadyThere = 0

        for (sample in DemoDataGenerator.groups) {
            if (sample.name in existingNames) {
                alreadyThere++
                continue
            }

            val packages = sample.candidatePackages.filter { it in installedSet }
            if (packages.isEmpty()) continue

            appGroupRepository.createGroup(
                name = sample.name,
                packageNames = packages,
                timeLimit = sample.timeLimitMinutes,
                limitType = sample.limitType,
                weeklyLimit = sample.weeklyLimitMinutes
            )
            created++
        }

        val hasGroup = existingNames.isNotEmpty() || created > 0

        // Nothing to show on the dashboard: use the first apps of the phone
        if (!hasGroup && installed.isNotEmpty()) {
            appGroupRepository.createGroup(
                name = DemoDataGenerator.FALLBACK_GROUP_NAME,
                packageNames = installed.take(FALLBACK_APP_COUNT),
                timeLimit = FALLBACK_LIMIT_MINUTES,
                limitType = LimitType.SOFT
            )
            created++
        }

        return DemoSeedResult(
            daysSaved = days.size,
            groupsCreated = created,
            groupsAlreadyThere = alreadyThere,
            hasAnyGroup = hasGroup || created > 0
        )
    }

    private companion object {
        const val FALLBACK_APP_COUNT = 3
        const val FALLBACK_LIMIT_MINUTES = 60
    }
}
