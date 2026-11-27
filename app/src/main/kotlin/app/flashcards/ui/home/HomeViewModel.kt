package app.flashcards.ui.home

import app.flashcards.data.ai.AiGate
import app.flashcards.data.ai.AiStatus
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.DeckOverview
import app.flashcards.data.FlashRepository
import app.flashcards.data.UserPrefs
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DayKind {
  Past,
  Today,
  Future,
}

/** One column of the weekly activity strip. [fraction] is the bar height relative to the busiest day. */
data class WeekBar(val date: LocalDate, val reviews: Int, val kind: DayKind, val fraction: Float)

sealed interface HomeUiState {
  data object Loading : HomeUiState

  /** First launch (release builds): prompt to create a deck. */
  data object NoDecks : HomeUiState

  data class Ready(
    val decks: List<DeckOverview>,
    val selected: DeckOverview,
    val streak: Int,
    val week: List<WeekBar>,
    val aiOn: Boolean,
  ) : HomeUiState
}

class HomeViewModel(private val repo: FlashRepository, private val prefs: UserPrefs, aiGate: AiGate) : ViewModel() {
  // Due counts depend on the time as well as the data; bumping this re-evaluates "today".
  private val tick = MutableStateFlow(0)

  @OptIn(ExperimentalCoroutinesApi::class)
  val state: StateFlow<HomeUiState> =
    combine(repo.observeDeckOverviews(), prefs.selectedDeckId, tick) { decks, selectedId, _ -> decks to selectedId }
      .flatMapLatest { (decks, selectedId) ->
        if (decks.isEmpty()) return@flatMapLatest flowOf(HomeUiState.NoDecks)
        val selected = decks.firstOrNull { it.deck.id == selectedId } ?: decks.first()
        val today = repo.today()
        val week = weekOf(today)
        combine(repo.observeStreak(), repo.observeReviewsPerDay(selected.deck.id, week), aiGate.status) { streak, perDay, ai ->
          HomeUiState.Ready(decks, selected, streak, bars(perDay, today), aiOn = ai == AiStatus.Ready)
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

  fun selectDeck(id: Long) {
    viewModelScope.launch { prefs.selectDeck(id) }
  }

  /** Call when the screen comes back to the foreground (the day may have changed). */
  fun refresh() {
    tick.value++
  }

  companion object {
    /** Monday to Sunday of the week containing [today], as in the design. */
    fun weekOf(today: LocalDate): List<LocalDate> {
      val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
      return (0L..6L).map { monday.plusDays(it) }
    }

    fun bars(perDay: Map<LocalDate, Int>, today: LocalDate): List<WeekBar> {
      val max = perDay.values.maxOrNull()?.takeIf { it > 0 } ?: 1
      return perDay.map { (date, n) ->
        val kind =
          when {
            date.isBefore(today) -> DayKind.Past
            date == today -> DayKind.Today
            else -> DayKind.Future
          }
        WeekBar(date, n, kind, n.toFloat() / max)
      }
    }
  }
}
