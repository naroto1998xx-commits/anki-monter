package com.anki.stepbystep.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A `.apkg` file the user imported. Its media files live under [mediaDir]. */
@Entity(tableName = "decks")
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sourceFileName: String,
    val importedAt: Long,
    val cardCount: Int,
    val mediaDir: String
)

/**
 * One renderable Anki card plus this app's own scheduling state.
 *
 * We render both sides to HTML at import time: showing a card must be a cheap string read,
 * because it happens while the user is mid-scroll in another app.
 */
@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("deckId"), Index("dueAt"), Index(value = ["deckId", "state", "dueAt"])]
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckId: Long,
    val ankiCardId: Long,
    val ankiNoteId: Long,
    /** Sub-deck the card came from, e.g. "Medicine::Anatomy". */
    val subDeck: String,
    val ordinal: Int,
    val questionHtml: String,
    val answerHtml: String,
    val css: String,
    val tags: String,
    /** Plain-text one-liner used in lists and notifications. */
    val preview: String,
    val state: Int = CardState.NEW,
    val dueAt: Long = 0,
    val intervalDays: Int = 0,
    val easeFactor: Int = 2500,
    val reps: Int = 0,
    val lapses: Int = 0,
    val learningStep: Int = 0,
    val lastReviewedAt: Long = 0,
    val isLeech: Boolean = false
)

object CardState {
    const val NEW = 0
    const val LEARNING = 1
    const val REVIEW = 2
    const val RELEARNING = 3
    const val SUSPENDED = 4
}

/** Ratings match Anki's four buttons. */
object Rating {
    const val AGAIN = 1
    const val HARD = 2
    const val GOOD = 3
    const val EASY = 4
}

/** Where a review happened — used to show how much studying the overlay actually caused. */
object ReviewSource {
    const val IN_APP = 0
    const val OVERLAY = 1
}

@Entity(
    tableName = "review_log",
    indices = [Index("cardId"), Index("dayEpoch"), Index("reviewedAt")]
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardId: Long,
    val deckId: Long,
    val reviewedAt: Long,
    /** Local day number, so day-bucketed stats never re-derive time zones in SQL. */
    val dayEpoch: Long,
    val rating: Int,
    val elapsedMs: Long,
    val source: Int,
    /** Package that was in the foreground when the card fired, empty for in-app reviews. */
    val triggerApp: String,
    val previousState: Int,
    val newIntervalDays: Int
)

/** Rolled-up counters for one local day, updated in the same transaction as each review. */
@Entity(tableName = "daily_stats")
data class DailyStatEntity(
    @PrimaryKey val dayEpoch: Long,
    val reviewed: Int = 0,
    val correct: Int = 0,
    val newLearned: Int = 0,
    val studyMillis: Long = 0,
    /** Cards the user postponed with the (limited) snooze budget. */
    val skips: Int = 0,
    /** Times the user tried to dismiss the card and was sent back by strict mode. */
    val blocks: Int = 0,
    val goal: Int = 0
)

/** An app whose launch should trigger a card, e.g. Instagram every 60 minutes. */
@Entity(tableName = "app_triggers")
data class AppTriggerEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val intervalMinutes: Int = 60,
    val cardsPerTrigger: Int = 3,
    val enabled: Boolean = true,
    val lastTriggeredAt: Long = 0,
    /**
     * Strict apps are closed again if the user walks away from the card, so the app stays
     * locked until the required cards are answered.
     */
    val strict: Boolean = true,
    val totalTriggers: Int = 0
)
