package com.anki.stepbystep.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.anki.stepbystep.MainActivity
import com.anki.stepbystep.R
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.data.prefs.SettingsRepository
import com.anki.stepbystep.sched.StudyEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Home-screen widget showing today's remaining rotation cards. */
class DueWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        refresh(context)
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, DueWidgetProvider::class.java))
            if (ids.isEmpty()) return

            scope.launch {
                val settings = SettingsRepository(context.applicationContext).current()
                val remaining = if (settings.selectedDeckId == Settings.NO_DECK) {
                    0
                } else {
                    val engine = StudyEngine(context.applicationContext)
                    val progress = engine.progressToday(settings)
                    minOf(engine.rotationCounts(settings).first, progress.remaining)
                }

                val views = RemoteViews(context.packageName, R.layout.widget_due).apply {
                    setTextViewText(R.id.widget_count, remaining.toString())
                    setOnClickPendingIntent(R.id.widget_root, openStudy(context))
                }
                runCatching { manager.updateAppWidget(ids, views) }
            }
        }

        private fun openStudy(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_STUDY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
