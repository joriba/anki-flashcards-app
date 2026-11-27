package app.flashcards.ui.deck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.FlashRepository
import app.flashcards.domain.browse.CardBrowser
import app.flashcards.domain.browse.CardFilter
import app.flashcards.domain.browse.DueLabel
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Deck
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** One row of the deck list. */
data class CardRow(val card: Card, val due: DueLabel, val maturity: Float)

sealed interface DeckUiState {
  data object Loading : DeckUiState

  data object Missing : DeckUiState

  data class Ready(
    val deck: Deck,
    val totalCards: Int,
    val query: String,
    val filter: CardFilter,
    val rows: List<CardRow>,
  ) : DeckUiState
}

class DeckViewModel(private val repo: FlashRepository, private val deckId: Long) : ViewModel() {
  private val query = MutableStateFlow("")
  private val filter = MutableStateFlow(CardFilter.All)
  // Due labels depend on the date; bumped when the screen resumes.
  private val tick = MutableStateFlow(0)

  @OptIn(ExperimentalCoroutinesApi::class)
  val state: StateFlow<DeckUiState> =
    combine(flow { emit(repo.deck(deckId)) }, repo.observeCards(deckId), query, filter, tick) { deck, cards, q, f, _ ->
        if (deck == null) return@combine DeckUiState.Missing
        val today = repo.today()
        val rows =
          CardBrowser.filter(cards, q, f, repo.calendar, today).map {
            CardRow(it, CardBrowser.dueLabel(it.srs, repo.calendar, today), CardBrowser.maturity(it.srs))
          }
        DeckUiState.Ready(deck, cards.size, q, f, rows)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeckUiState.Loading)

  fun setQuery(q: String) {
    query.value = q
  }

  fun setFilter(f: CardFilter) {
    filter.value = f
  }

  fun refresh() {
    tick.value++
  }
}
