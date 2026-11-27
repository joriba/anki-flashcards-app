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

  private var loading: Job? = null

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
    loaded = false
    val l = language
    val k = kind
    loading =
      viewModelScope.launch {
        val prompt = prefs.prompt(l, k).first()
        text = TextFieldValue(prompt.text)
        loaded = true
      }
  }
}
