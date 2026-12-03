package com.anki.stepbystep.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.anki.stepbystep.widget.DueWidgetProvider
import com.anki.stepbystep.work.WorkScheduler

/** Re-arms the background schedule after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        WorkScheduler.ensureScheduled(context)
        DueWidgetProvider.refresh(context)
    }
}
