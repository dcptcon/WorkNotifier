package com.opushkarev.worknotifier

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class WorkNotifierListenerService : NotificationListenerService() {
    private lateinit var appManager: AppManager
    private lateinit var logger: Logger
    private lateinit var notificationManager: NotificationManager
    private lateinit var tinydb: TinyDB

    override fun onCreate() {
        super.onCreate()
        appManager = AppManager.getInstance(applicationContext)
        logger = Logger.getInstance(applicationContext)
        tinydb = TinyDB(applicationContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        DiagnosticsStore.recordServiceCreated(applicationContext)
        logger.log("WorkNotifierListenerService", "onCreate", "Hello")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        DiagnosticsStore.recordServiceStartCommand(applicationContext)
        logger.log("WorkNotifierListenerService", "onStartCommand", "Inside")
        return START_REDELIVER_INTENT
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        DiagnosticsStore.recordListenerConnected(applicationContext)
        logger.log("WorkNotifierListenerService", "onListenerConnected", "Listener Connected")
        maybeShowServiceNotification()
    }

    override fun onListenerDisconnected() {
        DiagnosticsStore.recordListenerDisconnected(applicationContext)
        logger.log("WorkNotifierListenerService", "onListenerDisconnected", "Listener Disconnected")

        if (!tinydb.getBoolean(WorkNotifierPrefs.WORKNOTIFIER_HIDE_MONITOR_NTF) &&
            hasNotification(WorkNotifierPrefs.SERVICE_NOTIFICATION_ID) &&
            !tinydb.getBoolean(WorkNotifierPrefs.WORKNOTIFIER_LISTENER_ACTIVE)
        ) {
            notificationManager.cancel(WorkNotifierPrefs.SERVICE_NOTIFICATION_ID)
        }

        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        logger.log("WorkNotifierListenerService", "onDestroy", "Service Killed")
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName
        DiagnosticsStore.recordCallbackReceived(applicationContext, packageName)
        logger.log("WorkNotifierListenerService", "onNotificationPosted", "Invoked ($packageName)")

        if (!tinydb.getBoolean(WorkNotifierPrefs.WORKNOTIFIER_LISTENER_ACTIVE)) {
            DiagnosticsStore.recordSkipped(applicationContext, packageName, "Monitoring disabled")
            return
        }

        if (!sbn.isClearable) {
            DiagnosticsStore.recordSkipped(applicationContext, packageName, "Notification not clearable")
            return
        }

        if (packageName == applicationContext.packageName) {
            DiagnosticsStore.recordSkipped(applicationContext, packageName, "App notification")
            return
        }

        if (!appManager.containsPkg(packageName)) {
            DiagnosticsStore.recordSkipped(applicationContext, packageName, "Package not monitored")
            return
        }

        try {
            val rebuiltNotification = buildForwardedNotification(sbn)
            notificationManager.notify(getModId(sbn), rebuiltNotification)
            DiagnosticsStore.recordForwarded(applicationContext, packageName)
            logger.log(
                "WorkNotifierListenerService",
                "onNotificationPosted",
                "Created Notification for $packageName"
            )
        } catch (exception: Exception) {
            DiagnosticsStore.recordError(
                applicationContext,
                packageName,
                "${exception.javaClass.simpleName}: ${exception.message ?: "unknown"}"
            )
            logger.log(
                "WorkNotifierListenerService",
                "onNotificationPosted",
                "Forward failed for $packageName"
            )
        }
    }

    fun getModId(sbn: StatusBarNotification): Int {
        return sbn.packageName.hashCode() + sbn.id
    }

    private fun maybeShowServiceNotification() {
        if (tinydb.getBoolean(WorkNotifierPrefs.WORKNOTIFIER_HIDE_MONITOR_NTF)) {
            return
        }

        if (!hasNotification(WorkNotifierPrefs.SERVICE_NOTIFICATION_ID) &&
            tinydb.getBoolean(WorkNotifierPrefs.WORKNOTIFIER_LISTENER_ACTIVE)
        ) {
            val contentIntent = Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val pendingIntent = PendingIntent.getActivity(
                applicationContext,
                0,
                contentIntent,
                PendingIntent.FLAG_IMMUTABLE
            )

            val notification = Notification.Builder(
                applicationContext,
                MainActivity.NOTIFICATION_CHANNEL_ID
            )
                .setContentTitle("WorkNotifier Enabled")
                .setContentText("Forwarding notifications of monitored apps to watch")
                .setSmallIcon(applicationInfo.icon)
                .setContentIntent(pendingIntent)
                .setOngoing(true)

            notificationManager.notify(WorkNotifierPrefs.SERVICE_NOTIFICATION_ID, notification.build())
        }
    }

    private fun hasNotification(notificationId: Int): Boolean {
        return notificationManager.activeNotifications.any { it.id == notificationId }
    }

    private fun buildForwardedNotification(sbn: StatusBarNotification): Notification {
        val extras = sbn.notification.extras ?: Bundle.EMPTY
        val packageName = sbn.packageName
        val appName = appManager.getApp(packageName)?.appName ?: packageName
        val originalTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val originalText = preferredText(extras)

        val builder = Notification.Builder(applicationContext, MainActivity.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(applicationInfo.icon)
            .setContentTitle(
                if (originalTitle.isNotEmpty()) "$appName: $originalTitle" else appName
            )
            .setContentText(
                if (originalText.isNotEmpty()) originalText else "Forwarded notification from $packageName"
            )
            .setSubText(packageName)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(sbn.postTime)
            .setGroup("worknotifier-forwarded")

        sbn.notification.contentIntent?.let(builder::setContentIntent)

        if (originalText.isNotEmpty()) {
            builder.setStyle(Notification.BigTextStyle().bigText(originalText))
        }

        return builder.build()
    }

    private fun preferredText(extras: Bundle): String {
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        if (bigText.isNotEmpty()) {
            return bigText
        }

        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) {
            return text
        }

        return extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
    }
}
