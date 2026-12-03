package com.anki.stepbystep

import android.app.Application
import androidx.work.Configuration
import com.anki.stepbystep.util.Notifications
import com.anki.stepbystep.work.WorkScheduler

class AnkiApp : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannels(this)
        WorkScheduler.ensureScheduled(this)
    }
}
