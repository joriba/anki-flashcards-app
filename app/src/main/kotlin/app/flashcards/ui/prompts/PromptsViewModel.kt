package app.flashcards.ui.prompts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.FlashRepository
import app.flashcards.data.UserPrefs
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiException
import app.flashcards.data.ai.AiGate
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.Assistant
import app.flashcards.data.ai.PromptPreview
import app.flashcards.data.ai.aiCall
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptDefaults
import app.flashcards.domain.prompts.PromptKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Edits the prompts of one language at a time. Every change is saved right away; text equal
 * to the built-in prompt counts as not customised.
 */
class PromptsViewModel(
  private val repo: FlashRepository,
  private val prefs: UserPrefs,
  initialLanguage: Language,
  initialKind: PromptKind = PromptKind.Translate,
  private val assistant: Assistant? = null,
  aiGate: AiGate? = null,
) : ViewModel(), PromptsModel {
  /** Languages used by any deck (the one opened is always included). */
  override var languages by mutableStateOf(listOf(initialLanguage))
    private set

  override var language by mutableStateOf(initialLanguage)
    private set

  override var kind by mutableStateOf(initialKind)
    private set

  override var text by mutableStateOf(TextFieldValue(""))
    private set

  override var loaded by mutableStateOf(false)
    private set

  override val custom: Boolean get() = loaded && text.text != PromptDefaults.text(language, kind)

  override var ai by mutableStateOf(AiStatus.NoKey)
    private set

  /** The word the test runs on (from a card of a deck with this language; editable). */
  override var sample by mutableStateOf("")
    private set

  override var testing by mutableStateOf(false)
    private set

  override var preview by mutableStateOf<PromptPreview?>(null)
    private set

  override var testFailure by mutableStateOf<AiError?>(null)
    private set

  private var loading: Job? = null
  private var testJob: Job? = null

  /** The deck's other language for [language] (what translations come from). */
  private var other: Language = Language("en")

  init {
    aiGate?.let { g -> viewModelScope.launch { g.status.collect { ai = it } } }
  }

  init {
    viewModelScope.launch {
      val used = repo.observeDeckOverviews().first().flatMap { listOf(it.deck.front, it.deck.back) }.distinct()
      languages = if (initialLanguage in used) used else listOf(initialLanguage) + used
    }
    load()
  }

  override fun selectLanguage(l: Language) {
    if (l == language) return
    language = l
    load()
  }

  override fun selectKind(k: PromptKind) {
    if (k == kind) return
    kind = k
    load()
  }

  override fun changeSample(v: String) {
    sample = v
  }

  /** Runs the prompt as it is in the editor (saved or not) on [sample]. */
  override fun test() {
    val a = assistant ?: return
    if (!loaded || testing || sample.isBlank() || ai != AiStatus.Ready) return
    testing = true
    testFailure = null
    val l = language
    val k = kind
    val template = text.text
    testJob =
      viewModelScope.launch {
        try {
          preview = aiCall { a.preview(l, other, k, template, sample.trim()) }
        } catch (e: AiException) {
          testFailure = e.error
        } finally {
          testing = false
        }
      }
  }

  override fun edit(v: TextFieldValue) {
    if (!loaded) return
    val changed = v.text != text.text
    text = v
    if (changed) save()
  }

  /** Puts `{{name}}` where the cursor is (replacing any selection). */
  override fun insert(variable: String) {
    if (!loaded) return
    val token = PromptDefaults.variable(variable)
    val t = text
    val start = minOf(t.selection.start, t.selection.end)
    val end = maxOf(t.selection.start, t.selection.end)
    edit(TextFieldValue(t.text.replaceRange(start, end, token), TextRange(start + token.length)))
  }

  override fun reset() {
    if (!loaded) return
    edit(TextFieldValue(PromptDefaults.text(language, kind)))
  }

  private fun save() {
    val l = language
    val k = kind
    val v = text.text
    viewModelScope.launch { prefs.setPrompt(l, k, v) }
  }

  private fun load() {
    loading?.cancel()
    testJob?.cancel()
    testing = false
    loaded = false
    preview = null
    testFailure = null
    val l = language
    val k = kind
    loading =
      viewModelScope.launch {
        val prompt = prefs.prompt(l, k).first()
        text = TextFieldValue(prompt.text)
        loadSample(l, k)
        loaded = true
      }
  }

  /** A word from the first card of a deck with [l]; for Translate, its other side (the text to translate). */
  private suspend fun loadSample(l: Language, k: PromptKind) {
    val deck = repo.observeDeckOverviews().first().map { it.deck }.firstOrNull { it.front == l || it.back == l }
    if (deck == null) {
      other = if (l.code == "en") Language("de") else Language("en")
      sample = ""
      return
    }
    val inFront = deck.front == l
    other = if (inFront) deck.back else deck.front
    val card = repo.observeCards(deck.id).first().firstOrNull()
    sample =
      when {
        card == null -> ""
        // Translate turns the other language into this one.
        k == PromptKind.Translate -> if (inFront) card.back else card.front
        else -> if (inFront) card.front else card.back
      }
  }
}
