package com.example.stopscrolling.notification

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.stopscrolling.R
import com.example.stopscrolling.bluetooth.RfcommConfig
import com.example.stopscrolling.friendrequest.PendingUnlockRequest
import com.example.stopscrolling.ui.approval.ApprovalActivity

/**
 * Shows the notification of a request from a friend (US-24).
 * Tapping it opens the approval screen of this request.
 */
class IncomingRequestNotifier(
    private val context: Context
) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val shownIds = mutableSetOf<Int>()

    /**
     * Returns true if the notification was posted.
     * Returns false when notifications are not allowed (the user can still not see the request).
     */
    @Synchronized
    fun showRequest(request: PendingUnlockRequest): Boolean {
        // Android 13+ requires the notification permission.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        // Respect notifications disabled in the Android settings.
        if (!notificationManager.areNotificationsEnabled()) return false

        val requestId = request.payload.requestId
        val notificationId = notificationIdFor(requestId)

        val openApprovalIntent = ApprovalActivity.createIntent(context, requestId).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        // One PendingIntent for each request: the request code is not the same
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openApprovalIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = request.requesterName?.let {
            context.getString(R.string.partner_request_notification_title, it)
        } ?: context.getString(R.string.partner_request_notification_title_unknown)

        val text = context.getString(
            R.string.partner_request_notification_text,
            request.payload.groupName,
            request.payload.extensionMinutes
        )

        val notification = NotificationCompat.Builder(
            context,
            NotificationChannels.PARTNER_REQUEST_CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            // The friend stops waiting after a while: the notification goes away with it
            .setTimeoutAfter(RfcommConfig.REQUEST_EXPIRY_MILLIS)
            .build()

        notificationManager.notify(notificationId, notification)
        shownIds.add(notificationId)
        return true
    }

    /** Removes every request notification that this class showed (the service stops). */
    @Synchronized
    fun cancelAll() {
        shownIds.forEach { notificationManager.cancel(it) }
        shownIds.clear()
    }

    companion object {
        // Far from the ids of the other notifications of the app
        private const val NOTIFICATION_ID_BASE = 51_000

        /** The same request always gets the same id, and two requests have different ids. */
        fun notificationIdFor(requestId: String): Int =
            NOTIFICATION_ID_BASE + (requestId.hashCode() and 0x7FFF)
    }
}
