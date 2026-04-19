package com.opushkarev.worknotifier

import android.Manifest
import android.app.Notification
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.RemoteInput as CompatRemoteInput
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.runBlocking

class WorkNotifierListenerService : NotificationListenerService() {
    private val repository by lazy { NotifierRepository(applicationContext) }
    private val logTag = "WorkNotifierListener"

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureChannels(this)
        Log.d(logTag, "onCreate")
        runBlocking { repository.recordLifecycle("Created") }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(logTag, "onListenerConnected")
        runBlocking { repository.recordLifecycle("Connected") }
    }

    override fun onListenerDisconnected() {
        Log.d(logTag, "onListenerDisconnected")
        runBlocking { repository.recordLifecycle("Disconnected") }
        requestRebind(ComponentName(this, WorkNotifierListenerService::class.java))
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        Log.d(logTag, "onDestroy")
        runBlocking { repository.recordLifecycle("Destroyed") }
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val sourcePackage = sbn.packageName
        val isSelfNotification = sourcePackage == applicationContext.packageName
        Log.d(logTag, "onNotificationPosted package=$sourcePackage key=${sbn.key}")
        runBlocking {
            repository.recordCallback(
                packageName = sourcePackage,
                includeInRecents = !isSelfNotification,
            )
        }

        if (isSelfNotification) {
            Log.d(logTag, "skip self notification")
            runBlocking { repository.recordSkip(sourcePackage, "App notification") }
            return
        }

        val state = runBlocking { repository.snapshot() }
        if (!state.monitoringEnabled) {
            Log.d(logTag, "skip monitoring disabled")
            runBlocking { repository.recordSkip(sourcePackage, "Monitoring disabled") }
            return
        }

        if (!state.forwardOngoing && !sbn.isClearable) {
            Log.d(logTag, "skip not clearable")
            runBlocking { repository.recordSkip(sourcePackage, "Notification not clearable") }
            return
        }

        if (!state.monitoredPackages.contains(sourcePackage)) {
            Log.d(logTag, "skip package not monitored")
            runBlocking { repository.recordSkip(sourcePackage, "Package not monitored") }
            return
        }

        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            Log.d(logTag, "skip app notifications disabled")
            runBlocking { repository.recordSkip(sourcePackage, "App notifications disabled") }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.d(logTag, "skip post notifications denied")
            runBlocking { repository.recordSkip(sourcePackage, "POST_NOTIFICATIONS denied") }
            return
        }

        try {
            NotificationChannels.ensureChannels(this)
            val forwarded = buildForwardedNotification(sbn)
            NotificationManagerCompat.from(this).notify(sbn.key.hashCode(), forwarded)
            Log.d(logTag, "forwarded package=$sourcePackage key=${sbn.key}")
            runBlocking { repository.recordForwarded(sourcePackage) }
            if (state.cancelOriginal) {
                cancelNotification(sbn.key)
            }
        } catch (exception: Exception) {
            Log.e(logTag, "forward failed for package=$sourcePackage", exception)
            val message = "${exception::class.java.simpleName}: ${exception.message ?: "Unknown error"}"
            runBlocking { repository.recordError(sourcePackage, message) }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        Log.d(logTag, "onNotificationRemoved package=${sbn.packageName} key=${sbn.key}")
        if (sbn.packageName != applicationContext.packageName) {
            NotificationManagerCompat.from(this).cancel(sbn.key.hashCode())
        }
        super.onNotificationRemoved(sbn)
    }

    private fun buildForwardedNotification(sbn: StatusBarNotification): Notification {
        val original = sbn.notification
        val extras = original.extras ?: Bundle.EMPTY
        val messagingStyle = resolveMessagingStyle(original)
        val title = preferredTitle(extras, sbn.packageName, messagingStyle)
        val body = preferredBody(extras, messagingStyle)
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val sourceLabel = resolveSourceLabel(sbn.packageName)

        val builder = NotificationCompat.Builder(this, NotificationChannels.FORWARDED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_stat)
            .setContentTitle(title)
            .setContentText(body.ifBlank { "Forwarded notification from ${sbn.packageName}" })
            .setSubText(sourceLabel)
            .setCategory(original.category)
            .setWhen(sbn.postTime)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)

        if (messagingStyle != null) {
            builder.setStyle(messagingStyle)
        } else if (bigText.isNotBlank()) {
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(bigText)
            )
        } else if (body.isNotBlank()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }

        original.contentIntent?.let(builder::setContentIntent)
        original.deleteIntent?.let(builder::setDeleteIntent)
        resolveLargeIcon(sbn)?.let(builder::setLargeIcon)

        original.actions.orEmpty().forEach { action ->
            convertAction(action)?.let(builder::addAction)
        }

        return builder.build()
    }

    private fun preferredTitle(
        extras: Bundle,
        fallbackPackage: String,
        messagingStyle: NotificationCompat.MessagingStyle?,
    ): String {
        messagingStyle?.messages?.lastOrNull()?.person?.name
            ?.toString()
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?.let { return it }

        messagingStyle?.conversationTitle
            ?.toString()
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?.let { return it }

        return listOf(
            Notification.EXTRA_CONVERSATION_TITLE,
            Notification.EXTRA_TITLE_BIG,
            Notification.EXTRA_TITLE,
        ).firstNotNullOfOrNull { key ->
            extras.getCharSequence(key)?.toString()?.trim()?.takeIf(String::isNotBlank)
        } ?: fallbackPackage
    }

    private fun preferredBody(
        extras: Bundle,
        messagingStyle: NotificationCompat.MessagingStyle?,
    ): String {
        messagingStyle?.messages?.lastOrNull()?.text
            ?.toString()
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?.let { return it }

        return listOf(
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_SUMMARY_TEXT,
        ).firstNotNullOfOrNull { key ->
            extras.getCharSequence(key)?.toString()?.trim()?.takeIf(String::isNotBlank)
        }.orEmpty()
    }

    private fun convertAction(action: Notification.Action): NotificationCompat.Action? {
        val pendingIntent = action.actionIntent ?: return null
        val iconCompat = runCatching {
            action.getIcon()?.let(IconCompat::createFromIcon)
        }.getOrNull() ?: IconCompat.createWithResource(this, R.drawable.ic_notification_stat)

        val builder = NotificationCompat.Action.Builder(
            iconCompat,
            action.title,
            pendingIntent,
        )
            .addExtras(action.extras)
            .setAllowGeneratedReplies(action.allowGeneratedReplies)
            .setSemanticAction(action.semanticAction)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setContextual(action.isContextual)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAuthenticationRequired(action.isAuthenticationRequired)
        }

        action.remoteInputs.orEmpty().forEach { remoteInput ->
            builder.addRemoteInput(remoteInput.toCompatRemoteInput())
        }

        action.getDataOnlyRemoteInputs().orEmpty().forEach { remoteInput ->
            builder.addRemoteInput(remoteInput.toCompatRemoteInput())
        }

        return builder.build()
    }

    private fun android.app.RemoteInput.toCompatRemoteInput(): CompatRemoteInput {
        val builder = CompatRemoteInput.Builder(resultKey)
            .setLabel(label)
            .setChoices(choices)
            .setAllowFreeFormInput(allowFreeFormInput)
            .addExtras(extras)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            allowedDataTypes.forEach { mimeType ->
                builder.setAllowDataType(mimeType, true)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setEditChoicesBeforeSending(editChoicesBeforeSending)
        }

        return builder.build()
    }

    private fun resolveMessagingStyle(original: Notification): NotificationCompat.MessagingStyle? {
        return runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(original)
        }.getOrNull()
    }

    private fun resolveSourceLabel(packageName: String): String {
        return runCatching {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(packageName, 0)
            ).toString()
        }.getOrDefault(packageName)
    }

    private fun resolveLargeIcon(sbn: StatusBarNotification): Bitmap? {
        val original = sbn.notification

        runCatching {
            original.getLargeIcon()?.let(::loadBitmapFromIcon)
        }.getOrNull()?.let { return it }

        runCatching {
            original.smallIcon?.let(::loadBitmapFromIcon)
        }.getOrNull()?.let { return it }

        return runCatching {
            packageManager.getApplicationIcon(sbn.packageName).toBitmap()
        }.getOrNull()
    }

    private fun loadBitmapFromIcon(icon: Icon): Bitmap? {
        return icon.loadDrawable(this)?.toBitmap()
    }

    private fun Drawable.toBitmap(): Bitmap {
        if (this is BitmapDrawable && bitmap != null) {
            return bitmap
        }

        val width = intrinsicWidth.takeIf { it > 0 } ?: 96
        val height = intrinsicHeight.takeIf { it > 0 } ?: 96
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        return bitmap
    }
}
