package app.flashcards.ui.editor

import app.flashcards.ui.icons.CardIcon
import app.flashcards.data.ai.IconStyle
import app.flashcards.data.ai.IconDrawing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.Tone
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Example
import app.flashcards.ui.review.ReviewFixtures
import java.io.InputStream

/** In-memory editor for screen tests and screenshots; records what the screen asks for. */
class FakeEditor(
  override val isNew: Boolean = true,
  start: CardDraft = CardDraft(),
  override val deck: Deck? = ReviewFixtures.deck,
  override val loaded: Boolean = true,
  private val photo: CardImage.Photo? = null,
) : CardEditorModel {
  private val original = start
  override var draft by mutableStateOf(start)
  override var busy by mutableStateOf(false)
  override var lastSaved by mutableStateOf<String?>(null)
  val calls = mutableListOf<String>()

  override val hasChanges get() = draft != original
  override val canSave get() = loaded && !busy && draft.front.isNotBlank()

  override fun setFront(v: String) { draft = draft.copy(front = v) }
  override fun setBack(v: String) { draft = draft.copy(back = v) }
  override fun setNotes(v: String) { draft = draft.copy(notes = v) }
  override fun setPronunciation(v: String) { draft = draft.copy(pronunciation = v) }
  override fun setImage(image: CardImage?) { draft = draft.copy(image = image) }
  override fun setDetails(v: String) { draft = draft.copy(details = v) }
  override fun addExample() { draft = draft.copy(examples = draft.examples + Example("", "")) }
  override fun setExample(index: Int, example: Example) { draft = draft.copy(examples = draft.examples.toMutableList().also { it[index] = example }) }
  override fun removeExample(index: Int) { draft = draft.copy(examples = draft.examples.toMutableList().also { it.removeAt(index) }) }
  override fun importPhoto(open: () -> InputStream, done: (CardImage.Photo?) -> Unit) { calls += "import"; done(photo) }
  override fun save(addAnother: Boolean) { calls += if (addAnother) "saveAnother" else "save" }
  override fun delete() { calls += "delete" }

  override var ai by mutableStateOf(AiStatus.NoKey)
  override var running by mutableStateOf<Set<AiTask>>(emptySet())
  override var translating by mutableStateOf<Side?>(null)
  override var aiFailures by mutableStateOf<Map<AiTask, AiError>>(emptyMap())
  override var undoSide by mutableStateOf<Side?>(null)
  override var aiFilled by mutableStateOf<Side?>(null)
  override var alternatives by mutableStateOf<List<String>>(emptyList())
  override var tone by mutableStateOf(Tone.Simple)
  override var exampleCount by mutableStateOf(1)

  override var drawings by mutableStateOf<List<IconDrawing>>(emptyList())

  override fun drawIcons(description: String) { calls += "draw $description" }
  override fun translate(into: Side) { calls += "translate into $into" }
  override fun undoTranslate() { calls += "undo" }
  override fun pickAlternative(text: String) { calls += "pick $text" }
  override fun chooseTone(t: Tone) { tone = t }
  override fun changeExampleCount(n: Int) { exampleCount = n.coerceIn(1, MAX_EXAMPLES) }
  override fun generateExamples() { calls += "examples" }
  override fun generateDetails() { calls += "details" }
}

object EditorFixtures {
  /** "der Schmetterling" as in the design's Edit card frame. */
  val schmetterling: CardDraft get() = CardDraft.of(ReviewFixtures.card(0))

  /** The design's New card frame, filled in. */
  val typed = CardDraft(front = "der Schmetterling", back = "butterfly", notes = "noun · masculine")

  /** Four options as the picker shows them (library icons standing in for Claude's). */
  val drawings: List<IconDrawing>
    get() =
      listOf(IconStyle.LineTint to "butterfly", IconStyle.Geometric to "flower", IconStyle.Bold to "bug", IconStyle.Minimal to "leaf")
        .map { (style, key) -> IconDrawing(style, CardIcon.fromKey(key)!!.svg) }

  /** Only the front typed: Translate offers the back. */
  val frontOnly = CardDraft(front = "der Schmetterling")
}
