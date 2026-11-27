package app.flashcards.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.FlashRepository
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Direction
import app.flashcards.domain.srs.Grade
import app.flashcards.domain.study.StudyItem
import app.flashcards.domain.study.StudyQueue
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface ReviewUiState {
  data object Loading : ReviewUiState

  /** The deck is gone or has no cards. */
  data class Nothing(val deck: Deck?) : ReviewUiState

  data class Studying(
    val deck: Deck,
    val card: Card,
    val flipped: Boolean,
    /** Forward shows the front and asks for the back; reverse the other way round. */
    val direction: Direction = Direction.Forward,
    /** Today's due cards are done; this card wasn't due yet. */
    val ahead: Boolean,
    /** Due cards still to go today (including this one). */
    val left: Int,
    /** Due cards graded in this session. */
    val done: Int,
  ) : ReviewUiState {
    val progress: Float get() = if (ahead) 1f else done.toFloat() / (done + left).coerceAtLeast(1)
  }
}

/**
 * A study session for one deck. Cards are read once per step (not observed), so the card on
 * screen never changes under the learner's thumb; [refresh] picks up edits made elsewhere.
 */
class ReviewViewModel(private val repo: FlashRepository, private val deckId: Long) : ViewModel() {
  private val _state = MutableStateFlow<ReviewUiState>(ReviewUiState.Loading)
  val state: StateFlow<ReviewUiState> = _state.asStateFlow()

  private var done = 0
  private var shownAt: Instant = repo.now()
  private var busy = false

  init {
    viewModelScope.launch { load(keepId = null, lastId = null) }
  }

  fun flip() {
    val s = _state.value as? ReviewUiState.Studying ?: return
    if (!s.flipped) _state.value = s.copy(flipped = true)
  }

  /** Grades the card on screen. Ignored before the answer is shown or while a grade is saving. */
  fun grade(grade: Grade) {
    val s = _state.value as? ReviewUiState.Studying ?: return
    if (!s.flipped || busy) return
    busy = true
    viewModelScope.launch {
      try {
        repo.grade(s.card.id, grade, Duration.between(shownAt, repo.now()).toMillis(), s.direction)
        if (!s.ahead) done++
        load(keepId = null, lastId = s.card.id)
      } finally {
        busy = false
      }
    }
  }

  /** Reloads after returning to the screen: the same card with fresh content, if it still exists. */
  fun refresh() {
    val current = _state.value
    if (busy || current == ReviewUiState.Loading) return
    val s = current as? ReviewUiState.Studying
    viewModelScope.launch { load(keepId = s?.card?.id, lastId = null) }
  }

  private suspend fun load(keepId: Long?, lastId: Long?) {
    val deck = repo.deck(deckId)
    val cards = if (deck == null) emptyList() else repo.observeCards(deckId).first()
    val items = StudyItem.of(cards, deck?.studyReverse == true)
    val endOfToday = repo.calendar.endOf(repo.today())
    val left = StudyQueue.dueToday(items, endOfToday).size

    val kept = keepId?.let { id -> cards.firstOrNull { it.id == id } }
    if (deck != null && kept != null) {
      val s = _state.value as ReviewUiState.Studying
      _state.value = s.copy(deck = deck, card = kept, left = left, done = done)
      return
    }
    val next = StudyQueue.next(items, repo.now(), endOfToday, lastId)
    if (deck == null || next == null) {
      _state.value = ReviewUiState.Nothing(deck)
      return
    }
    shownAt = repo.now()
    _state.value =
      ReviewUiState.Studying(deck, next.card, flipped = false, direction = next.item.direction, ahead = next.ahead, left = left, done = done)
  }
}
