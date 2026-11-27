package app.flashcards.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.Prompt
import app.flashcards.domain.prompts.PromptDefaults
import app.flashcards.domain.prompts.PromptKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Small user preferences that aren't part of the card data. */
class UserPrefs(private val store: DataStore<Preferences>) {
  private object Keys {
    val selectedDeck = longPreferencesKey("selected_deck")
    val offlineOnly = booleanPreferencesKey("offline_only")
    val aiWifiOnly = booleanPreferencesKey("ai_wifi_only")
    val aiAutoGenerate = booleanPreferencesKey("ai_auto_generate")
    val aiAutoDraw = booleanPreferencesKey("ai_auto_draw")

    fun prompt(language: Language, kind: PromptKind) = stringPreferencesKey("prompt.${language.code}.${kind.name}")
  }

  /** The deck Home last showed, or null before the first choice. */
  val selectedDeckId: Flow<Long?> = store.data.map { it[Keys.selectedDeck] }

  suspend fun selectDeck(id: Long) {
    store.edit { it[Keys.selectedDeck] = id }
  }

  /** "Offline only": every AI button off. */
  val offlineOnly: Flow<Boolean> = store.data.map { it[Keys.offlineOnly] ?: false }

  suspend fun setOfflineOnly(on: Boolean) {
    store.edit { it[Keys.offlineOnly] = on }
  }

  /** Use AI only on Wi-Fi, not on mobile data. */
  val aiWifiOnly: Flow<Boolean> = store.data.map { it[Keys.aiWifiOnly] ?: false }

  suspend fun setAiWifiOnly(on: Boolean) {
    store.edit { it[Keys.aiWifiOnly] = on }
  }

  /** After a translation, also write examples and details (each its own request). */
  val aiAutoGenerate: Flow<Boolean> = store.data.map { it[Keys.aiAutoGenerate] ?: true }

  suspend fun setAiAutoGenerate(on: Boolean) {
    store.edit { it[Keys.aiAutoGenerate] = on }
  }

  /** After a translation, also draw an icon for a card without an image. */
  val aiAutoDraw: Flow<Boolean> = store.data.map { it[Keys.aiAutoDraw] ?: true }

  suspend fun setAiAutoDraw(on: Boolean) {
    store.edit { it[Keys.aiAutoDraw] = on }
  }

  /** The prompt in use for [language] and [kind]: the user's version, else the built-in one. */
  fun prompt(language: Language, kind: PromptKind): Flow<Prompt> =
    store.data.map { prefs ->
      val custom = prefs[Keys.prompt(language, kind)]
      Prompt(language, kind, custom ?: PromptDefaults.text(language, kind), custom != null)
    }

  /** How many prompts the user changed, per language code (languages without changes are left out). */
  val customPromptCounts: Flow<Map<String, Int>> =
    store.data.map { prefs ->
      prefs.asMap().keys.map { it.name }.filter { it.startsWith("prompt.") }.groupingBy { it.split('.')[1] }.eachCount()
    }

  /** Saves [text] as the prompt; text equal to the built-in prompt (or null) resets it. */
  suspend fun setPrompt(language: Language, kind: PromptKind, text: String?) {
    store.edit {
      if (text == null || text == PromptDefaults.text(language, kind)) it.remove(Keys.prompt(language, kind))
      else it[Keys.prompt(language, kind)] = text
    }
  }
}
