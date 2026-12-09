package com.example.stopscrolling.usage

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.compose.runtime.remember
import com.example.stopscrolling.pedometer.AndroidStepCounterListener
import com.example.stopscrolling.ui.walkingchallenge.WalkingChallengeContainer
import com.example.stopscrolling.ui.walkingchallenge.WalkingChallengeViewModel
import com.example.stopscrolling.MainActivity
import com.example.stopscrolling.StopScrollingApp
import com.example.stopscrolling.challenge.ChallengeRegistry
import com.example.stopscrolling.challenge.ChallengeType
import com.example.stopscrolling.data.CapabilityPreferences
import com.example.stopscrolling.hasUsageStatsPermission
import com.example.stopscrolling.overlay.OverlayManager
import com.example.stopscrolling.permission.AndroidChallengePermissionChecker
import com.example.stopscrolling.ui.overlay.OverlayContent
import com.example.stopscrolling.ui.overlay.OverlayRequest
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import com.example.stopscrolling.ui.mathquiz.MathQuizDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.example.stopscrolling.notification.HardLimitWarningNotifier
import com.example.stopscrolling.data.LimitType
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.stopscrolling.bluetooth.AndroidRfcommConnector
import com.example.stopscrolling.bluetooth.RfcommClient
import com.example.stopscrolling.data.TrustedPartner
import com.example.stopscrolling.friendrequest.FriendUnlockRequestManager
import com.example.stopscrolling.friendrequest.RfcommFriendUnlockTransport
import com.example.stopscrolling.permission.BluetoothPermissionChecker
import com.example.stopscrolling.ui.friendrequest.FriendUnlockContainer
import com.example.stopscrolling.ui.friendrequest.FriendUnlockViewModel

/*
 * Foreground service that checks which app is on the screen.
 *
 * It tracks usage, evaluates limits, and shows the hard
 * or soft overlay when a limit is reached.
 *
 * US-09: Processes pending group deletions and app removals.
 * US-15: Applies pending hard limit changes.
 */
class UsageMonitorService : Service() {

    private val serviceScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var monitorJob: Job? = null

    private lateinit var tracker: UsageTracker

    private val detector = ForegroundAppDetector()

    private val appGroupRepository by lazy {
        (application as StopScrollingApp).appGroupRepository
    }

    private val warningStore by lazy {
        HardLimitWarningStore(this)
    }

    private val warningNotifier by lazy {
        HardLimitWarningNotifier(this)
    }

    // The groups come from the database, through the repository of the app
    private val groupLookup: RegulatedGroupLookup by lazy {
        RoomRegulatedGroupLookup(
            appGroupRepository::observeGroups
        )
    }

    private val extensionLookup: ExtensionLookup by lazy {
        (application as StopScrollingApp).extensionRepository
    }

    private val dailyUsageArchiver by lazy {
        (application as StopScrollingApp).dailyUsageArchiver
    }

    private val overlayManager by lazy {
        OverlayManager(this)
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    // Prevent simultaneous pending change processing.
    private val pendingChangesMutex = Mutex()

    // US-09 and US-15: Process pending changes at midnight.
    private val dateChangeReceiver = DateChangeReceiver {
        serviceScope.launch {
            processPendingChanges()
        }
    }

    @Volatile
    private var currentGroups: List<RegulatedGroup> = emptyList()

    @Volatile
    private var currentPackageName: String? = null

    private var shownRequest: OverlayRequest? = null

    override fun onCreate() {
        super.onCreate()

        tracker = UsageTracker(this)

        createNotificationChannel()

        dateChangeReceiver.register(this)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        startForeground(
            NOTIFICATION_ID,
            buildNotification(DEFAULT_TEXT)
        )

        if (!hasUsageStatsPermission(this)) {

            Log.w(
                TAG,
                "Usage access is not granted: the service stops"
            )

            stopSelf()

            return START_NOT_STICKY
        }

        if (monitorJob == null) {
            monitorJob = serviceScope.launch {
                monitorLoop()
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {

        dateChangeReceiver.unregister(this)

        serviceScope.cancel()

        hideOverlayNow()

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------- Checking the active app ----------

    private suspend fun monitorLoop() {

        val powerManager =
            getSystemService(Context.POWER_SERVICE) as PowerManager

        var lastEventTime = System.currentTimeMillis()

        // US-09 and US-15:
        // Process overdue changes at service startup.
        processPendingChanges()

        // Restore the foreground app after service restart.
        try {

            val lastEvent = tracker
                .readForegroundEvents(
                    lastEventTime - STARTUP_LOOKBACK_MS,
                    lastEventTime
                )
                .lastOrNull()

            if (lastEvent != null && lastEvent.isResumed) {

                detector.process(listOf(lastEvent))

                handleOpenedApp(lastEvent.packageName)
            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            Log.e(
                TAG,
                "Cannot find the app on the screen at startup",
                e
            )
        }

        var nextLimitCheckAt = 0L

        // Periodic fallback for pending changes.
        var nextPendingCheckAt =
            System.currentTimeMillis() + PENDING_CHECK_INTERVAL_MS

        while (true) {

            try {

                val now = System.currentTimeMillis()

                // US-09 and US-15:
                // Check pending changes periodically.
                if (now >= nextPendingCheckAt) {

                    processPendingChanges()

                    nextPendingCheckAt =
                        now + PENDING_CHECK_INTERVAL_MS
                }

                val newEvents = tracker
                    .readForegroundEvents(lastEventTime, now)
                    .filter {
                        it.timestamp > lastEventTime
                    }

                if (newEvents.isNotEmpty()) {

                    lastEventTime = newEvents.last().timestamp

                    for (packageName in detector.process(newEvents)) {

                        handleOpenedApp(packageName)

                        nextLimitCheckAt = 0L
                    }
                }

                if (now >= nextLimitCheckAt) {

                    nextLimitCheckAt = now + checkLimits()
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                Log.e(
                    TAG,
                    "Error while checking the active app",
                    e
                )
            }

            val waitTime =
                if (powerManager.isInteractive) {
                    POLL_SCREEN_ON_MS
                } else {
                    POLL_SCREEN_OFF_MS
                }

            delay(waitTime)
        }
    }

    // ---------- Pending changes (US-09 and US-15) ----------

    private suspend fun processPendingChanges() {

        pendingChangesMutex.withLock {

            try {

                // US-09:
                // Execute scheduled group deletions and app removals.
                val processedGroupChanges =
                    appGroupRepository.processDueChanges(
                        System.currentTimeMillis()
                    )

                // US-15:
                // Apply scheduled hard limit changes.
                val processedLimitChanges =
                    appGroupRepository.applyDuePendingChanges()

                if (
                    processedGroupChanges > 0 ||
                    processedLimitChanges > 0
                ) {

                    Log.d(
                        TAG,
                        "Processed $processedGroupChanges pending group changes " +
                                "and $processedLimitChanges pending limit changes"
                    )

                    // Refresh the groups of the current app.
                    refreshCurrentGroups()

                    // Re-evaluate the overlay after changes.
                    checkLimits()
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                Log.e(
                    TAG,
                    "Cannot process pending changes",
                    e
                )
            }

            // US-27: Archive any unarchived finished days (at midnight or after multi-day downtime).
            try {
                val archivedCount = dailyUsageArchiver.archiveMissingDaysIfNeeded()
                if (archivedCount > 0) {
                    Log.d(TAG, "Archived $archivedCount finished day(s) of usage into Room")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cannot archive previous days' usage", e)
            }
        }
    }

    // Refresh groups so that deletions, app removals,
    // and new limits are reflected immediately.
    private suspend fun refreshCurrentGroups() {

        val packageName = currentPackageName

        if (packageName == null) {

            currentGroups = emptyList()

            updateNotification(DEFAULT_TEXT)

            return
        }

        val groups = groupLookup.findGroupsOf(packageName)

        // The foreground app may have changed during the lookup.
        if (currentPackageName != packageName) return

        currentGroups = groups

        if (groups.isEmpty()) {

            updateNotification(DEFAULT_TEXT)

        } else {

            updateNotification(
                "Regulated app opened: $packageName"
            )
        }
    }

    private suspend fun handleOpenedApp(
        packageName: String
    ) {

        currentPackageName = packageName

        val groups = groupLookup.findGroupsOf(packageName)

        if (currentPackageName != packageName) return

        currentGroups = groups

        if (groups.isEmpty()) {

            updateNotification(DEFAULT_TEXT)

            return
        }

        updateNotification(
            "Regulated app opened: $packageName"
        )

        for (group in groups) {

            val usageToday =
                tracker.getTodayUsageForPackages(
                    group.packageNames
                )

            Log.d(
                TAG,
                "Regulated app opened: $packageName " +
                        "(group ${group.groupId}), " +
                        "usage today: ${usageToday / 1000} s"
            )

            UsageMonitorEvents.publish(
                RegulatedAppOpened(
                    packageName,
                    group.groupId,
                    usageToday
                )
            )
        }
    }

    // ---------- Limits and overlay ----------

    private suspend fun checkLimits(): Long {

        val groups = currentGroups

        if (groups.isEmpty()) {

            withContext(Dispatchers.Main) {
                hideOverlayNow()
            }

            return LimitEvaluator.SLOW_CHECK_MILLIS
        }

        val states = groups.map { group ->
            // US-13: the weekly values are read only if the group has a weekly limit
            // (the past days of the week come from a cache refreshed once per minute)
            val hasWeeklyLimit = group.weeklyLimitMinutes > 0
            GroupLimitState(
                group = group,
                usedMillis = tracker.getTodayUsageForPackages(group.packageNames),
                extraMinutes = extensionLookup.extraMinutesToday(group.groupId),
                weeklyUsedMillis = if (hasWeeklyLimit) {
                    tracker.getWeekUsageForPackages(group.packageNames)
                } else {
                    0L
                },
                weeklyExtraMinutes = if (hasWeeklyLimit) {
                    extensionLookup.extraMinutesThisWeek(group.groupId)
                } else {
                    0
                }
            )
        }

        val result = LimitEvaluator.evaluate(states)

        val decision = result.decision
        // US-16: Send a warning when a daily hard limit
        // has five minutes or less remaining.
        checkHardLimitWarnings(states)

        // US-03: read before going to the main thread, so that showing
        // the overlay stays one step that nothing can interrupt
        val availableChallenges =
            if (decision != null && decision.group.limitType == LimitType.SOFT) {
                loadAvailableChallenges()
            } else {
                emptyList()
            }

        // US-23: read trusted partner and Bluetooth permission off the main thread
        val trustedPartner =
            if (decision != null && decision.group.limitType == LimitType.SOFT) {
                loadTrustedPartnerForOverlay()
            } else {
                null
            }

        withContext(Dispatchers.Main) {

            if (decision == null) {

                hideOverlayNow()

            } else {

                showOverlayNow(decision, availableChallenges, trustedPartner)
            }
        }

        return result.nextCheckInMillis
    }

    /**
     * US-03: challenges the user can do right now, read when the overlay is shown.
     * If the saved preferences cannot be read, all challenges stay enabled.
     * US-04: a challenge whose permission is missing is not offered.
     * US-20: the walking challenge is not offered if the device has no step counter sensor.
     */
    private suspend fun loadAvailableChallenges(): List<ChallengeType> {
        val app = application as StopScrollingApp

        val preferences = try {
            app.capabilityPreferencesRepository.preferences.first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cannot read the capability preferences", e)
            CapabilityPreferences()
        }

        // US-04: read again every time, the user may have revoked a permission
        val permissionChecker = AndroidChallengePermissionChecker(this)
        // US-20: hide the walking challenge if the device lacks a step counter sensor
        val hasStepCounter = AndroidStepCounterListener(applicationContext)
            .isStepCounterAvailable()

        return ChallengeRegistry.availableChallenges(
            preferences = preferences,
            isPermissionGranted = permissionChecker::isGranted,
            isHardwareAvailable = { type ->
                when (type) {
                    ChallengeType.MATH -> true
                    ChallengeType.WALKING -> hasStepCounter
                }
            }
        )
    }

    /**
     * US-23: returns the saved trusted partner only when one is configured and Bluetooth
     * permissions are granted; otherwise returns null so the "Ask a trusted friend" option
     * stays hidden on the soft limit overlay.
     */
    private suspend fun loadTrustedPartnerForOverlay(): TrustedPartner? {
        val permissionChecker = BluetoothPermissionChecker.from(this)
        if (!permissionChecker.canUseBluetooth()) {
            return null
        }

        val app = application as StopScrollingApp
        return try {
            app.trustedPartnerRepository.partner.first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cannot read the trusted partner", e)
            null
        }
    }

    private fun showOverlayNow(
        decision: BlockDecision,
        availableChallenges: List<ChallengeType>,
        trustedPartner: TrustedPartner? = null
    ) {

        val group = decision.group

        val request = OverlayRequest(
            groupId = group.groupId,
            groupName = group.name,
            limitType = group.limitType,
            usedMinutes = decision.usedMinutes,
            // US-13: the limit that was reached (today or this week), not always the daily one
            limitMinutes = decision.limitMinutes,
            limitKind = decision.limitKind
        )

        val shown = shownRequest
        // Same screen already visible: nothing to do
        // (the daily and the weekly screens of the same group are two different screens)
        if (
            shown != null &&
            shown.groupId == request.groupId &&
            shown.limitType == request.limitType &&
            shown.limitKind == request.limitKind &&
            shown.limitMinutes == request.limitMinutes
        ) {

            return
        }

        hideOverlayNow() // another group or type: replace it

        val ok = overlayManager.show {

            StopScrollingTheme {

                OverlayContent(
                    request = request,
                    onGoHome = ::onOverlayGoHome,
                    onExtensionGranted = ::onExtensionGranted,
                    availableChallenges = availableChallenges,
                    challengeContent = { type, onSolved, onCancel ->

                        when (type) {
                            ChallengeType.MATH -> MathQuizDialog(
                                onDismiss = onCancel,
                                onQuizSolved = {
                                    grantSoftLimitExtension(
                                        groupId = request.groupId,
                                        onSolved = onSolved
                                    )
                                }
                            )

                            ChallengeType.WALKING -> {
                                val walkingViewModel = remember(request.groupId, request.limitKind) {
                                    WalkingChallengeViewModel(
                                        stepCounterSource = AndroidStepCounterListener(applicationContext)
                                    )
                                }
                                WalkingChallengeContainer(
                                    viewModel = walkingViewModel,
                                    onCancel = onCancel,
                                    onCompleted = {
                                        grantSoftLimitExtension(
                                            groupId = request.groupId,
                                            onSolved = onSolved
                                        )
                                    }
                                )
                            }
                        }
                    },
                    friendUnlockContent = trustedPartner?.let { partner ->
                        { onApproved, onCancel ->
                            val friendFactory = remember(
                                request.groupId,
                                request.limitKind,
                                partner.address
                            ) {
                                FriendUnlockViewModel.factory(
                                    requestManager = FriendUnlockRequestManager(
                                        transport = RfcommFriendUnlockTransport(
                                            client = RfcommClient(
                                                connector = AndroidRfcommConnector.from(applicationContext)
                                            )
                                        )
                                    ),
                                    partnerName = partner.name,
                                    partnerAddress = partner.address,
                                    groupName = request.groupName
                                )
                            }
                            val friendViewModel: FriendUnlockViewModel = viewModel(
                                key = "friend_unlock_${request.groupId}_${request.limitKind}_${partner.address}",
                                factory = friendFactory
                            )
                            FriendUnlockContainer(
                                viewModel = friendViewModel,
                                onCancel = onCancel,
                                onApproved = {
                                    grantSoftLimitExtension(
                                        groupId = request.groupId,
                                        onSolved = onApproved
                                    )
                                }
                            )
                        }
                    }
                )
            }
        }

        if (ok) {

            shownRequest = request

        } else {

            Log.w(
                TAG,
                "Overlay not shown: is the display over other apps permission granted?"
            )
        }
    }

    private fun grantSoftLimitExtension(
        groupId: Int,
        onSolved: () -> Unit
    ) {
        serviceScope.launch {
            (application as StopScrollingApp)
                .extensionRepository
                .grantExtension(
                    groupId = groupId
                )
            onSolved()
        }
    }

    private fun hideOverlayNow() {

        if (shownRequest == null) return

        overlayManager.hide()

        shownRequest = null
    }

    private fun goToHomeScreen(): Boolean {

        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {

            startActivity(home)

            true

        } catch (e: RuntimeException) {

            Log.e(
                TAG,
                "Cannot open the home screen",
                e
            )

            false
        }
    }

    private fun onOverlayGoHome() {

        mainHandler.post {

            if (goToHomeScreen()) {

                currentGroups = emptyList()

                currentPackageName = null

                hideOverlayNow()
            }
        }
    }

    private fun onExtensionGranted() {

        mainHandler.post {

            hideOverlayNow()
        }
    }

    private fun checkHardLimitWarnings(states: List<GroupLimitState>) {
        for (state in states) {
            val group = state.group

            if (group.limitType != LimitType.HARD) continue

            if (!HardLimitWarningEvaluator.shouldWarn(
                    group = group,
                    usedMillis = state.usedMillis
                )
            ) {
                continue
            }

            if (warningStore.wasWarnedToday(group.groupId)) {
                continue
            }

            val sent = warningNotifier.showWarning(
                groupId = group.groupId,
                groupName = group.name
            )

            if (sent) {
                warningStore.markWarnedToday(group.groupId)
                Log.d(TAG, "Hard limit warning sent for group ${group.groupId}")
            }
        }
    }


    // ---------- Notification ----------

    private fun createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Usage monitoring",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager =
                getSystemService(NotificationManager::class.java)

            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        text: String
    ): Notification {

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(
            this,
            CHANNEL_ID
        )
            .setSmallIcon(
                android.R.drawable.ic_menu_view
            )
            .setContentTitle(
                "StopScrolling is active"
            )
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(
                NotificationCompat.PRIORITY_LOW
            )
            .build()
    }

    private fun updateNotification(
        text: String
    ) {

        val manager =
            getSystemService(NotificationManager::class.java)

        manager.notify(
            NOTIFICATION_ID,
            buildNotification(text)
        )
    }

    companion object {

        private const val TAG = "UsageMonitor"

        private const val CHANNEL_ID = "usage_monitor"

        private const val NOTIFICATION_ID = 1

        private const val DEFAULT_TEXT =
            "Watching your app usage"

        private const val POLL_SCREEN_ON_MS = 1_000L

        private const val POLL_SCREEN_OFF_MS = 10_000L

        // Periodic fallback for US-09 and US-15.
        private const val PENDING_CHECK_INTERVAL_MS = 30_000L

        private const val STARTUP_LOOKBACK_MS =
            6 * 60 * 60 * 1000L

        fun start(context: Context) {

            ContextCompat.startForegroundService(
                context,
                Intent(
                    context,
                    UsageMonitorService::class.java
                )
            )
        }

        fun stop(context: Context) {

            context.stopService(
                Intent(
                    context,
                    UsageMonitorService::class.java
                )
            )
        }
    }
}
