package app.flashcards.ui.stats

import app.flashcards.domain.srs.Grade
import app.flashcards.domain.stats.DayStats
import app.flashcards.ui.home.HomeViewModel
import app.flashcards.ui.review.ReviewFixtures
import java.time.LocalDate

/** The design's Statistics frames (Day.html), Thursday 26 Nov. */
object StatsFixtures {
  val today: LocalDate = LocalDate.of(2026, 11, 26)

  /** Tuesday 24: 31 cards in 14 minutes. */
  val tuesday =
    DayStats(
      day = today.minusDays(2), reviews = 31, minutes = 14, recalledPercent = 84,
      byGrade = mapOf(Grade.Know to 20, Grade.Again to 5, Grade.Hard to 4, Grade.Easy to 2),
      newCount = 4, learnCount = 8, reviewCount = 19,
    )

  fun studied(day: LocalDate = tuesday.day, stats: DayStats = tuesday.copy(day = day)) =
    StatsUiState.Ready(ReviewFixtures.deck, today, HomeViewModel.weekOf(today), day, DayContent.Studied(stats))

  fun upcoming(day: LocalDate = today.plusDays(1), scheduled: Int = 9) =
    StatsUiState.Ready(ReviewFixtures.deck, today, HomeViewModel.weekOf(today), day, DayContent.Upcoming(scheduled))
}
