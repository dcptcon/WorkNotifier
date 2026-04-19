package com.opushkarev.worknotifier

import android.app.Application

class WorkNotifierApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureChannels(this)
    }
}
