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
import app.flashcards.data.ai.IconDrawing
import app.flashcards.data.ai.IconStyle
import app.flashcards.data.ai.Tone
import app.flashcards.data.ai.aiCall
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.domain.model.Example
import java.io.InputStream
import app.flashcards.data.UserPrefs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

/** The editor's AI jobs; different ones can run at the same time. */
enum class AiTask {
  Translate,
  Examples,
  Details,
  /** The picker's icon options. */
  Draw,
  /** One icon drawn for the card after a translation. */
  Image,
}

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
  prefs: UserPrefs,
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

  /** AI jobs running now. */
  override var running by mutableStateOf<Set<AiTask>>(emptySet())
    private set

  /** The side a running translation will fill. */
  override var translating by mutableStateOf<Side?>(null)
    private set

  /** Why the last request of each job failed, until it runs again. */
  override var aiFailures by mutableStateOf<Map<AiTask, AiError>>(emptyMap())
    private set

  /** The side Translate just filled (tagged "AI · EDITABLE" until edited). */
  override var aiFilled by mutableStateOf<Side?>(null)
    private set

  /** Other translations for the [aiFilled] side. */
  override var alternatives by mutableStateOf<List<String>>(emptyList())
    private set

  /** What a translation replaced, so UNDO can put it back. */
  private var replaced by mutableStateOf<Replaced?>(null)

  /** The side whose text a translation replaced (UNDO shows there). */
  override val undoSide: Side? get() = replaced?.side

  override var tone by mutableStateOf(Tone.Simple)
    private set

  override var exampleCount by mutableStateOf(1)
    private set

  /** Settings: write examples and details right after a translation. */
  var autoGenerate by mutableStateOf(true)
    private set

  /** Settings: draw an icon right after a translation (cards without an image). */
  var autoDraw by mutableStateOf(true)
    private set

  /** The picker's last AI drawings, kept while the editor is open. */
  override var drawings by mutableStateOf<List<IconDrawing>>(emptyList())
    private set

  // What the AI wrote and the learner hasn't touched: only that may be replaced automatically.
  private var aiNotes = false
  private var aiPronunciation = false
  private var aiExamples = false
  private var aiImage = false

  /** The front and back the AI examples / details were written for (to skip writing them again). */
  private var examplesFor: Pair<String, String>? = null
  private var detailsFor: Pair<String, String>? = null
  private var imageFor: Pair<String, String>? = null
  /** The front word the learner's own image was chosen for; a new word gets a new icon. */
  private var chosenFor: String? = null
  /** Counts the learner's image choices, so a drawing that finishes later doesn't undo one. */
  private var imageChoices = 0

  private val jobs = mutableMapOf<AiTask, Job>()

  private data class Replaced(val side: Side, val text: String, val notes: String, val pronunciation: String)

  init {
    viewModelScope.launch { prefs.aiAutoGenerate.collect { autoGenerate = it } }
    viewModelScope.launch { prefs.aiAutoDraw.collect { autoDraw = it } }
  }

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
        chosenFor = card.front.trim()
      }
      loaded = true
    }
  }

  override fun setFront(v: String) {
    if (aiFilled == Side.Front) clearAiFill()
    if (replaced?.side == Side.Front) replaced = null
    edit { copy(front = v) }
  }

  override fun setBack(v: String) {
    if (aiFilled == Side.Back) clearAiFill()
    if (replaced?.side == Side.Back) replaced = null
    edit { copy(back = v) }
  }

  private fun clearAiFill() {
    aiFilled = null
    alternatives = emptyList()
  }

  // ---- AI ----

  /**
   * Translates the other side into [into], replacing what is there (UNDO puts it back). Notes
   * and IPA are filled if empty or still the AI's. With auto-generate on, examples and details
   * follow once the translation is in, so they know the card's meaning.
   */
  override fun translate(into: Side) {
    val d = deck ?: return
    val source = (if (into == Side.Back) draft.front else draft.back).trim()
    if (source.isEmpty() || AiTask.Translate in running) return
    val before = draft
    // Set first: the request may finish before launchAi returns.
    translating = into
    if (!launchAi(AiTask.Translate) {
        val t = if (into == Side.Back) assistant.translate(source, d.front, d.back) else assistant.translate(source, d.back, d.front)
        // The learner typed into the target meanwhile: keep their text.
        if (before.side(into) != draft.side(into)) return@launchAi
        replaced = Replaced(into, before.side(into), before.notes, before.pronunciation).takeIf { it.text.isNotBlank() && it.text != t.text }
        val notes = if (t.note.isNotBlank() && (draft.notes.isBlank() || aiNotes)) t.note.also { aiNotes = true } else draft.notes
        // IPA belongs to the front.
        val ipa =
          if (into == Side.Front && t.pronunciation.isNotBlank() && (draft.pronunciation.isBlank() || aiPronunciation)) t.pronunciation.also { aiPronunciation = true }
          else draft.pronunciation
        edit { if (into == Side.Front) copy(front = t.text, notes = notes, pronunciation = ipa) else copy(back = t.text, notes = notes) }
        aiFilled = into
        alternatives = t.alternatives
        autoFill()
      }
    ) {
      translating = null
    }
  }

  /** Puts back what the last translation replaced. */
  override fun undoTranslate() {
    val r = replaced ?: return
    edit { if (r.side == Side.Front) copy(front = r.text, notes = r.notes, pronunciation = r.pronunciation) else copy(back = r.text, notes = r.notes) }
    replaced = null
    if (aiFilled == r.side) clearAiFill()
    autoFill()
  }

  /** Uses another translation; the one it replaces becomes an alternative. */
  override fun pickAlternative(text: String) {
    val side = aiFilled ?: return
    val current = draft.side(side)
    edit { if (side == Side.Front) copy(front = text) else copy(back = text) }
    alternatives = alternatives.map { if (it == text) current else it }
    // Examples and details are about the front word, in the sense of the back.
    autoFill()
  }

  override fun chooseTone(t: Tone) {
    tone = t
  }

  override fun changeExampleCount(n: Int) {
    exampleCount = n.coerceIn(1, MAX_EXAMPLES)
  }

  /**
   * With auto-generate on: writes examples and details for the current front and back, where
   * they are empty or still the AI's for another word or meaning. Running ones are replaced.
   */
  private fun autoFill() {
    val front = draft.front.trim()
    if (front.isEmpty()) return
    val card = front to draft.back.trim()
    if (autoGenerate) {
      if (draft.examples.isEmpty() || (aiExamples && examplesFor != card)) writeExamples(front)
      if (draft.details.isBlank() || (draft.detailsOrigin == DetailsOrigin.Ai && detailsFor != card)) writeDetails(front)
    }
    val image = draft.image
    val stale = if (aiImage) imageFor != card else chosenFor != front
    if (autoDraw && (image == null || stale)) drawImage(front)
  }

  /** Draws the picker's options for the front word, showing [description]. */
  override fun drawIcons(description: String) {
    val d = deck ?: return
    val front = draft.front.trim()
    if (front.isEmpty() || AiTask.Draw in running) return
    launchAi(AiTask.Draw) { drawings = assistant.drawIcons(front, description, d.front) }
  }

  /** One icon for the card, in the first style, showing the back's meaning. */
  private fun drawImage(front: String) {
    val d = deck ?: return
    val back = draft.back.trim()
    val choices = imageChoices
    launchAi(AiTask.Image) {
      val icon = assistant.drawIcons(front, back.ifEmpty { front }, d.front, listOf(IconStyle.LineTint)).first()
      if (draft.front.trim() != front) return@launchAi
      // The learner chose an image meanwhile: keep it.
      if (imageChoices != choices) return@launchAi
      edit { copy(image = CardImage.Svg(icon.svg)) }
      aiImage = true
      imageFor = front to back
    }
  }

  /** Replaces the examples with [exampleCount] new ones. */
  override fun generateExamples() {
    if (AiTask.Examples !in running) writeExamples(draft.front.trim())
  }

  override fun generateDetails() {
    if (AiTask.Details !in running) writeDetails(draft.front.trim())
  }

  private fun writeExamples(front: String) {
    val d = deck ?: return
    if (front.isEmpty()) return
    val back = draft.back.trim()
    launchAi(AiTask.Examples) {
      val list = assistant.examples(front, back, d.front, d.back, exampleCount, tone)
      // Written for a front that has changed since: drop them.
      if (draft.front.trim() != front) return@launchAi
      edit { copy(examples = list) }
      aiExamples = true
      examplesFor = front to back
    }
  }

  private fun writeDetails(front: String) {
    val d = deck ?: return
    if (front.isEmpty()) return
    val back = draft.back.trim()
    launchAi(AiTask.Details) {
      val text = assistant.details(front, back, d.front)
      if (draft.front.trim() != front) return@launchAi
      edit { copy(details = text, detailsOrigin = DetailsOrigin.Ai) }
      detailsFor = front to back
    }
  }

  /** Runs [block] as [task], replacing a running one; false if AI can't be used now. */
  private fun launchAi(task: AiTask, block: suspend () -> Unit): Boolean {
    if (!loaded || ai != AiStatus.Ready) return false
    jobs.remove(task)?.cancel()
    running = running + task
    aiFailures = aiFailures - task
    // Started only once registered, so its end can tell whether it was replaced meanwhile.
    val job =
      viewModelScope.launch(start = CoroutineStart.LAZY) {
        try {
          aiCall { block() }
        } catch (e: AiException) {
          aiFailures = aiFailures + (task to e.error)
        } finally {
          if (jobs[task] === coroutineContext[Job]) {
            jobs.remove(task)
            running = running - task
            if (task == AiTask.Translate) translating = null
          }
        }
      }
    jobs[task] = job
    job.start()
    return true
  }

  private fun cancelAi() {
    jobs.values.forEach { it.cancel() }
    jobs.clear()
    running = emptySet()
    translating = null
    aiFailures = emptyMap()
  }

  override fun setNotes(v: String) {
    aiNotes = false
    edit { copy(notes = v) }
  }

  override fun setPronunciation(v: String) {
    aiPronunciation = false
    edit { copy(pronunciation = v) }
  }

  override fun setImage(image: CardImage?) {
    aiImage = false
    imageChoices++
    chosenFor = draft.front.trim()
    edit { copy(image = image) }
  }

  /** Editing AI-written details makes them "written by AI, edited by you". */
  override fun setDetails(v: String) =
    edit {
      copy(details = v, detailsOrigin = when (detailsOrigin) {
        DetailsOrigin.Ai, DetailsOrigin.AiEdited -> DetailsOrigin.AiEdited
        DetailsOrigin.None, DetailsOrigin.User -> DetailsOrigin.User
      })
    }

  override fun addExample() = editExamples { this + Example("", "") }

  override fun setExample(index: Int, example: Example) = editExamples { toMutableList().also { it[index] = example } }

  override fun removeExample(index: Int) = editExamples { toMutableList().also { it.removeAt(index) } }

  private inline fun editExamples(change: List<Example>.() -> List<Example>) {
    aiExamples = false
    edit { copy(examples = examples.change()) }
  }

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
          cancelAi()
          clearAiFill()
          replaced = null
          aiNotes = false
          aiPronunciation = false
          aiExamples = false
          aiImage = false
          imageFor = null
          chosenFor = null
          drawings = emptyList()
          examplesFor = null
          detailsFor = null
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

private fun CardDraft.side(side: Side) = if (side == Side.Front) front else back
