package app.flashcards.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Small user preferences that aren't part of the card data. */
class UserPrefs(private val store: DataStore<Preferences>) {
  private object Keys {
    val selectedDeck = longPreferencesKey("selected_deck")
  }

  /** The deck Home last showed, or null before the first choice. */
  val selectedDeckId: Flow<Long?> = store.data.map { it[Keys.selectedDeck] }

  suspend fun selectDeck(id: Long) {
    store.edit { it[Keys.selectedDeck] = id }
  }
}
