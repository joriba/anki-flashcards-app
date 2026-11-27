package app.flashcards.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.ApiKeyStore
import app.flashcards.data.FlashRepository
import app.flashcards.data.UserPrefs
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Language
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A language with prompts, and how many of its prompts the user changed. */
data class PromptLanguage(val language: Language, val custom: Int)

sealed interface SettingsUiState {
  data object Loading : SettingsUiState

  data class Ready(
    /** The deck Settings was opened from, for its own options (null from nowhere in particular). */
    val deck: Deck?,
    /** The saved key, shortened for display ("sk-ant-…a1b2"), or null if none is saved. */
    val keyHint: String?,
    val offlineOnly: Boolean,
    val aiWifiOnly: Boolean,
    /** Every language used by a deck, in deck order. */
    val languages: List<PromptLanguage>,
    val cards: Int,
    val decks: Int,
  ) : SettingsUiState
}

class SettingsViewModel(
  private val repo: FlashRepository,
  private val prefs: UserPrefs,
  private val keys: ApiKeyStore,
  private val deckId: Long?,
) : ViewModel() {
  private data class Switches(val offline: Boolean, val wifi: Boolean)

  val state: StateFlow<SettingsUiState> =
    combine(
        repo.observeDeckOverviews(),
        keys.hasKey,
        combine(prefs.offlineOnly, prefs.aiWifiOnly, ::Switches),
        prefs.customPromptCounts,
      ) { overviews, hasKey, switches, custom ->
        val languages = overviews.flatMap { listOf(it.deck.front, it.deck.back) }.distinct()
        SettingsUiState.Ready(
          deck = overviews.firstOrNull { it.deck.id == deckId }?.deck,
          keyHint = if (hasKey) keys.get()?.let(::hint) else null,
          offlineOnly = switches.offline,
          aiWifiOnly = switches.wifi,
          languages = languages.map { PromptLanguage(it, custom[it.code] ?: 0) },
          cards = overviews.sumOf { it.totalCards },
          decks = overviews.size,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState.Loading)

  fun saveKey(key: String) = keys.set(key)

  fun removeKey() = keys.set(null)

  fun setOfflineOnly(on: Boolean) {
    viewModelScope.launch { prefs.setOfflineOnly(on) }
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
