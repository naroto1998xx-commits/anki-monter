package com.anki.stepbystep.sched

import com.anki.stepbystep.data.db.CardRotationEntry

/**
 * Selects cards for a full-deck rotation.
 *
 * Never-seen cards are exhausted first. Once every active card has appeared, the oldest shown
 * cards start the next pass. A card shown today is excluded so reopening the app or starting
 * several overlay sessions cannot repeat it before the next local day.
 */
object RotationPolicy {

    fun selectIds(
        entries: List<CardRotationEntry>,
        dayStartMillis: Long,
        limit: Int
    ): List<Long> {
        if (limit <= 0) return emptyList()
        return entries.asSequence()
            .filter { it.lastReviewedAt < dayStartMillis }
            .sortedWith(compareBy<CardRotationEntry> { it.lastReviewedAt }.thenBy { it.id })
            .take(limit)
            .map { it.id }
            .toList()
    }
}
