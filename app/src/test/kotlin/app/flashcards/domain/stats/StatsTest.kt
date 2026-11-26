package app.flashcards.domain.stats

import app.flashcards.domain.model.ReviewEntry
import app.flashcards.domain.srs.CardPhase
import app.flashcards.domain.srs.FsrsState
import app.flashcards.domain.srs.Grade
import app.flashcards.domain.srs.SrsState
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsTest {
  private val now = Instant.parse("2026-11-26T10:00:00Z")
  private val endOfToday = Instant.parse("2026-11-27T03:00:00Z")
  private val day = LocalDate.of(2026, 11, 26)

  private fun studied(state: FsrsState, due: Instant) =
    SrsState(state, null, 3.0, 5.0, due = due, lastReview = now.minus(Duration.ofDays(3)))

  @Test
  fun `new cards are always due, others only before the day ends`() {
    assertEquals(CardPhase.New, DueRules.classify(SrsState.newCard(now.plus(Duration.ofDays(9))), endOfToday))
    assertEquals(CardPhase.Learning, DueRules.classify(studied(FsrsState.Learning, now.plus(Duration.ofMinutes(10))), endOfToday))
    assertEquals(CardPhase.Learning, DueRules.classify(studied(FsrsState.Relearning, now), endOfToday))
    assertEquals(CardPhase.Review, DueRules.classify(studied(FsrsState.Review, now.minus(Duration.ofDays(2))), endOfToday))
    assertNull(DueRules.classify(studied(FsrsState.Review, endOfToday), endOfToday))
    assertNull(DueRules.classify(studied(FsrsState.Learning, endOfToday.plusSeconds(1)), endOfToday))
  }

  @Test
  fun `due counts add up per bucket`() {
    val cards = listOf(
      SrsState.newCard(now),
      studied(FsrsState.Learning, now),
      studied(FsrsState.Learning, now),
      studied(FsrsState.Review, now),
      studied(FsrsState.Review, now.plus(Duration.ofDays(5))),
    )
    val counts = DueRules.count(cards, endOfToday)
    assertEquals(DueCounts(new = 1, learn = 2, review = 1), counts)
    assertEquals(4, counts.total)
    assertEquals(DueCounts(2, 4, 2), counts + counts)
  }

  private fun log(grade: Grade, phase: CardPhase = CardPhase.Review, seconds: Long = 25) =
    ReviewEntry(1, 1, grade, phase, now, seconds * 1000, ahead = false)

  @Test
  fun `day stats match the design's Monday example`() {
    // Design: Know 15, Again 4, Hard 3, Easy 2 → 24 cards, 83% recalled; mix NEW 3 / LEARN 6 / REVIEW 15.
    val logs =
      List(15) { log(Grade.Know, if (it < 3) CardPhase.New else CardPhase.Review) } +
        List(4) { log(Grade.Again, CardPhase.Learning) } +
        List(3) { log(Grade.Hard, if (it < 2) CardPhase.Learning else CardPhase.Mature) } +
        List(2) { log(Grade.Easy, CardPhase.Review) }
    val s = DayStats.from(day, logs)
    assertEquals(24, s.reviews)
    assertEquals(83, s.recalledPercent)
    assertEquals(mapOf(Grade.Again to 4, Grade.Hard to 3, Grade.Know to 15, Grade.Easy to 2), s.byGrade)
    assertEquals(Triple(3, 6, 15), Triple(s.newCount, s.learnCount, s.reviewCount))
    assertEquals(10, s.minutes) // 24 × 25 s = 600 s
  }

  @Test
  fun `minutes round to nearest but any study shows at least one`() {
    assertEquals(1, DayStats.from(day, listOf(log(Grade.Know, seconds = 3))).minutes)
    assertEquals(2, DayStats.from(day, listOf(log(Grade.Know, seconds = 90))).minutes)
  }

  @Test
  fun `an empty day has zeros and no recall rate`() {
    val s = DayStats.from(day, emptyList())
    assertEquals(0, s.reviews)
    assertEquals(0, s.minutes)
    assertNull(s.recalledPercent)
    assertEquals(Grade.entries.associateWith { 0 }, s.byGrade)
  }

  @Test
  fun `streak counts back from today, or from yesterday if today is still open`() {
    val days = setOf(day, day.minusDays(1), day.minusDays(2), day.minusDays(4))
    assertEquals(3, Streak.length(days, day))
    assertEquals(2, Streak.length(days - day, day))
    assertEquals(0, Streak.length(setOf(day.minusDays(2)), day))
    assertEquals(0, Streak.length(emptySet(), day))
    assertEquals(1, Streak.length(setOf(day.minusDays(4)), day.minusDays(4)))
  }
}
