package com.anki.stepbystep.data.repo

import android.content.Context
import com.anki.stepbystep.data.db.AppDatabase
import com.anki.stepbystep.data.db.AppReviewCount
import com.anki.stepbystep.data.db.DailyStatEntity
import com.anki.stepbystep.util.TimeUtils
import kotlin.math.roundToInt

/** One week of study, summarised. */
class WeekSummary(
    val startDay: Long,
    val days: List<DailyStatEntity>,
    val goal: Int
) {
    val reviewed: Int = days.sumOf { it.reviewed }
    val correct: Int = days.sumOf { it.correct }
    val newLearned: Int = days.sumOf { it.newLearned }
    val studyMillis: Long = days.sumOf { it.studyMillis }
    val skips: Int = days.sumOf { it.skips }
    val blocks: Int = days.sumOf { it.blocks }
    val activeDays: Int = days.count { it.reviewed > 0 }
    val goalDays: Int = days.count { it.goal > 0 && it.reviewed >= it.goal }
    val accuracy: Float = if (reviewed == 0) 0f else correct.toFloat() / reviewed
    val dailyAverage: Int = if (days.isEmpty()) 0 else reviewed / days.size
    val best: Int = days.maxOfOrNull { it.reviewed } ?: 0
}

/** This week against the previous one — the comparison the progress report is built around. */
class WeeklyComparison(
    val current: WeekSummary,
    val previous: WeekSummary,
    val topApps: List<AppReviewCount>
) {
    val reviewedDelta: Int = current.reviewed - previous.reviewed
    val reviewedDeltaPercent: Int = percentChange(previous.reviewed, current.reviewed)
    val accuracyDeltaPoints: Int =
        ((current.accuracy - previous.accuracy) * 100).roundToInt()
    val minutesDelta: Int =
        ((current.studyMillis - previous.studyMillis) / 60_000L).toInt()
    val activeDaysDelta: Int = current.activeDays - previous.activeDays
    val improved: Boolean = reviewedDelta > 0 || (reviewedDelta == 0 && accuracyDeltaPoints > 0)

    companion object {
        fun percentChange(before: Int, after: Int): Int = when {
            before == 0 && after == 0 -> 0
            before == 0 -> 100
            else -> (((after - before).toFloat() / before) * 100).roundToInt()
        }
    }
}

class Badge(val id: String, val title: String, val description: String, val earned: Boolean)

class StatsRepository(context: Context) {

    private val db = AppDatabase.get(context.applicationContext)

    /** Reads [days] of history ending today, inserting empty days so charts never have gaps. */
    suspend fun history(days: Int): List<DailyStatEntity> {
        val today = TimeUtils.today()
        val from = today - days + 1
        return fill(db.reviewDao().statsBetween(from, today), from, today)
    }

    suspend fun weekSummary(startDay: Long, goal: Int): WeekSummary {
        val end = startDay + 6
        return WeekSummary(startDay, fill(db.reviewDao().statsBetween(startDay, end), startDay, end), goal)
    }

    suspend fun weeklyComparison(goal: Int): WeeklyComparison {
        val thisWeekStart = TimeUtils.startOfWeek(TimeUtils.today())
        val lastWeekStart = thisWeekStart - 7
        return WeeklyComparison(
            current = weekSummary(thisWeekStart, goal),
            previous = weekSummary(lastWeekStart, goal),
            topApps = db.reviewDao().topTriggerApps(thisWeekStart, thisWeekStart + 6, 5)
        )
    }

    /** Consecutive days ending today (or yesterday, if today has not started yet). */
    suspend fun currentStreak(): Int {
        val active = db.reviewDao().recentActiveDays(400).map { it.dayEpoch }.toHashSet()
        if (active.isEmpty()) return 0
        val today = TimeUtils.today()
        var cursor = if (active.contains(today)) today else today - 1
        if (!active.contains(cursor)) return 0
        var streak = 0
        while (active.contains(cursor)) {
            streak++
            cursor--
        }
        return streak
    }

    suspend fun longestStreak(): Int {
        val days = db.reviewDao().recentActiveDays(1000).map { it.dayEpoch }.sorted()
        if (days.isEmpty()) return 0
        var best = 1
        var run = 1
        for (i in 1 until days.size) {
            run = if (days[i] == days[i - 1] + 1) run + 1 else 1
            if (run > best) best = run
        }
        return best
    }

    suspend fun lifetimeReviews(): Int = db.reviewDao().statsBetween(0, TimeUtils.today()).sumOf { it.reviewed }

    suspend fun badges(): List<Badge> {
        val streak = currentStreak()
        val total = lifetimeReviews()
        val week = weekSummary(TimeUtils.startOfWeek(TimeUtils.today()), 0)
        return listOf(
            Badge("start", "البداية", "أول بطاقة تمت مراجعتها", total >= 1),
            Badge("streak3", "ثلاثة أيام", "المذاكرة 3 أيام متتالية", streak >= 3),
            Badge("streak7", "أسبوع كامل", "المذاكرة 7 أيام متتالية", streak >= 7),
            Badge("streak30", "شهر بلا انقطاع", "المذاكرة 30 يوماً متتالياً", streak >= 30),
            Badge("cards100", "مئة بطاقة", "مراجعة 100 بطاقة", total >= 100),
            Badge("cards1000", "ألف بطاقة", "مراجعة 1000 بطاقة", total >= 1000),
            Badge("sharp", "دقة عالية", "دقة 90% أو أكثر هذا الأسبوع", week.reviewed >= 20 && week.accuracy >= 0.9f),
            Badge("nododge", "بلا تهرّب", "أسبوع كامل بدون تأجيل أي بطاقة", week.reviewed >= 20 && week.skips == 0),
            Badge("goal7", "الهدف سبع مرات", "تحقيق الهدف اليومي 7 أيام", week.goalDays >= 7)
        )
    }

    private fun fill(rows: List<DailyStatEntity>, from: Long, to: Long): List<DailyStatEntity> {
        val byDay = rows.associateBy { it.dayEpoch }
        return (from..to).map { byDay[it] ?: DailyStatEntity(dayEpoch = it) }
    }
}
