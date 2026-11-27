package app.flashcards.ui.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.FlashRepository
import app.flashcards.domain.details.DetailSection
import app.flashcards.domain.details.DetailSections
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Deck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DetailsUiState {
  data object Loading : DetailsUiState

  /** The card was deleted (e.g. from the editor opened here). */
  data object Missing : DetailsUiState

  data class Ready(val deck: Deck, val card: Card, val sections: List<DetailSection>) : DetailsUiState
}

class DetailsViewModel(private val repo: FlashRepository, private val cardId: Long) : ViewModel() {
  private val _state = MutableStateFlow<DetailsUiState>(DetailsUiState.Loading)
  val state: StateFlow<DetailsUiState> = _state.asStateFlow()

  init {
    refresh()
  }

  /** Reloads, e.g. after returning from the editor. */
  fun refresh() {
    viewModelScope.launch {
      val card = repo.card(cardId)
      val deck = card?.let { repo.deck(it.deckId) }
      _state.value =
        if (card == null || deck == null) DetailsUiState.Missing
        else DetailsUiState.Ready(deck, card, DetailSections.parse(card.details))
    }
  }
}
