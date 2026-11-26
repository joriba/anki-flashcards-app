package app.flashcards.ui.home

import app.flashcards.data.DeckOverview
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Language
import app.flashcards.domain.stats.DueCounts
import java.time.Instant
import java.time.LocalDate

/** Home exactly as in the design's mock-up (Thursday 26 Nov, three decks). */
object HomeFixtures {
  val today: LocalDate = LocalDate.of(2026, 11, 26)

  fun overview(id: Long, name: String, front: String, total: Int, due: DueCounts) =
    DeckOverview(Deck(id, name, Language(front), Language("en"), Instant.EPOCH), total, due)

  val german = overview(1, "Deutsch ⇄ English", "de", 128, DueCounts(new = 1, learn = 2, review = 2))
  val spanish = overview(2, "Español ⇄ English", "es", 340, DueCounts(new = 4, learn = 3, review = 5))
  val japanese = overview(3, "日本語 ⇄ English", "ja", 86, DueCounts())

  val week: List<WeekBar> =
    HomeViewModel.bars(HomeViewModel.weekOf(today).zip(listOf(24, 31, 27, 5, 0, 0, 0)).toMap(), today)

  fun ready(selected: DeckOverview = german, aiOn: Boolean = true) =
    HomeUiState.Ready(listOf(german, spanish, japanese), selected, streak = 12, week = week, aiOn = aiOn)
}
