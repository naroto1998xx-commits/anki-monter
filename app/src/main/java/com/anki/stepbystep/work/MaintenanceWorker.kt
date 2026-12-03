package com.anki.stepbystep.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.data.prefs.SettingsRepository
import com.anki.stepbystep.data.repo.StatsRepository
import com.anki.stepbystep.data.repo.WeeklyComparison
import com.anki.stepbystep.sched.StudyEngine
import com.anki.stepbystep.util.Notifications
import com.anki.stepbystep.util.TimeUtils
import com.anki.stepbystep.widget.DueWidgetProvider
import kotlin.math.abs

/**
 * One hourly job handles everything that has to happen without the app open: the weekly
 * progress report, a nudge before the study window closes, and the home-screen widget.
 */
class MaintenanceWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settingsRepo = SettingsRepository(applicationContext)
        val settings = settingsRepo.current()

        DueWidgetProvider.refresh(applicationContext)

        if (settings.selectedDeckId == Settings.NO_DECK) return Result.success()

        maybePostWeeklyReport(settings)
        maybeNudge(settings)
        return Result.success()
    }

    private suspend fun maybePostWeeklyReport(settings: Settings) {
        if (!settings.weeklyReportEnabled) return
        val now = java.time.LocalDateTime.now(TimeUtils.zone())
        if (now.dayOfWeek.value != settings.weeklyReportDay) return
        if (now.hour != settings.weeklyReportHour) return

        val stats = StatsRepository(applicationContext)
        val comparison = stats.weeklyComparison(settings.dailyGoal)
        if (comparison.current.reviewed == 0 && comparison.previous.reviewed == 0) return

        Notifications.post(
            context = applicationContext,
            id = Notifications.ID_WEEKLY,
            title = "تقريرك الأسبوعي",
            body = shortSummary(comparison),
            longBody = longSummary(comparison, stats.currentStreak())
        )
    }

    private fun shortSummary(comparison: WeeklyComparison): String {
        val delta = comparison.reviewedDelta
        return when {
            delta > 0 -> "راجعت ${comparison.current.reviewed} بطاقة، بزيادة $delta عن الأسبوع الماضي"
            delta < 0 -> "راجعت ${comparison.current.reviewed} بطاقة، بنقصان ${abs(delta)} عن الأسبوع الماضي"
            else -> "راجعت ${comparison.current.reviewed} بطاقة، بنفس مستوى الأسبوع الماضي"
        }
    }

    private fun longSummary(comparison: WeeklyComparison, streak: Int): String = buildString {
        val current = comparison.current
        val previous = comparison.previous
        appendLine("هذا الأسبوع: ${current.reviewed} بطاقة في ${current.activeDays} أيام")
        appendLine("الأسبوع الماضي: ${previous.reviewed} بطاقة في ${previous.activeDays} أيام")
        appendLine("الدقة: ${(current.accuracy * 100).toInt()}% (${signed(comparison.accuracyDeltaPoints)} نقطة)")
        appendLine("وقت الدراسة: ${TimeUtils.formatDuration(current.studyMillis)} (${signed(comparison.minutesDelta)} دقيقة)")
        appendLine("أيام تحقيق الهدف: ${current.goalDays} من 7")
        if (current.skips > 0) appendLine("بطاقات مؤجلة: ${current.skips}")
        append("سلسلة المذاكرة الحالية: $streak يوم")
    }

    private fun signed(value: Int): String = if (value >= 0) "+$value" else "$value"

    /** A single reminder when the study window is about to close with cards still owed. */
    private suspend fun maybeNudge(settings: Settings) {
        val nowMinute = TimeUtils.minuteOfDay()
        if (!TimeUtils.isWithinWindow(settings.activeStartMinute, settings.activeEndMinute, nowMinute)) return

        val end = settings.activeEndMinute
        val minutesLeft = if (end >= nowMinute) end - nowMinute else (24 * 60 - nowMinute) + end
        if (minutesLeft !in 1..90) return

        val progress = StudyEngine(applicationContext).progressToday(settings)
        if (progress.remaining <= 0) return

        Notifications.post(
            context = applicationContext,
            id = Notifications.ID_REMINDER,
            title = "بقيت ${progress.remaining} بطاقة اليوم",
            body = "ينتهي وقت المذاكرة خلال $minutesLeft دقيقة"
        )
    }
}
