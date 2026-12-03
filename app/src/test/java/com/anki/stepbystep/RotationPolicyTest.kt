package com.anki.stepbystep

import com.anki.stepbystep.data.db.CardRotationEntry
import com.anki.stepbystep.sched.RotationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RotationPolicyTest {

    private val day = 86_400_000L

    @Test
    fun `cards shown today are never selected again`() {
        val start = 20 * day
        val entries = listOf(
            CardRotationEntry(id = 1, lastReviewedAt = start + 1_000),
            CardRotationEntry(id = 2, lastReviewedAt = 0),
            CardRotationEntry(id = 3, lastReviewedAt = start - day)
        )

        val selected = RotationPolicy.selectIds(entries, start, 10)

        assertEquals(listOf(2L, 3L), selected)
    }

    @Test
    fun `never shown cards are exhausted before a second pass`() {
        val start = 20 * day
        val entries = listOf(
            CardRotationEntry(id = 1, lastReviewedAt = start - 5 * day),
            CardRotationEntry(id = 2, lastReviewedAt = 0),
            CardRotationEntry(id = 3, lastReviewedAt = 0)
        )

        val selected = RotationPolicy.selectIds(entries, start, 3)

        assertEquals(listOf(2L, 3L, 1L), selected)
    }

    @Test
    fun `eight cards a day traverse two thousand cards without repetition`() {
        var entries = (1L..2_000L).map { CardRotationEntry(id = it, lastReviewedAt = 0) }
        val firstPass = LinkedHashSet<Long>()
        val firstDay = RotationPolicy.selectIds(entries, day, 8)

        repeat(250) { dayIndex ->
            val dayStart = (dayIndex + 1L) * day
            val selected = RotationPolicy.selectIds(entries, dayStart, 8)
            assertEquals(8, selected.size)
            assertTrue("a card repeated before the deck was exhausted", selected.none(firstPass::contains))
            firstPass += selected
            val selectedSet = selected.toHashSet()
            entries = entries.map {
                if (it.id in selectedSet) it.copy(lastReviewedAt = dayStart + 1_000) else it
            }
        }

        assertEquals(2_000, firstPass.size)
        val secondPass = RotationPolicy.selectIds(entries, 251L * day, 8)
        assertEquals(firstDay, secondPass)
    }
}
