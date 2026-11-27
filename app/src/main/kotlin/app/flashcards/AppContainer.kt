package app.flashcards

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import app.flashcards.data.ApiKeyStore
import app.flashcards.data.ai.AiClient
import app.flashcards.data.ai.AiGate
import app.flashcards.data.ai.AndroidNetworkMonitor
import app.flashcards.data.ai.Assistant
import app.flashcards.data.ai.ClaudeClient
import app.flashcards.data.ai.NetworkMonitor
import app.flashcards.data.FlashRepository
import app.flashcards.data.KeystoreApiKeyStore
import app.flashcards.data.PhotoStore
import app.flashcards.data.UserPrefs
import app.flashcards.data.db.FlashDatabase
import app.flashcards.domain.srs.Srs
import app.flashcards.domain.srs.StudyCalendar
import java.io.File
import java.time.Clock
import java.time.ZoneId

private val Context.prefsStore: DataStore<Preferences> by preferencesDataStore(name = "prefs")

/**
 * Hand-rolled dependency container: one per process, created by [FlashApp]. Tests build their
 * own with an in-memory database, a test clock and a temporary preferences file.
 */
class AppContainer(
  val db: FlashDatabase,
  val clock: Clock,
  val calendar: StudyCalendar,
  prefsStore: DataStore<Preferences>,
  val photos: PhotoStore,
  val apiKeys: ApiKeyStore,
  val network: NetworkMonitor,
  /** Builds the AI client; the real one reads the key from [apiKeys] on each call. */
  ai: (ApiKeyStore) -> AiClient = ::ClaudeClient,
  val srs: Srs = Srs(),
) {
  val repository = FlashRepository(db, srs, clock, calendar)
  val prefs = UserPrefs(prefsStore)
  val aiGate = AiGate(apiKeys, prefs, network)
  val assistant = Assistant(ai(apiKeys), prefs)

  companion object {
    fun create(context: Context): AppContainer {
      val zone = ZoneId.systemDefault()
      return AppContainer(
        db = FlashDatabase.open(context),
        clock = Clock.system(zone),
        calendar = StudyCalendar(zone),
        prefsStore = context.applicationContext.prefsStore,
        photos = PhotoStore(File(context.filesDir, "photos"), context.cacheDir),
        apiKeys = KeystoreApiKeyStore(context.applicationContext),
        network = AndroidNetworkMonitor(context.applicationContext),
      )
    }
  }
}
