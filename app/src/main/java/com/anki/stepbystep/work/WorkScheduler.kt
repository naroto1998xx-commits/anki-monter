package com.anki.stepbystep.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object WorkScheduler {

    private const val MAINTENANCE = "maintenance"

    /**
     * Runs hourly. That cadence is what lets the weekly report land on the right hour and the
     * "window closing" nudge arrive while it is still useful.
     */
    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.HOURS)
            .addTag(MAINTENANCE)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            MAINTENANCE,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
