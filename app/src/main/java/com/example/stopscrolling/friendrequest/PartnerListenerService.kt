package com.example.stopscrolling.friendrequest

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.stopscrolling.MainActivity
import com.example.stopscrolling.R
import com.example.stopscrolling.StopScrollingApp
import com.example.stopscrolling.bluetooth.AndroidRfcommListenerFactory
import com.example.stopscrolling.bluetooth.RfcommServer
import com.example.stopscrolling.bluetooth.RfcommServerState
import com.example.stopscrolling.data.repository.TrustedPartnerRepository
import com.example.stopscrolling.notification.IncomingRequestNotifier
import com.example.stopscrolling.notification.NotificationChannels
import com.example.stopscrolling.permission.BluetoothPermissionChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground service of the partner phone (US-24).
 *
 * It listens for the unlock requests of the trusted partner over Bluetooth (US-26), also when
 * the app is in the background. A request from any other phone is refused. For each valid
 * request it keeps the request in [IncomingUnlockRequestRepository] and shows a notification.
 * The user answers in the approval screen.
 *
 * It runs as long as a trusted partner is chosen, and it stops by itself when the partner
 * is removed in the Settings.
 *
 * It is a "connectedDevice" foreground service (FOREGROUND_SERVICE_CONNECTED_DEVICE on
 * Android 14+). Use [start] and [stop]: [start] can be called many times, and it also makes
 * the service listen again after a Bluetooth problem.
 */
class PartnerListenerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var repository: IncomingUnlockRequestRepository
    private lateinit var trustedPartners: TrustedPartnerRepository
    private lateinit var notifier: IncomingRequestNotifier
    private lateinit var handler: IncomingRequestHandler
    private lateinit var server: RfcommServer

    private var stateJob: Job? = null
    private var partnerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()

        NotificationChannels.createPartnerListenerChannel(this)
        NotificationChannels.createPartnerRequestChannel(this)

        val app = application as StopScrollingApp
        repository = app.incomingUnlockRequestRepository
        trustedPartners = app.trustedPartnerRepository
        notifier = IncomingRequestNotifier(this)
        handler = IncomingRequestHandler(
            repository = repository,
            trustedPartner = { trustedPartners.partner.first() },
            scope = serviceScope,
            onAccepted = { request -> notifier.showRequest(request) }
        )
        server = RfcommServer(
            openListener = { AndroidRfcommListenerFactory.from(this).open() }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android wants the notification of a foreground service in the first seconds
        if (!showAsForeground(listening = true)) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (stateJob == null) {
            // The notification says if we really listen: Bluetooth can be turned off at any time
            stateJob = serviceScope.launch {
                server.state.collect { state ->
                    when (state) {
                        RfcommServerState.LISTENING -> showAsForeground(listening = true)
                        RfcommServerState.FAILED -> showAsForeground(listening = false)
                        RfcommServerState.STOPPED -> Unit
                    }
                }
            }
        }

        // Without a trusted partner there is nobody to listen for: the service stops by itself
        if (partnerJob == null) {
            partnerJob = serviceScope.launch {
                trustedPartners.partner.collect { partner ->
                    if (partner == null) stopSelf()
                }
            }
        }

        // Does nothing if it already listens. After a failure it opens the listener again.
        // The server calls us on a background thread and keeps the request open for us.
        server.start(serviceScope) { incoming ->
            serviceScope.launch { handler.handle(incoming) }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        server.stop()
        stateJob?.cancel()
        partnerJob?.cancel()
        serviceScope.cancel()

        // The requests that wait cannot be answered anymore
        repository.closeAll()
        notifier.cancelAll()

        super.onDestroy()
    }

    /*
     * Shows the notification and makes this a foreground service.
     * Returns false if Android refuses (for example, the Bluetooth permission was taken away).
     */
    private fun showAsForeground(listening: Boolean): Boolean {
        return try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(listening),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                } else {
                    0
                }
            )
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun buildNotification(listening: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NotificationChannels.PARTNER_LISTENER_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(getString(R.string.partner_listener_notification_title))
            .setContentText(
                getString(
                    if (listening) {
                        R.string.partner_listener_notification_text
                    } else {
                        R.string.partner_listener_notification_text_failed
                    }
                )
            )
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 50_001

        /*
         * Starts listening. It returns false if it cannot start: the Bluetooth permission is not
         * granted (the service would be refused on Android 14+), or Android does not allow it
         * now (the app is in the background).
         */
        fun start(context: Context): Boolean {
            if (!BluetoothPermissionChecker.from(context).canUseBluetooth()) return false

            return try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, PartnerListenerService::class.java)
                )
                true
            } catch (_: IllegalStateException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PartnerListenerService::class.java))
        }
    }
}
