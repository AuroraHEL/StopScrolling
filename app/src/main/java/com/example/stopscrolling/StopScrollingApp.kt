package com.example.stopscrolling

import android.app.Application
import com.example.stopscrolling.data.AppDatabase
import com.example.stopscrolling.data.repository.AppGroupRepository
import com.example.stopscrolling.data.repository.AppGroupRepositoryImpl
import com.example.stopscrolling.data.repository.CapabilityPreferencesRepository
import com.example.stopscrolling.data.repository.CapabilityPreferencesRepositoryImpl
import com.example.stopscrolling.data.repository.DailyUsageRepository
import com.example.stopscrolling.friendrequest.IncomingUnlockRequestRepository
import com.example.stopscrolling.data.repository.InstalledAppsRepository
import com.example.stopscrolling.data.repository.RoomDailyUsageRepository
import com.example.stopscrolling.data.repository.RoomTimeExtensionRepository
import com.example.stopscrolling.data.repository.TimeExtensionRepository
import com.example.stopscrolling.data.repository.TrustedPartnerRepository
import com.example.stopscrolling.data.repository.TrustedPartnerRepositoryImpl
import com.example.stopscrolling.notification.NotificationChannels
import com.example.stopscrolling.usage.AppUsageBreakdownProvider
import com.example.stopscrolling.usage.DailyUsageArchiver
import com.example.stopscrolling.usage.DailyUsageProvider
import kotlinx.coroutines.flow.first

class StopScrollingApp : Application() {

    private val database: AppDatabase by lazy {
        AppDatabase.getInstance(this)
    }

    val appGroupRepository: AppGroupRepository by lazy {
        AppGroupRepositoryImpl(database)
    }

    val installedAppsRepository: InstalledAppsRepository by lazy {
        InstalledAppsRepository(this)
    }

    val extensionRepository: TimeExtensionRepository by lazy {
        RoomTimeExtensionRepository(database.timeExtensionDao())
    }

    val dailyUsageRepository: DailyUsageRepository by lazy {
        RoomDailyUsageRepository(database.dailyUsageDao())
    }

    // US-24: the requests of friends that wait for the answer of the user (partner phone)
    val incomingUnlockRequestRepository: IncomingUnlockRequestRepository by lazy {
        IncomingUnlockRequestRepository()
    }

    val dailyUsageProvider: DailyUsageProvider by lazy {
        DailyUsageProvider(this)
    }

    val appUsageBreakdownProvider: AppUsageBreakdownProvider by lazy {
        AppUsageBreakdownProvider(this, dailyUsageProvider)
    }

    val dailyUsageArchiver: DailyUsageArchiver by lazy {
        DailyUsageArchiver(
            repository = dailyUsageRepository,
            hasPermission = { hasUsageStatsPermission(this) },
            computeRangeTotalMillis = { startMillis, endMillis ->
                dailyUsageProvider.getTotalUsageMillisForRange(startMillis, endMillis)
            },
            // US-31: usage of the apps that are in a group.
            // No group yet means "unknown" (null), which is not the same as 0 minutes.
            computeRangeRegulatedMillis = { startMillis, endMillis ->
                val regulatedPackages = appGroupRepository.observeGroups().first()
                    .flatMap { item -> item.apps.map { it.packageName } }
                    .toSet()

                if (regulatedPackages.isEmpty()) {
                    null
                } else {
                    dailyUsageProvider.getRegulatedUsageMillisForRange(
                        startMillis,
                        endMillis,
                        regulatedPackages
                    )
                }
            }
        )
    }

    // US-03: Capability preferences repository
    val capabilityPreferencesRepository: CapabilityPreferencesRepository by lazy {
        CapabilityPreferencesRepositoryImpl(this)
    }

    // US-26: the trusted partner for the unlock requests
    val trustedPartnerRepository: TrustedPartnerRepository by lazy {
        TrustedPartnerRepositoryImpl(this)
    }

    override fun onCreate() {
        super.onCreate()

        NotificationChannels.createHardLimitWarningChannel(this)
    }
}