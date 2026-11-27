package app.flashcards.domain.browse

import app.flashcards.domain.model.Card
import app.flashcards.domain.srs.FsrsState
import app.flashcards.domain.srs.SrsState
import app.flashcards.domain.srs.StudyCalendar
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class CardBrowserTest {
  private val calendar = StudyCalendar(ZoneId.of("Europe/Zurich"))
  private val today = LocalDate.of(2026, 11, 26)
  private val noon = calendar.startOf(today).plus(Duration.ofHours(8)) // 12:00 local

  private fun card(id: Long, front: String, srs: SrsState, back: String = "", notes: String = "") =
    Card(id = id, deckId = 1, front = front, back = back, notes = notes, srs = srs, createdAt = noon.minusSeconds(100 - id), updatedAt = noon)

  private fun new() = SrsState.newCard(noon)

  /** A review card last seen [ago] days ago and due in [inDays] days (from noon today). */
  private fun review(inDays: Long, ago: Long = 3) =
    SrsState(FsrsState.Review, null, 5.0, 5.0, due = noon.plus(Duration.ofDays(inDays)), lastReview = noon.minus(Duration.ofDays(ago)))

  private fun list(cards: List<Card>, q: String = "", f: CardFilter = CardFilter.All) =
    CardBrowser.filter(cards, q, f, calendar, today).map { it.id }

  @Test
  fun searchesFrontBackAndNotesIgnoringCase() {
    val cards =
      listOf(
        card(1, "der Schmetterling", new(), back = "butterfly"),
        card(2, "die Straße", new(), back = "street", notes = "noun · fem."),
        card(3, "vergessen", new(), back = "to forget", notes = "verb"),
      )
    assertEquals(listOf(1L), list(cards, "SCHMETTER"))
    assertEquals(listOf(2L), list(cards, " street "))
    assertEquals(listOf(2L), list(cards, "fem."))
    assertEquals(listOf(1L, 2L, 3L), list(cards, "   "))
    assertEquals(emptyList<Long>(), list(cards, "xyz"))
  }

  @Test
  fun filtersByTab() {
    val mature = SrsState(FsrsState.Review, null, 40.0, 5.0, due = noon.plus(Duration.ofDays(10)), lastReview = noon.minus(Duration.ofDays(30)))
    val learning = SrsState(FsrsState.Learning, 1, 1.0, 5.0, due = noon.plus(Duration.ofMinutes(10)), lastReview = noon)
    val cards =
      listOf(
        card(1, "a", new()),
        card(2, "b", review(0)),
        card(3, "c", review(4)),
        card(4, "d", mature),
        card(5, "e", learning),
        card(6, "f", review(-3)), // overdue
      )
    assertEquals(listOf(6L, 2L, 5L), list(cards, f = CardFilter.Due))
    assertEquals(listOf(1L), list(cards, f = CardFilter.New))
    assertEquals(listOf(4L), list(cards, f = CardFilter.Mature))
    // All: due today (soonest first), then new, then later by due date.
    assertEquals(listOf(6L, 2L, 5L, 1L, 3L, 4L), list(cards))
  }

  @Test
  fun dueLabelsMatchTheDesign() {
    fun label(inDays: Long) = CardBrowser.dueLabel(review(inDays), calendar, today)
    assertEquals(DueLabel.New, CardBrowser.dueLabel(new(), calendar, today))
    assertEquals(DueLabel.Today, label(-5))
    assertEquals(DueLabel.Today, label(0))
    assertEquals(DueLabel.Tomorrow, label(1))
    assertEquals(DueLabel.InDays(2), label(2))
    assertEquals(DueLabel.InDays(13), label(13))
    assertEquals(DueLabel.InWeeks(2), label(14))
    assertEquals(DueLabel.InWeeks(3), label(21))
    assertEquals(DueLabel.InWeeks(5), label(35))
  }

  @Test
  fun dueLabelUsesStudyDays() {
    // 02:00 tomorrow is still today's study day (it rolls over at 04:00).
    val early = review(0).copy(due = calendar.startOf(today.plusDays(1)).minus(Duration.ofHours(2)))
    assertEquals(DueLabel.Today, CardBrowser.dueLabel(early, calendar, today))
    val afterRollover = review(0).copy(due = calendar.startOf(today.plusDays(1)))
    assertEquals(DueLabel.Tomorrow, CardBrowser.dueLabel(afterRollover, calendar, today))
  }

  @Test
  fun maturityFillsUpOverTwentyOneDays() {
    assertEquals(0f, CardBrowser.maturity(new()))
    val r = SrsState(FsrsState.Review, null, 5.0, 5.0, due = Instant.EPOCH.plus(Duration.ofDays(7)), lastReview = Instant.EPOCH)
    assertEquals(1f / 3, CardBrowser.maturity(r), 1e-6f)
    assertEquals(1f, CardBrowser.maturity(r.copy(due = Instant.EPOCH.plus(Duration.ofDays(60)))))
  }
}
