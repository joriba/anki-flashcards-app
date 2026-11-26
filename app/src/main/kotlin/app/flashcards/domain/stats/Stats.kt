package app.flashcards.domain.stats

import app.flashcards.domain.model.ReviewEntry
import app.flashcards.domain.srs.CardPhase
import app.flashcards.domain.srs.FsrsState
import app.flashcards.domain.srs.Grade
import app.flashcards.domain.srs.SrsState
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

/** Due work for one deck, split as on Home (NEW / LEARN / REVIEW). */
data class DueCounts(val new: Int = 0, val learn: Int = 0, val review: Int = 0) {
  val total: Int get() = new + learn + review

  operator fun plus(o: DueCounts) = DueCounts(new + o.new, learn + o.learn, review + o.review)
}

object DueRules {
  /**
   * What counts as due for the study day ending at [endOfToday].
   * - New cards: all of them (the design promises "no daily limit").
   * - Learning/relearning and review cards: due before the day ends.
   * Mature cards count as review.
   */
  fun classify(srs: SrsState, endOfToday: Instant): CardPhase? =
    when {
      srs.isNew -> CardPhase.New
      !srs.due.isBefore(endOfToday) -> null
      srs.fsrsState == FsrsState.Review -> CardPhase.Review
      else -> CardPhase.Learning
    }

  fun count(cards: Iterable<SrsState>, endOfToday: Instant): DueCounts {
    var n = 0
    var l = 0
    var r = 0
    for (c in cards) {
      when (classify(c, endOfToday)) {
        CardPhase.New -> n++
        CardPhase.Learning -> l++
        CardPhase.Review, CardPhase.Mature -> r++
        null -> {}
      }
    }
    return DueCounts(n, l, r)
  }
}

/** One day's review summary for the Statistics screen. */
data class DayStats(
  val day: LocalDate,
  val reviews: Int,
  val minutes: Int,
  /** Share of reviews not graded Again, 0–100; null when there were none. */
  val recalledPercent: Int?,
  val byGrade: Map<Grade, Int>,
  val newCount: Int,
  val learnCount: Int,
  val reviewCount: Int,
) {
  companion object {
    fun from(day: LocalDate, logs: List<ReviewEntry>): DayStats {
      val byGrade = Grade.entries.associateWith { g -> logs.count { it.grade == g } }
      val total = logs.size
      val millis = logs.sumOf { it.durationMillis.coerceAtLeast(0) }
      return DayStats(
        day = day,
        reviews = total,
        // Any studying shows as at least one minute.
        minutes = if (total == 0) 0 else (millis / 60_000.0).roundToInt().coerceAtLeast(1),
        recalledPercent = if (total == 0) null else ((total - byGrade.getValue(Grade.Again)) * 100.0 / total).roundToInt(),
        byGrade = byGrade,
        newCount = logs.count { it.phaseBefore == CardPhase.New },
        learnCount = logs.count { it.phaseBefore == CardPhase.Learning },
        reviewCount = logs.count { it.phaseBefore == CardPhase.Review || it.phaseBefore == CardPhase.Mature },
      )
    }
  }
}

object Streak {
  /**
   * Consecutive study days ending today, or ending yesterday if nothing has been studied yet
   * today (the streak isn't broken until the day is over).
   */
  fun length(studyDays: Set<LocalDate>, today: LocalDate): Int {
    var day = if (today in studyDays) today else today.minusDays(1)
    var n = 0
    while (day in studyDays) {
      n++
      day = day.minusDays(1)
    }
    return n
  }
}
