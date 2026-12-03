package com.anki.stepbystep.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Lightweight row used to build a rotation without loading every card's HTML into memory. */
data class CardRotationEntry(val id: Long, val lastReviewedAt: Long)

@Dao
interface DeckDao {
    @Insert
    suspend fun insert(deck: DeckEntity): Long

    @Query("UPDATE decks SET cardCount = :count WHERE id = :deckId")
    suspend fun setCardCount(deckId: Long, count: Int)

    @Query("SELECT * FROM decks ORDER BY importedAt DESC")
    fun observeAll(): Flow<List<DeckEntity>>

    @Query("SELECT * FROM decks ORDER BY importedAt DESC")
    suspend fun all(): List<DeckEntity>

    @Query("SELECT * FROM decks WHERE id = :deckId")
    suspend fun byId(deckId: Long): DeckEntity?

    @Query("SELECT * FROM decks WHERE id = :deckId")
    fun observeById(deckId: Long): Flow<DeckEntity?>

    @Query("DELETE FROM decks WHERE id = :deckId")
    suspend fun delete(deckId: Long)
}

@Dao
interface CardDao {
    @Insert
    suspend fun insertAll(cards: List<CardEntity>)

    /** Blocking variant: the importer streams cards from a synchronous cursor callback. */
    @Insert
    fun insertAllNow(cards: List<CardEntity>)

    @Update
    suspend fun update(card: CardEntity)

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun byId(id: Long): CardEntity?

    @Query("SELECT id, lastReviewedAt FROM cards WHERE deckId = :deckId AND state != 4")
    suspend fun rotationEntries(deckId: Long): List<CardRotationEntry>

    @Query("SELECT * FROM cards WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<CardEntity>

    @Query("SELECT count(*) FROM cards WHERE deckId = :deckId AND state != 4 AND lastReviewedAt < :dayStart")
    suspend fun countAvailableInRotation(deckId: Long, dayStart: Long): Int

    @Query("SELECT count(*) FROM cards WHERE deckId = :deckId AND state != 4 AND lastReviewedAt = 0")
    suspend fun countNeverShown(deckId: Long): Int

    /**
     * Cards already in a learning or review state whose time has come. Ordered by due time so
     * the most overdue material is what interrupts the user first.
     */
    @Query(
        """
        SELECT * FROM cards
        WHERE deckId = :deckId AND state IN (1, 2, 3) AND dueAt <= :now
        ORDER BY dueAt ASC
        LIMIT :limit
        """
    )
    suspend fun dueCards(deckId: Long, now: Long, limit: Int): List<CardEntity>

    /** Cards never studied, in the order Anki had them queued. */
    @Query("SELECT * FROM cards WHERE deckId = :deckId AND state = 0 ORDER BY id ASC LIMIT :limit")
    suspend fun newCards(deckId: Long, limit: Int): List<CardEntity>

    @Query("SELECT count(*) FROM cards WHERE deckId = :deckId AND state IN (1, 2, 3) AND dueAt <= :now")
    suspend fun countDue(deckId: Long, now: Long): Int

    @Query("SELECT count(*) FROM cards WHERE deckId = :deckId AND state IN (1, 2, 3) AND dueAt <= :now")
    fun observeCountDue(deckId: Long, now: Long): Flow<Int>

    @Query("SELECT count(*) FROM cards WHERE deckId = :deckId AND state = 0")
    suspend fun countNew(deckId: Long): Int

    @Query("SELECT count(*) FROM cards WHERE deckId = :deckId")
    suspend fun countAll(deckId: Long): Int

    @Query("SELECT count(*) FROM cards WHERE deckId = :deckId AND state = 2")
    suspend fun countMature(deckId: Long): Int

    @Query("SELECT count(*) FROM cards WHERE deckId = :deckId AND isLeech = 1")
    suspend fun countLeeches(deckId: Long): Int

    @Query("SELECT * FROM cards WHERE deckId = :deckId AND isLeech = 1 ORDER BY lapses DESC LIMIT :limit")
    suspend fun leeches(deckId: Long, limit: Int): List<CardEntity>

    @Query("UPDATE cards SET state = 4 WHERE id = :cardId")
    suspend fun suspend(cardId: Long)

    @Query("UPDATE cards SET state = 0, dueAt = 0, intervalDays = 0, easeFactor = 2500, reps = 0, lapses = 0, learningStep = 0, isLeech = 0 WHERE deckId = :deckId")
    suspend fun resetProgress(deckId: Long)
}

@Dao
abstract class ReviewDao {
    @Insert
    abstract suspend fun insert(log: ReviewLogEntity): Long

    @Query("SELECT * FROM daily_stats WHERE dayEpoch = :day")
    abstract suspend fun statFor(day: Long): DailyStatEntity?

    @Query("SELECT * FROM daily_stats WHERE dayEpoch = :day")
    abstract fun observeStatFor(day: Long): Flow<DailyStatEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertStat(stat: DailyStatEntity)

    @Query("SELECT * FROM daily_stats WHERE dayEpoch BETWEEN :from AND :to ORDER BY dayEpoch ASC")
    abstract suspend fun statsBetween(from: Long, to: Long): List<DailyStatEntity>

    @Query("SELECT * FROM daily_stats WHERE dayEpoch BETWEEN :from AND :to ORDER BY dayEpoch ASC")
    abstract fun observeStatsBetween(from: Long, to: Long): Flow<List<DailyStatEntity>>

    @Query("SELECT * FROM daily_stats WHERE reviewed > 0 ORDER BY dayEpoch DESC LIMIT :limit")
    abstract suspend fun recentActiveDays(limit: Int): List<DailyStatEntity>

    @Query(
        """
        SELECT triggerApp AS app, count(*) AS total FROM review_log
        WHERE dayEpoch BETWEEN :from AND :to AND triggerApp != ''
        GROUP BY triggerApp ORDER BY total DESC LIMIT :limit
        """
    )
    abstract suspend fun topTriggerApps(from: Long, to: Long, limit: Int): List<AppReviewCount>

    /**
     * Adds one review to the day's rollup. Kept in a transaction with the log insert so the
     * chart totals can never drift from the underlying reviews.
     */
    @Transaction
    open suspend fun record(
        log: ReviewLogEntity,
        wasCorrect: Boolean,
        wasNew: Boolean,
        goal: Int
    ) {
        insert(log)
        val base = statFor(log.dayEpoch) ?: DailyStatEntity(dayEpoch = log.dayEpoch, goal = goal)
        upsertStat(
            base.copy(
                reviewed = base.reviewed + 1,
                correct = base.correct + if (wasCorrect) 1 else 0,
                newLearned = base.newLearned + if (wasNew) 1 else 0,
                studyMillis = base.studyMillis + log.elapsedMs,
                goal = goal
            )
        )
    }

    @Transaction
    open suspend fun recordSkip(day: Long, goal: Int) {
        val base = statFor(day) ?: DailyStatEntity(dayEpoch = day, goal = goal)
        upsertStat(base.copy(skips = base.skips + 1, goal = goal))
    }

    @Transaction
    open suspend fun recordBlock(day: Long, goal: Int) {
        val base = statFor(day) ?: DailyStatEntity(dayEpoch = day, goal = goal)
        upsertStat(base.copy(blocks = base.blocks + 1, goal = goal))
    }
}

class AppReviewCount(val app: String, val total: Int)

@Dao
interface TriggerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(trigger: AppTriggerEntity)

    @Query("SELECT * FROM app_triggers ORDER BY label ASC")
    fun observeAll(): Flow<List<AppTriggerEntity>>

    @Query("SELECT * FROM app_triggers WHERE enabled = 1")
    suspend fun enabled(): List<AppTriggerEntity>

    @Query("SELECT * FROM app_triggers WHERE packageName = :pkg")
    suspend fun byPackage(pkg: String): AppTriggerEntity?

    @Query("UPDATE app_triggers SET lastTriggeredAt = :at, totalTriggers = totalTriggers + 1 WHERE packageName = :pkg")
    suspend fun markTriggered(pkg: String, at: Long)

    @Query("DELETE FROM app_triggers WHERE packageName = :pkg")
    suspend fun delete(pkg: String)
}
