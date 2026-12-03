package com.anki.stepbystep.sched

import android.content.Context
import com.anki.stepbystep.data.db.AppDatabase
import com.anki.stepbystep.data.db.CardEntity
import com.anki.stepbystep.data.db.CardState
import com.anki.stepbystep.data.db.DailyStatEntity
import com.anki.stepbystep.data.db.Rating
import com.anki.stepbystep.data.db.ReviewLogEntity
import com.anki.stepbystep.data.db.ReviewSource
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.data.prefs.SettingsRepository
import com.anki.stepbystep.util.TimeUtils

/**
 * The single place that decides *which* card comes next and what answering it does.
 *
 * Both the in-app study screen and the overlay go through here, so the daily quota, the new
 * card limit and the skip budget hold no matter where the review happened.
 */
class StudyEngine(context: Context) {

    private val db = AppDatabase.get(context)
    private val settingsRepo = SettingsRepository(context.applicationContext)

    class Queue(val cards: List<CardEntity>, val availableTotal: Int, val neverShownTotal: Int)

    class DayProgress(
        val reviewed: Int,
        val correct: Int,
        val goal: Int,
        val newLearned: Int,
        val skipsUsed: Int,
        val skipBudget: Int,
        val studyMillis: Long
    ) {
        val remaining: Int get() = (goal - reviewed).coerceAtLeast(0)
        val goalMet: Boolean get() = reviewed >= goal && goal > 0
        val accuracy: Float get() = if (reviewed == 0) 0f else correct.toFloat() / reviewed
        val skipsLeft: Int get() = (skipBudget - skipsUsed).coerceAtLeast(0)
    }

    suspend fun progressToday(settings: Settings? = null): DayProgress {
        val config = settings ?: settingsRepo.current()
        val stat = db.reviewDao().statFor(TimeUtils.today()) ?: DailyStatEntity(TimeUtils.today())
        return DayProgress(
            reviewed = stat.reviewed,
            correct = stat.correct,
            goal = config.dailyGoal,
            newLearned = stat.newLearned,
            skipsUsed = stat.skips,
            skipBudget = config.dailySkipBudget,
            studyMillis = stat.studyMillis
        )
    }

    /**
     * Builds the next full-deck rotation batch. Cards never shown by this app come first; after
     * all active cards have appeared once, the least-recently-shown cards begin the next pass.
     * Cards already answered today are excluded even when several sessions are opened.
     */
    suspend fun nextBatch(limit: Int, settings: Settings? = null): Queue {
        val config = settings ?: settingsRepo.current()
        val deckId = config.selectedDeckId
        if (deckId == Settings.NO_DECK) return Queue(emptyList(), 0, 0)

        val progress = progressToday(config)
        val allowed = minOf(limit, progress.remaining.takeIf { config.dailyGoal > 0 } ?: limit)
        val dayStart = TimeUtils.startOfDayMillis(TimeUtils.today())
        val availableTotal = db.cardDao().countAvailableInRotation(deckId, dayStart)
        val neverShownTotal = db.cardDao().countNeverShown(deckId)
        if (allowed <= 0) {
            return Queue(emptyList(), availableTotal, neverShownTotal)
        }

        val ids = RotationPolicy.selectIds(
            entries = db.cardDao().rotationEntries(deckId),
            dayStartMillis = dayStart,
            limit = allowed
        )
        val byId = if (ids.isEmpty()) emptyMap() else db.cardDao().byIds(ids).associateBy { it.id }
        val cards = ids.mapNotNull(byId::get)

        return Queue(
            cards = cards,
            availableTotal = availableTotal,
            neverShownTotal = neverShownTotal
        )
    }

    /** Counts cards still eligible today and cards not yet visited in the current full pass. */
    suspend fun rotationCounts(settings: Settings? = null): Pair<Int, Int> {
        val config = settings ?: settingsRepo.current()
        if (config.selectedDeckId == Settings.NO_DECK) return 0 to 0
        val dayStart = TimeUtils.startOfDayMillis(TimeUtils.today())
        return db.cardDao().countAvailableInRotation(config.selectedDeckId, dayStart) to
            db.cardDao().countNeverShown(config.selectedDeckId)
    }

    class AnswerResult(val updated: CardEntity, val progress: DayProgress, val becameLeech: Boolean)

    suspend fun answer(
        card: CardEntity,
        rating: Int,
        elapsedMs: Long,
        source: Int = ReviewSource.IN_APP,
        triggerApp: String = ""
    ): AnswerResult {
        val settings = settingsRepo.current()
        val now = System.currentTimeMillis()
        val wasNew = card.state == CardState.NEW
        val updated = Scheduler.answer(card, rating, now)

        db.cardDao().update(updated)
        db.reviewDao().record(
            log = ReviewLogEntity(
                cardId = card.id,
                deckId = card.deckId,
                reviewedAt = now,
                dayEpoch = TimeUtils.today(),
                rating = rating,
                // Cap the recorded time so a card left on screen overnight cannot claim
                // twelve hours of study.
                elapsedMs = elapsedMs.coerceIn(0, MAX_ELAPSED_MS),
                source = source,
                triggerApp = triggerApp,
                previousState = card.state,
                newIntervalDays = updated.intervalDays
            ),
            wasCorrect = rating != Rating.AGAIN,
            wasNew = wasNew,
            goal = settings.dailyGoal
        )

        return AnswerResult(
            updated = updated,
            progress = progressToday(settings),
            becameLeech = updated.isLeech && !card.isLeech
        )
    }

    /**
     * Postpones a card. Refused once the day's budget is spent — that budget is the whole
     * point of the "no ignoring cards" restriction.
     */
    suspend fun snooze(card: CardEntity): Boolean {
        val settings = settingsRepo.current()
        val progress = progressToday(settings)
        if (progress.skipsLeft <= 0) return false

        db.cardDao().update(
            card.copy(dueAt = System.currentTimeMillis() + settings.snoozeMinutes * 60_000L)
        )
        db.reviewDao().recordSkip(TimeUtils.today(), settings.dailyGoal)
        return true
    }

    /** Records that strict mode had to send the user out of a watched app. */
    suspend fun recordBlock() {
        db.reviewDao().recordBlock(TimeUtils.today(), settingsRepo.current().dailyGoal)
    }

    suspend fun suspendCard(cardId: Long) = db.cardDao().suspend(cardId)

    companion object {
        private const val MAX_ELAPSED_MS = 5 * 60 * 1000L
    }
}
