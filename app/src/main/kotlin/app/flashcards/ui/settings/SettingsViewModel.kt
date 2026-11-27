package app.flashcards.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.ApiKeyStore
import app.flashcards.data.FlashRepository
import app.flashcards.data.UserPrefs
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiException
import app.flashcards.data.ai.AiGate
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.Assistant
import app.flashcards.data.ai.aiCall
import kotlinx.coroutines.flow.MutableStateFlow
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Language
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A language with prompts, and how many of its prompts the user changed. */
data class PromptLanguage(val language: Language, val custom: Int)

/** The TEST button's last result. */
sealed interface KeyTest {
  data object Idle : KeyTest

  data object Running : KeyTest

  data object Works : KeyTest

  data class Failed(val error: AiError) : KeyTest
}

sealed interface SettingsUiState {
  data object Loading : SettingsUiState

  data class Ready(
    /** The deck Settings was opened from, for its own options (null from nowhere in particular). */
    val deck: Deck?,
    /** The saved key, shortened for display ("sk-ant-…a1b2"), or null if none is saved. */
    val keyHint: String?,
    val offlineOnly: Boolean,
    val aiWifiOnly: Boolean,
    /** Examples and details are written right after a translation. */
    val aiAutoGenerate: Boolean = true,
    /** An icon is drawn right after a translation (cards without an image). */
    val aiAutoDraw: Boolean = true,
    /** Every language used by a deck, in deck order. */
    val languages: List<PromptLanguage>,
    val cards: Int,
    val decks: Int,
    /** Whether AI can be used now (TEST needs it). */
    val ai: AiStatus = AiStatus.NoKey,
    val keyTest: KeyTest = KeyTest.Idle,
  ) : SettingsUiState
}

class SettingsViewModel(
  private val repo: FlashRepository,
  private val prefs: UserPrefs,
  private val keys: ApiKeyStore,
  private val deckId: Long?,
  private val assistant: Assistant,
  aiGate: AiGate,
) : ViewModel() {
  private data class Switches(val offline: Boolean, val wifi: Boolean, val auto: Boolean, val draw: Boolean)

  private val keyTest = MutableStateFlow<KeyTest>(KeyTest.Idle)

  val state: StateFlow<SettingsUiState> =
    combine(
        repo.observeDeckOverviews(),
        keys.hasKey,
        combine(prefs.offlineOnly, prefs.aiWifiOnly, prefs.aiAutoGenerate, prefs.aiAutoDraw, ::Switches),
        prefs.customPromptCounts,
        combine(aiGate.status, keyTest, ::Pair),
      ) { overviews, hasKey, switches, custom, (ai, test) ->
        val languages = overviews.flatMap { listOf(it.deck.front, it.deck.back) }.distinct()
        SettingsUiState.Ready(
          deck = overviews.firstOrNull { it.deck.id == deckId }?.deck,
          keyHint = if (hasKey) keys.get()?.let(::hint) else null,
          offlineOnly = switches.offline,
          aiWifiOnly = switches.wifi,
          aiAutoGenerate = switches.auto,
          aiAutoDraw = switches.draw,
          languages = languages.map { PromptLanguage(it, custom[it.code] ?: 0) },
          cards = overviews.sumOf { it.totalCards },
          decks = overviews.size,
          ai = ai,
          keyTest = test,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState.Loading)

  fun saveKey(key: String) {
    keys.set(key)
    keyTest.value = KeyTest.Idle
  }

  fun removeKey() {
    keys.set(null)
    keyTest.value = KeyTest.Idle
  }

  /** Sends a tiny request to check the saved key. */
  fun testKey() {
    if (keyTest.value == KeyTest.Running) return
    keyTest.value = KeyTest.Running
    viewModelScope.launch {
      keyTest.value =
        try {
          aiCall { assistant.checkKey() }
          KeyTest.Works
        } catch (e: AiException) {
          KeyTest.Failed(e.error)
        }
    }
  }

  fun setOfflineOnly(on: Boolean) {
    viewModelScope.launch { prefs.setOfflineOnly(on) }
  }

  fun setAiAutoDraw(on: Boolean) {
    viewModelScope.launch { prefs.setAiAutoDraw(on) }
  }

  fun setAiAutoGenerate(on: Boolean) {
    viewModelScope.launch { prefs.setAiAutoGenerate(on) }
  }

  fun setAiWifiOnly(on: Boolean) {
    viewModelScope.launch { prefs.setAiWifiOnly(on) }
  }

  fun setStudyReverse(on: Boolean) {
    val id = deckId ?: return
    viewModelScope.launch { repo.setStudyReverse(id, on) }
  }

  companion object {
    /** Enough of the key to recognise it, not enough to use it. */
    fun hint(key: String): String =
      if (key.length <= 12) "•".repeat(key.length) else key.take(7) + "…" + key.takeLast(4)
  }
}
