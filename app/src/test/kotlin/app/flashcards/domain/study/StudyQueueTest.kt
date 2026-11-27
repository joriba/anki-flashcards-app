package app.flashcards.domain.study

import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Direction
import app.flashcards.domain.srs.FsrsState
import app.flashcards.domain.srs.SrsState
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyQueueTest {
  private val now = Instant.parse("2026-11-26T08:00:00Z")
  private val endOfToday = Instant.parse("2026-11-27T03:00:00Z")

  private fun card(id: Long, srs: SrsState, created: Instant = now.minusSeconds(id)) =
    Card(id = id, deckId = 1, front = "f$id", back = "b$id", srs = srs, createdAt = created, updatedAt = created)

  private fun new(id: Long, created: Instant) = card(id, SrsState.newCard(created), created)

  private fun studied(id: Long, due: Instant, state: FsrsState = FsrsState.Review) =
    card(id, SrsState(fsrsState = state, step = null, stability = 3.0, difficulty = 5.0, due = due, lastReview = now.minus(Duration.ofDays(3))))

  private fun mins(m: Long) = now.plus(Duration.ofMinutes(m))

  /** Forward only, as in a deck that doesn't study reverse. */
  private fun items(vararg cards: Card) = StudyItem.of(cards.toList(), studyReverse = false)

  private fun items(cards: List<Card>) = StudyItem.of(cards, studyReverse = false)

  @Test
  fun overdueFirstThenNewOldestFirstThenLaterLearning() {
    val cards =
      listOf(
        studied(1, mins(10), FsrsState.Learning), // later today
        new(2, now.minusSeconds(10)),
        studied(3, mins(-60)), // overdue review
        new(4, now.minusSeconds(100)), // older new card
        studied(5, mins(-5), FsrsState.Relearning),
        studied(6, now.plus(Duration.ofDays(2))), // not due
      )
    val order = mutableListOf<Long>()
    var remaining = items(cards)
    while (true) {
      val next = StudyQueue.next(remaining, now, endOfToday) ?: break
      if (next.ahead) break
      order += next.card.id
      remaining = remaining - next.item
    }
    assertEquals(listOf(3L, 5L, 4L, 2L, 1L), order)
  }

  @Test
  fun dueTodayCountsNewAndEverythingDueBeforeTheDayEnds() {
    val cards = listOf(new(1, now), studied(2, mins(30)), studied(3, endOfToday), studied(4, endOfToday.minusSeconds(1)))
    assertEquals(listOf(1L, 2L, 4L), StudyQueue.dueToday(items(cards), endOfToday).map { it.card.id })
  }

  @Test
  fun theCardJustGradedDoesNotComeStraightBack() {
    val again = studied(1, mins(1), FsrsState.Relearning)
    val other = studied(2, mins(5), FsrsState.Learning)
    assertEquals(2L, StudyQueue.next(items(again, other), now, endOfToday, lastCardId = 1)!!.card.id)
    // …unless it's the only card left.
    assertEquals(1L, StudyQueue.next(items(again), now, endOfToday, lastCardId = 1)!!.card.id)
  }

  @Test
  fun whenNothingIsDueItStudiesAheadBySoonestDue() {
    val cards = listOf(studied(1, now.plus(Duration.ofDays(5))), studied(2, now.plus(Duration.ofDays(1))))
    val next = StudyQueue.next(items(cards), now, endOfToday)!!
    assertTrue(next.ahead)
    assertEquals(2L, next.card.id)
    assertEquals(1L, StudyQueue.next(items(cards), now, endOfToday, lastCardId = 2)!!.card.id)
  }

  @Test
  fun dueCardsAreNeverMarkedAhead() {
    assertFalse(StudyQueue.next(items(new(1, now)), now, endOfToday)!!.ahead)
  }

  @Test
  fun anEmptyDeckHasNothing() {
    assertNull(StudyQueue.next(emptyList(), now, endOfToday))
  }

  // ---- Reverse ----

  private fun withReverse(c: Card, reverse: SrsState = SrsState.newCard(c.createdAt)) = c.copy(reverse = reverse)

  @Test
  fun reverseOnlyWhenTheDeckStudiesItAndOnceTheFrontWasStudied() {
    val learnt = withReverse(studied(1, now.plus(Duration.ofDays(3))))
    val fresh = withReverse(new(2, now))
    assertEquals(2, StudyItem.of(listOf(learnt, fresh), studyReverse = false).size)
    val both = StudyItem.of(listOf(learnt, fresh), studyReverse = true)
    assertEquals(
      listOf(1L to Direction.Forward, 2L to Direction.Forward, 1L to Direction.Reverse),
      both.map { it.card.id to it.direction },
    )
    // The reverse side has its own schedule: new, while the front is days away.
    val reverse = both.last()
    assertTrue(reverse.srs.isNew)
    assertEquals(Direction.Reverse, StudyQueue.next(both - both[1], now, endOfToday)!!.item.direction)
  }

  @Test
  fun aCardsOtherSideNeverFollowsItDirectly() {
    val a = withReverse(studied(1, mins(-10)), reverse = SrsState(step = null, fsrsState = FsrsState.Review, stability = 2.0, difficulty = 5.0, due = mins(-20), lastReview = now.minus(Duration.ofDays(2))))
    val b = studied(2, mins(-5))
    val queue = StudyItem.of(listOf(a, b), studyReverse = true)
    // Most overdue is a's reverse; with a's front just graded, b comes first.
    assertEquals(Direction.Reverse, StudyQueue.next(queue, now, endOfToday)!!.item.direction)
    assertEquals(2L, StudyQueue.next(queue, now, endOfToday, lastCardId = 1)!!.card.id)
  }
}
