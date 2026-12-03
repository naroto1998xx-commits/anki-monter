package com.anki.stepbystep.util

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

/** Installed-app lookup used by the trigger picker and by the overlay header. */
object AppInfo {

    class Entry(val packageName: String, val label: String, val icon: Drawable?)

    /** Everything with a launcher icon, minus ourselves, sorted by name. */
    fun launchableApps(context: Context): List<Entry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .asSequence()
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .map { info ->
                Entry(
                    packageName = info.packageName,
                    label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(info.packageName),
                    icon = runCatching { info.loadIcon(pm) }.getOrNull()
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    fun labelFor(context: Context, packageName: String): String {
        if (packageName.isBlank()) return ""
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }

    /** A few well-known distraction apps, offered as one-tap suggestions during setup. */
    val SUGGESTED = listOf(
        "com.instagram.android",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.facebook.katana",
        "com.twitter.android",
        "com.snapchat.android",
        "com.google.android.youtube",
        "com.reddit.frontpage",
        "com.whatsapp",
        "com.netflix.mediaclient"
    )

    fun isInstalled(context: Context, packageName: String): Boolean = runCatching {
        context.packageManager.getApplicationInfo(packageName, 0)
        true
    }.getOrDefault(false)

}
