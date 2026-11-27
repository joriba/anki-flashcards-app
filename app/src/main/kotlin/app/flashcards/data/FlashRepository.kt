package app.flashcards.data

import androidx.room.withTransaction
import app.flashcards.data.db.DeckEntity
import app.flashcards.data.db.FlashDatabase
import app.flashcards.data.db.ReviewEntity
import app.flashcards.data.db.newCardEntity
import app.flashcards.data.db.srs
import app.flashcards.data.db.toDomain
import app.flashcards.data.db.toEntities
import app.flashcards.data.db.toReverseEntity
import app.flashcards.data.db.toSrs
import app.flashcards.data.db.withContent
import app.flashcards.data.db.withSrs
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Direction
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.Grade
import app.flashcards.domain.srs.Srs
import app.flashcards.domain.srs.SrsState
import app.flashcards.domain.srs.StudyCalendar
import app.flashcards.domain.stats.DayStats
import app.flashcards.domain.stats.DueCounts
import app.flashcards.domain.stats.DueRules
import app.flashcards.domain.stats.Streak
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** A deck with what Home needs to show for it. */
data class DeckOverview(val deck: Deck, val totalCards: Int, val due: DueCounts)

/**
 * The app's single source of truth: decks, cards, grading and statistics, all on-device.
 * Time comes from [clock] and day boundaries from [calendar], so behaviour is testable.
 */
class FlashRepository(
  private val db: FlashDatabase,
  private val srs: Srs,
  private val clock: Clock,
  val calendar: StudyCalendar,
) {
  fun now(): Instant = clock.instant()

  fun today(): LocalDate = calendar.dayOf(now())

  // ---- Decks ----

  fun observeDeckOverviews(): Flow<List<DeckOverview>> =
    combine(db.decks().observeAll(), db.cards().observeSchedule()) { decks, rows ->
      val endOfToday = calendar.endOf(today())
      val byDeck = rows.groupBy { it.deckId }
      decks.map { d ->
        val cards = byDeck[d.id].orEmpty()
        DeckOverview(d.toDomain(), cards.count { !it.reverse }, DueRules.count(cards.map { it.toSrs() }, endOfToday))
      }
    }

  suspend fun deck(id: Long): Deck? = db.decks().get(id)?.toDomain()

  suspend fun createDeck(front: Language, back: Language, name: String = Deck.defaultName(front, back)): Deck {
    require(name.isNotBlank()) { "A deck needs a name" }
    val entity = DeckEntity(name = name.trim(), frontLang = front.code, backLang = back.code, createdAt = now().toEpochMilli())
    return entity.copy(id = db.decks().insert(entity)).toDomain()
  }

  suspend fun renameDeck(id: Long, name: String) {
    require(name.isNotBlank()) { "A deck needs a name" }
    val d = db.decks().get(id) ?: throw NoSuchElementException("No deck $id")
    db.decks().update(d.copy(name = name.trim()))
  }

  /** Turns studying back → front on or off; each card's reverse progress is kept either way. */
  suspend fun setStudyReverse(id: Long, on: Boolean) {
    val d = db.decks().get(id) ?: throw NoSuchElementException("No deck $id")
    db.decks().update(d.copy(studyReverse = on))
  }

  /** Deletes the deck with all its cards and review history. */
  suspend fun deleteDeck(id: Long) = db.decks().delete(id)

  // ---- Cards ----

  fun observeCards(deckId: Long): Flow<List<Card>> =
    db.cards().observeDeck(deckId).map { list -> list.map { it.toDomain() } }

  suspend fun card(id: Long): Card? = db.cards().getWithExamples(id)?.toDomain()

  suspend fun addCard(deckId: Long, content: CardContent): Card {
    val c = content.normalized()
    val now = now()
    val id =
      db.withTransaction {
        val id = db.cards().insert(newCardEntity(deckId, SrsState.newCard(now), now).withContent(c, now))
        db.cards().insertExamples(c.examples.toEntities(id))
        db.cards().insertReverse(SrsState.newCard(now).toReverseEntity(id))
        id
      }
    return card(id)!!
  }

  /** Replaces a card's content (including all examples); its schedule is kept. */
  suspend fun updateCard(id: Long, content: CardContent): Card {
    val c = content.normalized()
    db.withTransaction {
      val existing = db.cards().get(id) ?: throw NoSuchElementException("No card $id")
      db.cards().update(existing.withContent(c, now()))
      db.cards().deleteExamples(id)
      db.cards().insertExamples(c.examples.toEntities(id))
    }
    return card(id)!!
  }

  /** Deletes a card; its past reviews stay in the statistics. */
  suspend fun deleteCard(id: Long) = db.cards().delete(id)

  /** Photo files still used by some card. */
  suspend fun photosInUse(): Set<String> = db.cards().photoNames().toSet()

  // ---- Studying ----

  /**
   * Records a review: reschedules the card with FSRS and logs the grade.
   * [durationMillis] is the time spent on the card, for the minutes statistic.
   */
  suspend fun grade(cardId: Long, grade: Grade, durationMillis: Long, direction: Direction = Direction.Forward): Card {
    db.withTransaction {
      val entity = db.cards().get(cardId) ?: throw NoSuchElementException("No card $cardId")
      val at = now()
      val reverse = if (direction == Direction.Reverse) db.cards().reverse(cardId) ?: throw NoSuchElementException("No reverse $cardId") else null
      val before = reverse?.srs() ?: entity.srs()
      val after = srs.review(before, grade, at)
      if (reverse != null) db.cards().updateReverse(after.toReverseEntity(cardId)) else db.cards().update(entity.withSrs(after, at))
      db.reviews().insert(
        ReviewEntity(
          cardId = cardId,
          deckId = entity.deckId,
          grade = grade,
          phaseBefore = before.phase,
          reviewedAt = at.toEpochMilli(),
          durationMillis = durationMillis.coerceIn(0, MAX_REVIEW_MILLIS),
          // Not due until a later day: the learner is studying ahead.
          ahead = !before.isNew && !before.due.isBefore(calendar.endOf(calendar.dayOf(at))),
          direction = direction,
        )
      )
    }
    return card(cardId)!!
  }

  // ---- Statistics ----

  suspend fun dayStats(deckId: Long, day: LocalDate): DayStats {
    val logs = db.reviews().between(deckId, calendar.startOf(day).toEpochMilli(), calendar.endOf(day).toEpochMilli())
    return DayStats.from(day, logs.map { it.toDomain() })
  }

  /** Number of reviews per day over [days] (for the weekly bars on Home). */
  fun observeReviewsPerDay(deckId: Long, days: List<LocalDate>): Flow<Map<LocalDate, Int>> {
    require(days.isNotEmpty())
    val from = calendar.startOf(days.min()).toEpochMilli()
    val to = calendar.endOf(days.max()).toEpochMilli()
    return db.reviews().observeBetween(deckId, from, to).map { logs ->
      val perDay = logs.groupingBy { calendar.dayOf(Instant.ofEpochMilli(it.reviewedAt)) }.eachCount()
      days.associateWith { perDay[it] ?: 0 }
    }
  }

  /** How many already-studied cards come back on [day] (for future days in Statistics). */
  suspend fun scheduledOn(deckId: Long, day: LocalDate): Int =
    db.cards().schedule(deckId).count { row ->
      row.lastReview != null && calendar.dayOf(Instant.ofEpochMilli(row.due)) == day
    }

  /** Consecutive study days across all decks. */
  fun observeStreak(): Flow<Int> =
    db.reviews().observeTimes().map { times ->
      Streak.length(times.mapTo(HashSet()) { calendar.dayOf(Instant.ofEpochMilli(it)) }, today())
    }

  private fun CardContent.normalized() =
    copy(
      front = front.trim(),
      back = back.trim(),
      notes = notes.trim(),
      pronunciation = pronunciation.trim(),
      details = details.trim(),
      examples =
        examples
          .map { it.copy(text = it.text.trim(), translation = it.translation.trim()) }
          .filter { it.text.isNotEmpty() || it.translation.isNotEmpty() },
    )

  companion object {
    /** A card left open for longer than this is counted as this long (phone put down). */
    const val MAX_REVIEW_MILLIS = 5 * 60_000L
  }
}
