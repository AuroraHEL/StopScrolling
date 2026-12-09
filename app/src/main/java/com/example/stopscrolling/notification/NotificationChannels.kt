package com.example.stopscrolling.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.stopscrolling.R

/**
 * Notification channels used by StopScrolling.
 */
object NotificationChannels {

    const val HARD_LIMIT_WARNING_CHANNEL_ID = "hard_limit_warning"

    // US-24: requests from friends (high importance, so that the user sees them at once)
    const val PARTNER_REQUEST_CHANNEL_ID = "partner_request"

    // US-24: the quiet notification of the service that listens for the requests
    const val PARTNER_LISTENER_CHANNEL_ID = "partner_listener"

    fun createHardLimitWarningChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                HARD_LIMIT_WARNING_CHANNEL_ID,
                "Hard limit warnings",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description =
                    "Notifies you when only 5 minutes remain before a hard limit."
            }

            val manager =
                context.getSystemService(NotificationManager::class.java)

            manager.createNotificationChannel(channel)
        }
    }

    /** US-24: channel of the requests that a friend sends to approve or deny. */
    fun createPartnerRequestChannel(context: Context) {
        createChannel(
            context = context,
            id = PARTNER_REQUEST_CHANNEL_ID,
            name = context.getString(R.string.partner_request_channel_name),
            description = context.getString(R.string.partner_request_channel_description),
            importance = NotificationManager.IMPORTANCE_HIGH
        )
    }

    /** US-24: channel of the notification that stays while we listen for requests. */
    fun createPartnerListenerChannel(context: Context) {
        createChannel(
            context = context,
            id = PARTNER_LISTENER_CHANNEL_ID,
            name = context.getString(R.string.partner_listener_channel_name),
            description = context.getString(R.string.partner_listener_channel_description),
            importance = NotificationManager.IMPORTANCE_LOW
        )
    }

    private fun createChannel(
        context: Context,
        id: String,
        name: String,
        description: String,
        importance: Int
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(id, name, importance).apply {
                this.description = description
            }

            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }
}
