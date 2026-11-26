package app.flashcards.domain.srs

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SrsTest {
  private val t0: Instant = Instant.parse("2026-11-26T09:00:00Z")
  private val srs = Srs(SrsSettings(fuzz = false))
  private val fresh = SrsState.newCard(t0)

  private fun SrsState.after(vararg grades: Grade, start: Instant = t0): SrsState {
    // Review each time exactly when the card falls due (the first one at `start`).
    var s = this
    var at = start
    for (g in grades) {
      s = srs.review(s, g, at)
      at = s.due
    }
    return s
  }

  @Test
  fun `a new card is due immediately and has phase NEW`() {
    assertEquals(t0, fresh.due)
    assertTrue(fresh.isNew)
    assertEquals(CardPhase.New, fresh.phase)
    assertEquals(0, fresh.intervalDays)
  }

  @Test
  fun `know on a new card moves to the second learning step`() {
    val s = srs.review(fresh, Grade.Know, t0)
    assertEquals(FsrsState.Learning, s.fsrsState)
    assertEquals(1, s.step)
    assertEquals(t0.plus(Duration.ofMinutes(10)), s.due)
    assertEquals(t0, s.lastReview)
    assertEquals(CardPhase.Learning, s.phase)
  }

  @Test
  fun `again restarts learning in a minute, hard sits between the steps`() {
    assertEquals(t0.plus(Duration.ofMinutes(1)), srs.review(fresh, Grade.Again, t0).due)
    assertEquals(t0.plus(Duration.ofSeconds(330)), srs.review(fresh, Grade.Hard, t0).due)
  }

  @Test
  fun `easy graduates a new card straight to review`() {
    val s = srs.review(fresh, Grade.Easy, t0)
    assertEquals(FsrsState.Review, s.fsrsState)
    assertNull(s.step)
    assertTrue(s.intervalDays >= 1)
    assertEquals(CardPhase.Review, s.phase)
  }

  @Test
  fun `knowing a card through both learning steps graduates it`() {
    val s = fresh.after(Grade.Know, Grade.Know)
    assertEquals(FsrsState.Review, s.fsrsState)
    assertTrue(s.intervalDays >= 1)
  }

  @Test
  fun `forgetting a review card sends it to relearning, shown as LEARNING`() {
    val review = fresh.after(Grade.Know, Grade.Know)
    val lapsed = srs.review(review, Grade.Again, review.due)
    assertEquals(FsrsState.Relearning, lapsed.fsrsState)
    assertEquals(CardPhase.Learning, lapsed.phase)
    assertEquals(review.due.plus(Duration.ofMinutes(10)), lapsed.due)
  }

  @Test
  fun `for a review card harder grades never give longer intervals`() {
    val review = fresh.after(Grade.Know, Grade.Know, Grade.Know)
    val days = listOf(Grade.Hard, Grade.Know, Grade.Easy).map { srs.review(review, it, review.due).intervalDays }
    assertEquals(days.sorted(), days)
    assertTrue("Easy should beat Hard: $days", days.last() > days.first())
  }

  @Test
  fun `repeated know grows the interval until the card is mature`() {
    var s = fresh.after(Grade.Know, Grade.Know)
    val intervals = mutableListOf(s.intervalDays)
    while (s.phase != CardPhase.Mature) {
      s = srs.review(s, Grade.Know, s.due)
      intervals += s.intervalDays
      assertTrue("never matured: $intervals", intervals.size < 20)
    }
    assertEquals(intervals.sorted(), intervals)
    assertTrue(s.intervalDays >= SrsState.MATURE_INTERVAL_DAYS)
  }

  @Test
  fun `a review card one day short of 21 days is REVIEW, at 21 it is MATURE`() {
    val last = Instant.parse("2026-11-01T10:00:00Z")
    val base = SrsState(FsrsState.Review, null, 20.0, 5.0, due = last, lastReview = last)
    assertEquals(CardPhase.Review, base.copy(due = last.plus(Duration.ofDays(20))).phase)
    assertEquals(CardPhase.Mature, base.copy(due = last.plus(Duration.ofDays(21))).phase)
  }

  @Test
  fun `reviews are never scheduled before they happen`() {
    var s = fresh
    var at = t0
    for (g in listOf(Grade.Again, Grade.Hard, Grade.Know, Grade.Easy, Grade.Again, Grade.Know)) {
      s = srs.review(s, g, at)
      assertTrue(s.due.isAfter(at))
      at = at.plus(Duration.ofHours(3))
    }
  }

  @Test
  fun `without fuzz scheduling is deterministic across instances`() {
    val other = Srs(SrsSettings(fuzz = false))
    var a = fresh
    var b = fresh
    for (g in listOf(Grade.Know, Grade.Know, Grade.Hard, Grade.Easy, Grade.Again, Grade.Know)) {
      a = srs.review(a, g, a.due)
      b = other.review(b, g, b.due)
    }
    assertEquals(a, b)
  }

  @Test
  fun `fuzz keeps intervals within a few percent`() {
    val fuzzy = Srs(SrsSettings(fuzz = true, randomSeed = 7))
    val review = fresh.after(Grade.Know, Grade.Know, Grade.Know, Grade.Know)
    val exact = srs.review(review, Grade.Know, review.due).intervalDays
    val fuzzed = fuzzy.review(review, Grade.Know, review.due).intervalDays
    assertTrue("exact=$exact fuzzed=$fuzzed", kotlin.math.abs(fuzzed - exact) <= maxOf(1L, exact / 5))
  }

  @Test
  fun `retrievability is unknown for new cards and decays over time`() {
    assertNull(srs.retrievability(fresh, t0))
    val review = fresh.after(Grade.Know, Grade.Know)
    val soon = srs.retrievability(review, review.lastReview!!.plus(Duration.ofHours(1)))!!
    val later = srs.retrievability(review, review.due.plus(Duration.ofDays(30)))!!
    assertTrue(soon in 0.9..1.0)
    assertTrue(later < soon)
    assertFalse(later.isNaN())
  }
}
