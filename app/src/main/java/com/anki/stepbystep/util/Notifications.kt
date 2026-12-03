package com.anki.stepbystep.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.anki.stepbystep.MainActivity
import com.anki.stepbystep.R

object Notifications {

    const val CHANNEL_SESSION = "session"
    const val CHANNEL_REPORTS = "reports"
    const val ID_SESSION = 1001
    const val ID_WEEKLY = 1002
    const val ID_REMINDER = 1003

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SESSION,
                context.getString(R.string.notif_channel_session),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REPORTS,
                context.getString(R.string.notif_channel_reports),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
    }

    fun sessionNotification(context: Context, remaining: Int) =
        NotificationCompat.Builder(context, CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_session_title))
            .setContentText(
                if (remaining > 0) "$remaining بطاقة متبقية في هذه الجلسة"
                else context.getString(R.string.notif_session_text)
            )
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openApp(context))
            .build()

    fun post(context: Context, id: Int, title: String, body: String, longBody: String? = null) {
        val notification = NotificationCompat.Builder(context, CHANNEL_REPORTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(longBody ?: body))
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}
