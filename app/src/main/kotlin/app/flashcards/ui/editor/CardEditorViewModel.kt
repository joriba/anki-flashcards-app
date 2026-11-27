package app.flashcards.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.FlashRepository
import app.flashcards.data.PhotoStore
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiException
import app.flashcards.data.ai.AiGate
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.Assistant
import app.flashcards.data.ai.Tone
import app.flashcards.data.ai.aiCall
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

/** The editor's AI jobs (one runs at a time). */
enum class AiTask {
  Translate,
  Examples,
  Details,
}

data class AiFailure(val task: AiTask, val error: AiError)

enum class Side {
  Front,
  Back,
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
  private val assistant: Assistant,
  aiGate: AiGate,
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

  override var ai by mutableStateOf(AiStatus.NoKey)
    private set

  override var aiTask by mutableStateOf<AiTask?>(null)
    private set

  override var aiFailure by mutableStateOf<AiFailure?>(null)
    private set

  /** The side Translate just filled (tagged "AI · EDITABLE" until edited). */
  override var aiFilled by mutableStateOf<Side?>(null)
    private set

  /** Other translations for the [aiFilled] side. */
  override var alternatives by mutableStateOf<List<String>>(emptyList())
    private set

  override var tone by mutableStateOf(Tone.Natural)
    private set

  override var exampleCount by mutableStateOf(2)
    private set

  init {
    viewModelScope.launch { aiGate.status.collect { ai = it } }
  }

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

  override fun setFront(v: String) {
    if (aiFilled == Side.Front) clearAiFill()
    edit { copy(front = v) }
  }

  override fun setBack(v: String) {
    if (aiFilled == Side.Back) clearAiFill()
    edit { copy(back = v) }
  }

  private fun clearAiFill() {
    aiFilled = null
    alternatives = emptyList()
  }

  // ---- AI ----

  /** Fills the empty side by translating the other one (see [TranslateDirection]). */
  override fun translate() {
    val d = deck ?: return
    val direction = TranslateDirection.of(draft)
    if (direction == TranslateDirection.None) return
    runAi(AiTask.Translate) {
      if (direction == TranslateDirection.ToBack) {
        val t = assistant.translate(draft.front, d.front, d.back)
        // Only into a side that is still empty: the learner may have typed meanwhile.
        if (draft.back.isNotBlank()) return@runAi
        edit { copy(back = t.text, notes = notes.ifBlank { t.note }) }
        aiFilled = Side.Back
        alternatives = t.alternatives
      } else {
        val t = assistant.translate(draft.back, d.back, d.front)
        if (draft.front.isNotBlank()) return@runAi
        edit { copy(front = t.text, notes = notes.ifBlank { t.note }, pronunciation = pronunciation.ifBlank { t.pronunciation }) }
        aiFilled = Side.Front
        alternatives = t.alternatives
      }
    }
  }

  /** Uses another translation; the one it replaces becomes an alternative. */
  override fun pickAlternative(text: String) {
    val side = aiFilled ?: return
    val current = if (side == Side.Front) draft.front else draft.back
    edit { if (side == Side.Front) copy(front = text) else copy(back = text) }
    alternatives = alternatives.map { if (it == text) current else it }
  }

  override fun chooseTone(t: Tone) {
    tone = t
  }

  override fun changeExampleCount(n: Int) {
    exampleCount = n.coerceIn(1, MAX_EXAMPLES)
  }

  /** Replaces the examples with [exampleCount] new ones. */
  override fun generateExamples() {
    val d = deck ?: return
    if (draft.front.isBlank()) return
    runAi(AiTask.Examples) {
      val list = assistant.examples(draft.front, d.front, d.back, exampleCount, tone)
      edit { copy(examples = list) }
    }
  }

  override fun generateDetails() {
    val d = deck ?: return
    if (draft.front.isBlank()) return
    runAi(AiTask.Details) {
      val text = assistant.details(draft.front, draft.back, d.front)
      edit { copy(details = text, detailsOrigin = DetailsOrigin.Ai) }
    }
  }

  private fun runAi(task: AiTask, block: suspend () -> Unit) {
    if (!loaded || aiTask != null || ai != AiStatus.Ready) return
    aiTask = task
    aiFailure = null
    viewModelScope.launch {
      try {
        aiCall { block() }
      } catch (e: AiException) {
        aiFailure = AiFailure(task, e.error)
      } finally {
        aiTask = null
      }
    }
  }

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
          clearAiFill()
          aiFailure = null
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

/** The design's example stepper goes from 1 to 4. */
const val MAX_EXAMPLES = 4
