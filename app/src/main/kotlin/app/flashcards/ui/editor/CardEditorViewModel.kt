package app.flashcards.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.FlashRepository
import app.flashcards.data.PhotoStore
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.domain.model.Example
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the editor edits; compared with the loaded card to know if there are changes. */
data class CardDraft(
  val front: String = "",
  val back: String = "",
  val notes: String = "",
  val pronunciation: String = "",
  val image: CardImage? = null,
  val examples: List<Example> = emptyList(),
  val details: String = "",
  val detailsOrigin: DetailsOrigin = DetailsOrigin.None,
) {
  fun toContent() =
    CardContent(front, back, notes, pronunciation, examples, details, if (details.isBlank()) DetailsOrigin.None else detailsOrigin, image)

  companion object {
    fun of(card: Card) =
      CardDraft(card.front, card.back, card.notes, card.pronunciation, card.image, card.examples, card.details, card.detailsOrigin)
  }
}

/** Which way "Translate" goes: it fills the empty side from the one with text. */
enum class TranslateDirection {
  /** Front has text, back is empty. */
  ToBack,
  /** Back has text, front is empty. */
  ToFront,
  /** Both empty or both filled: nothing to translate. */
  None;

  companion object {
    fun of(draft: CardDraft): TranslateDirection {
      val front = draft.front.isNotBlank()
      val back = draft.back.isNotBlank()
      return when {
        front && !back -> ToBack
        back && !front -> ToFront
        else -> None
      }
    }
  }
}

/** Why the editor closes. */
enum class EditorResult {
  Saved,
  Deleted,
  /** The card or deck doesn't exist (any more). */
  Missing,
}

/**
 * New card ([cardId] null) or edit card. State is Compose snapshot state so text fields update
 * synchronously while typing.
 */
class CardEditorViewModel(
  private val repo: FlashRepository,
  private val photos: PhotoStore,
  private val deckId: Long,
  private val cardId: Long?,
) : ViewModel(), CardEditorModel {
  override val isNew: Boolean = cardId == null

  override var deck by mutableStateOf<Deck?>(null)
    private set

  override var loaded by mutableStateOf(false)
    private set

  override var draft by mutableStateOf(CardDraft())
    private set

  private var original = CardDraft()

  override var busy by mutableStateOf(false)
    private set

  /** Front of the card just saved with "Save & add another", to confirm it on screen. */
  override var lastSaved by mutableStateOf<String?>(null)
    private set

  var result by mutableStateOf<EditorResult?>(null)
    private set

  override val hasChanges: Boolean get() = draft != original

  override val canSave: Boolean get() = loaded && !busy && draft.front.isNotBlank()

  init {
    viewModelScope.launch {
      deck = repo.deck(deckId)
      if (deck == null) {
        result = EditorResult.Missing
        return@launch
      }
      if (cardId != null) {
        val card = repo.card(cardId)
        if (card == null) {
          result = EditorResult.Missing
          return@launch
        }
        original = CardDraft.of(card)
        draft = original
      }
      loaded = true
    }
  }

  override fun setFront(v: String) = edit { copy(front = v) }

  override fun setBack(v: String) = edit { copy(back = v) }

  override fun setNotes(v: String) = edit { copy(notes = v) }

  override fun setPronunciation(v: String) = edit { copy(pronunciation = v) }

  override fun setImage(image: CardImage?) = edit { copy(image = image) }

  /** Editing AI-written details makes them "written by AI, edited by you". */
  override fun setDetails(v: String) =
    edit {
      copy(details = v, detailsOrigin = when (detailsOrigin) {
        DetailsOrigin.Ai, DetailsOrigin.AiEdited -> DetailsOrigin.AiEdited
        DetailsOrigin.None, DetailsOrigin.User -> DetailsOrigin.User
      })
    }

  override fun addExample() = edit { copy(examples = examples + Example("", "")) }

  override fun setExample(index: Int, example: Example) = edit { copy(examples = examples.toMutableList().also { it[index] = example }) }

  override fun removeExample(index: Int) = edit { copy(examples = examples.toMutableList().also { it.removeAt(index) }) }

  private inline fun edit(change: CardDraft.() -> CardDraft) {
    draft = draft.change()
    lastSaved = null
  }

  /** Scales and stores a picked photo; [done] gets its image, or null if it couldn't be read. */
  override fun importPhoto(open: () -> InputStream, done: (CardImage.Photo?) -> Unit) {
    viewModelScope.launch {
      val name = withContext(Dispatchers.IO) { runCatching { photos.import(open) }.getOrNull() }
      done(name?.let(CardImage::Photo))
    }
  }

  /** Saves; with [addAnother] a new card starts empty instead of closing. */
  override fun save(addAnother: Boolean) {
    if (!canSave) return
    busy = true
    viewModelScope.launch {
      try {
        val content = draft.toContent()
        if (cardId == null) repo.addCard(deckId, content) else repo.updateCard(cardId, content)
        // The old photo is no longer used once replaced.
        (original.image as? CardImage.Photo)?.takeIf { it != draft.image }?.let { photos.delete(it.fileName) }
        if (addAnother && cardId == null) {
          lastSaved = draft.front.trim()
          original = CardDraft()
          draft = original
        } else {
          original = draft
          result = EditorResult.Saved
        }
      } finally {
        busy = false
      }
    }
  }

  override fun delete() {
    if (cardId == null || busy) return
    busy = true
    viewModelScope.launch {
      repo.deleteCard(cardId)
      (original.image as? CardImage.Photo)?.let { photos.delete(it.fileName) }
      busy = false
      result = EditorResult.Deleted
    }
  }
}
