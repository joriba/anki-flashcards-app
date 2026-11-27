package app.flashcards.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DeckDao {
  @Insert suspend fun insert(deck: DeckEntity): Long

  @Update suspend fun update(deck: DeckEntity)

  @Query("DELETE FROM decks WHERE id = :id") suspend fun delete(id: Long)

  @Query("SELECT * FROM decks WHERE id = :id") suspend fun get(id: Long): DeckEntity?

  @Query("SELECT * FROM decks ORDER BY createdAt, id") fun observeAll(): Flow<List<DeckEntity>>
}

@Dao
interface CardDao {
  @Insert suspend fun insert(card: CardEntity): Long

  @Update suspend fun update(card: CardEntity)

  @Query("DELETE FROM cards WHERE id = :id") suspend fun delete(id: Long)

  @Query("SELECT * FROM cards WHERE id = :id") suspend fun get(id: Long): CardEntity?

  @Transaction
  @Query("SELECT * FROM cards WHERE id = :id")
  suspend fun getWithExamples(id: Long): CardWithExamples?

  @Transaction
  @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY createdAt DESC, id DESC")
  fun observeDeck(deckId: Long): Flow<List<CardWithExamples>>

  /**
   * Every schedule that is being studied: all forward ones, plus the reverse ones of decks that
   * study reverse, once their forward side has been studied (see StudyItems).
   */
  @Query(
    "SELECT deckId, fsrsState, step, due, lastReview, 0 AS reverse FROM cards " +
      "UNION ALL " +
      "SELECT c.deckId, r.fsrsState, r.step, r.due, r.lastReview, 1 AS reverse FROM reverse_schedules r " +
      "JOIN cards c ON c.id = r.cardId JOIN decks d ON d.id = c.deckId " +
      "WHERE d.studyReverse = 1 AND c.lastReview IS NOT NULL"
  )
  fun observeSchedule(): Flow<List<ScheduleRow>>

  @Query(
    "SELECT deckId, fsrsState, step, due, lastReview, 0 AS reverse FROM cards WHERE deckId = :deckId " +
      "UNION ALL " +
      "SELECT c.deckId, r.fsrsState, r.step, r.due, r.lastReview, 1 AS reverse FROM reverse_schedules r " +
      "JOIN cards c ON c.id = r.cardId JOIN decks d ON d.id = c.deckId " +
      "WHERE c.deckId = :deckId AND d.studyReverse = 1 AND c.lastReview IS NOT NULL"
  )
  suspend fun schedule(deckId: Long): List<ScheduleRow>

  @Insert suspend fun insertReverse(schedule: ReverseScheduleEntity)

  @Update suspend fun updateReverse(schedule: ReverseScheduleEntity)

  @Query("SELECT * FROM reverse_schedules WHERE cardId = :cardId") suspend fun reverse(cardId: Long): ReverseScheduleEntity?

  @Insert suspend fun insertExamples(examples: List<ExampleEntity>)

  @Query("DELETE FROM examples WHERE cardId = :cardId") suspend fun deleteExamples(cardId: Long)

  /** File names of all card photos (to clean up files no card uses any more). */
  @Query("SELECT imageRef FROM cards WHERE imageKind = 'Photo' AND imageRef IS NOT NULL")
  suspend fun photoNames(): List<String>
}

@Dao
interface ReviewDao {
  @Insert suspend fun insert(review: ReviewEntity): Long

  @Query("SELECT * FROM reviews WHERE deckId = :deckId AND reviewedAt >= :from AND reviewedAt < :to ORDER BY reviewedAt")
  suspend fun between(deckId: Long, from: Long, to: Long): List<ReviewEntity>

  @Query("SELECT * FROM reviews WHERE deckId = :deckId AND reviewedAt >= :from AND reviewedAt < :to ORDER BY reviewedAt")
  fun observeBetween(deckId: Long, from: Long, to: Long): Flow<List<ReviewEntity>>

  /** All review times, newest first (for the streak, across decks). */
  @Query("SELECT reviewedAt FROM reviews ORDER BY reviewedAt DESC")
  fun observeTimes(): Flow<List<Long>>
}
