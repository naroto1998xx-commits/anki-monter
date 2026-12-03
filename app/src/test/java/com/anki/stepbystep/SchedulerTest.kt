package com.anki.stepbystep

import com.anki.stepbystep.data.db.CardEntity
import com.anki.stepbystep.data.db.CardState
import com.anki.stepbystep.data.db.Rating
import com.anki.stepbystep.sched.Scheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulerTest {

    private val now = 1_700_000_000_000L
    private val day = 86_400_000L

    private fun card(
        state: Int = CardState.NEW,
        interval: Int = 0,
        ease: Int = 2500,
        lapses: Int = 0,
        step: Int = 0
    ) = CardEntity(
        id = 1,
        deckId = 1,
        ankiCardId = 1,
        ankiNoteId = 1,
        subDeck = "d",
        ordinal = 0,
        questionHtml = "q",
        answerHtml = "a",
        css = "",
        tags = "",
        preview = "",
        state = state,
        intervalDays = interval,
        easeFactor = ease,
        lapses = lapses,
        learningStep = step
    )

    @Test
    fun `a new card rated good moves to the next learning step`() {
        val result = Scheduler.answer(card(), Rating.GOOD, now)
        assertEquals(CardState.LEARNING, result.state)
        assertEquals(1, result.learningStep)
        assertEquals(now + 10 * 60_000L, result.dueAt)
    }

    @Test
    fun `a new card rated easy graduates straight to review`() {
        val result = Scheduler.answer(card(), Rating.EASY, now)
        assertEquals(CardState.REVIEW, result.state)
        assertEquals(4, result.intervalDays)
    }

    @Test
    fun `the last learning step graduates the card`() {
        val result = Scheduler.answer(card(state = CardState.LEARNING, step = 1), Rating.GOOD, now)
        assertEquals(CardState.REVIEW, result.state)
        assertEquals(1, result.intervalDays)
    }

    @Test
    fun `again on a learning card returns to the first step`() {
        val result = Scheduler.answer(card(state = CardState.LEARNING, step = 1), Rating.AGAIN, now)
        assertEquals(0, result.learningStep)
        assertEquals(now + 60_000L, result.dueAt)
    }

    @Test
    fun `a review card rated good grows by its ease factor`() {
        val result = Scheduler.answer(card(state = CardState.REVIEW, interval = 10), Rating.GOOD, now)
        // 10 days at ease 2.5 lands around 25, give or take the fuzz.
        assertTrue("was ${result.intervalDays}", result.intervalDays in 23..27)
        assertEquals(2500, result.easeFactor)
    }

    @Test
    fun `hard shrinks the growth and the ease`() {
        val result = Scheduler.answer(card(state = CardState.REVIEW, interval = 10), Rating.HARD, now)
        assertEquals(2350, result.easeFactor)
        assertTrue("was ${result.intervalDays}", result.intervalDays in 11..14)
    }

    @Test
    fun `an interval always moves forward by at least a day`() {
        val result = Scheduler.answer(card(state = CardState.REVIEW, interval = 1), Rating.HARD, now)
        assertTrue(result.intervalDays >= 2)
    }

    @Test
    fun `again on a review card lapses it into relearning`() {
        val result = Scheduler.answer(card(state = CardState.REVIEW, interval = 20), Rating.AGAIN, now)
        assertEquals(CardState.RELEARNING, result.state)
        assertEquals(1, result.lapses)
        assertEquals(2300, result.easeFactor)
        assertEquals(10, result.intervalDays)
        assertEquals(now + 10 * 60_000L, result.dueAt)
    }

    @Test
    fun `ease never drops below the floor`() {
        var current = card(state = CardState.REVIEW, interval = 5, ease = 1400)
        repeat(3) { current = Scheduler.answer(current, Rating.AGAIN, now) }
        assertTrue(current.easeFactor >= 1300)
    }

    @Test
    fun `repeated lapses flag the card as a leech`() {
        var current = card(state = CardState.REVIEW, interval = 5, lapses = 7)
        current = Scheduler.answer(current, Rating.AGAIN, now)
        assertEquals(8, current.lapses)
        assertTrue(current.isLeech)
    }

    @Test
    fun `relearning graduates back to review at the reduced interval`() {
        val relearning = card(state = CardState.RELEARNING, interval = 10)
        val result = Scheduler.answer(relearning, Rating.GOOD, now)
        assertEquals(CardState.REVIEW, result.state)
        assertEquals(now + 10 * day, result.dueAt)
    }

    @Test
    fun `every answer counts as a repetition`() {
        assertEquals(1, Scheduler.answer(card(), Rating.GOOD, now).reps)
    }
}
