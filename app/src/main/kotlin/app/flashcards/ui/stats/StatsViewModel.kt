package app.flashcards.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.FlashRepository
import app.flashcards.domain.model.Deck
import app.flashcards.domain.stats.DayStats
import app.flashcards.ui.home.HomeViewModel
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DayContent {
  /** Today or a past day: what was studied. */
  data class Studied(val stats: DayStats) : DayContent

  /** A later day: how many studied cards come back then. */
  data class Upcoming(val scheduled: Int) : DayContent
}

sealed interface StatsUiState {
  data object Loading : StatsUiState

  data object Missing : StatsUiState

  data class Ready(
    val deck: Deck,
    val today: LocalDate,
    /** Monday to Sunday, as on Home. */
    val week: List<LocalDate>,
    val selected: LocalDate,
    val content: DayContent,
  ) : StatsUiState
}

/** Statistics for one day of the current week, opened from a day on Home. */
class StatsViewModel(private val repo: FlashRepository, private val deckId: Long, initialDay: LocalDate) : ViewModel() {
  private val _state = MutableStateFlow<StatsUiState>(StatsUiState.Loading)
  val state: StateFlow<StatsUiState> = _state.asStateFlow()

  private var selected = initialDay
  private var job: Job? = null

  init {
    load()
  }

  fun select(day: LocalDate) {
    selected = day
    load()
  }

  /** Reload on return to the screen (new reviews, or a new day). */
  fun refresh() = load()

  private fun load() {
    val day = selected
    job?.cancel()
    job =
      viewModelScope.launch {
        val deck = repo.deck(deckId)
        if (deck == null) {
          _state.value = StatsUiState.Missing
          return@launch
        }
        val today = repo.today()
        val content =
          if (day.isAfter(today)) DayContent.Upcoming(repo.scheduledOn(deckId, day))
          else DayContent.Studied(repo.dayStats(deckId, day))
        _state.value = StatsUiState.Ready(deck, today, HomeViewModel.weekOf(day), day, content)
      }
  }
}
