package com.anki.stepbystep.sched

import com.anki.stepbystep.data.db.CardEntity
import com.anki.stepbystep.data.db.CardState
import com.anki.stepbystep.data.db.Rating
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * SM-2 spaced repetition, matching Anki's default deck preset closely enough that a deck
 * imported mid-study keeps behaving the way its owner expects.
 */
object Scheduler {

    /** Minutes between the steps a new card walks through before graduating. */
    private val LEARNING_STEPS = intArrayOf(1, 10)
    private val RELEARNING_STEPS = intArrayOf(10)

    private const val GRADUATING_INTERVAL = 1
    private const val EASY_INTERVAL = 4
    private const val MIN_EASE = 1300
    private const val MAX_INTERVAL_DAYS = 3650
    private const val HARD_MULTIPLIER = 1.2
    private const val EASY_BONUS = 1.3
    private const val LAPSE_MULTIPLIER = 0.5
    const val LEECH_LAPSES = 8

    private const val MINUTE = 60_000L
    private const val DAY = 86_400_000L

    fun answer(card: CardEntity, rating: Int, now: Long = System.currentTimeMillis()): CardEntity =
        when (card.state) {
            CardState.NEW, CardState.LEARNING -> answerLearning(card, rating, now)
            CardState.RELEARNING -> answerRelearning(card, rating, now)
            else -> answerReview(card, rating, now)
        }.copy(reps = card.reps + 1, lastReviewedAt = now)

    private fun answerLearning(card: CardEntity, rating: Int, now: Long): CardEntity =
        when (rating) {
            Rating.AGAIN -> card.copy(
                state = CardState.LEARNING,
                learningStep = 0,
                dueAt = now + LEARNING_STEPS[0] * MINUTE
            )

            Rating.HARD -> card.copy(
                state = CardState.LEARNING,
                dueAt = now + LEARNING_STEPS[card.learningStep.coerceIn(0, LEARNING_STEPS.lastIndex)] * MINUTE
            )

            Rating.EASY -> graduate(card, EASY_INTERVAL, now)

            else -> {
                val nextStep = card.learningStep + 1
                if (nextStep >= LEARNING_STEPS.size) {
                    graduate(card, GRADUATING_INTERVAL, now)
                } else {
                    card.copy(
                        state = CardState.LEARNING,
                        learningStep = nextStep,
                        dueAt = now + LEARNING_STEPS[nextStep] * MINUTE
                    )
                }
            }
        }

    private fun graduate(card: CardEntity, intervalDays: Int, now: Long): CardEntity =
        card.copy(
            state = CardState.REVIEW,
            learningStep = 0,
            intervalDays = intervalDays,
            dueAt = now + intervalDays * DAY
        )

    private fun answerReview(card: CardEntity, rating: Int, now: Long): CardEntity {
        if (rating == Rating.AGAIN) {
            val lapses = card.lapses + 1
            // The post-relearning interval is decided now and reused when the card graduates.
            val reduced = max(1, (card.intervalDays * LAPSE_MULTIPLIER).roundToInt())
            return card.copy(
                state = CardState.RELEARNING,
                learningStep = 0,
                lapses = lapses,
                easeFactor = max(MIN_EASE, card.easeFactor - 200),
                intervalDays = reduced,
                dueAt = now + RELEARNING_STEPS[0] * MINUTE,
                isLeech = lapses >= LEECH_LAPSES
            )
        }

        val ease = card.easeFactor
        val current = max(1, card.intervalDays)
        val (nextInterval, nextEase) = when (rating) {
            Rating.HARD -> (current * HARD_MULTIPLIER).roundToInt() to max(MIN_EASE, ease - 150)
            Rating.EASY -> (current * ease / 1000.0 * EASY_BONUS).roundToInt() to (ease + 150)
            else -> (current * ease / 1000.0).roundToInt() to ease
        }

        val capped = fuzz(max(current + 1, nextInterval)).coerceIn(1, MAX_INTERVAL_DAYS)
        return card.copy(
            state = CardState.REVIEW,
            intervalDays = capped,
            easeFactor = nextEase,
            dueAt = now + capped * DAY
        )
    }

    private fun answerRelearning(card: CardEntity, rating: Int, now: Long): CardEntity =
        when (rating) {
            Rating.AGAIN -> card.copy(
                learningStep = 0,
                dueAt = now + RELEARNING_STEPS[0] * MINUTE
            )

            Rating.EASY -> graduate(card, max(1, card.intervalDays) + 1, now)

            else -> {
                val nextStep = card.learningStep + 1
                if (nextStep >= RELEARNING_STEPS.size) {
                    graduate(card, max(1, card.intervalDays), now)
                } else {
                    card.copy(
                        learningStep = nextStep,
                        dueAt = now + RELEARNING_STEPS[nextStep] * MINUTE
                    )
                }
            }
        }

    /** Spreads long intervals by a few percent so reviews do not pile up on the same day. */
    private fun fuzz(days: Int): Int {
        if (days < 3) return days
        val spread = max(1, (days * 0.05).roundToInt())
        return days + Random.nextInt(-spread, spread + 1)
    }

    /** Label for an answer button, e.g. "10 د" or "3 أيام" — shown before the user commits. */
    fun previewLabel(card: CardEntity, rating: Int): String {
        val now = System.currentTimeMillis()
        val next = answer(card, rating, now)
        val delta = (next.dueAt - now).coerceAtLeast(0)
        return when {
            delta < 60 * MINUTE -> "${(delta / MINUTE).coerceAtLeast(1)} د"
            delta < DAY -> "${delta / (60 * MINUTE)} س"
            delta < 30 * DAY -> "${delta / DAY} ي"
            delta < 365 * DAY -> "${(delta / DAY / 30.0).roundToInt()} ش"
            else -> "${(delta / DAY / 365.0).roundToInt()} سنة"
        }
    }
}
