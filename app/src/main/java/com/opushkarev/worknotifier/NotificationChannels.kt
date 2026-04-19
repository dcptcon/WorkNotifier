package com.opushkarev.worknotifier

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

object NotificationChannels {
    const val FORWARDED_CHANNEL_ID = "forwarded_notifications"
    const val MONITORING_CHANNEL_ID = "monitoring_status"
    const val MONITORING_NOTIFICATION_ID = 4101

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            FORWARDED_CHANNEL_ID,
            "Work Bridge notifications",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications mirrored by Work Bridge from monitored work-profile apps."
            enableLights(true)
            enableVibration(true)
            setShowBadge(true)
        }
        val monitoringChannel = NotificationChannel(
            MONITORING_CHANNEL_ID,
            "Work Bridge status",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent status for keeping Work Bridge active in the background."
            setShowBadge(false)
        }

        manager.createNotificationChannel(channel)
        manager.createNotificationChannel(monitoringChannel)
    }

    fun ensureForwardingChannel(context: Context) {
        ensureChannels(context)
    }
}
