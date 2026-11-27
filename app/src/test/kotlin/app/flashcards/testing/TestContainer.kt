package app.flashcards.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.flashcards.AppContainer
import app.flashcards.data.InMemoryApiKeyStore
import app.flashcards.data.PhotoStore
import app.flashcards.data.db.FlashDatabase
import app.flashcards.domain.srs.Srs
import app.flashcards.domain.srs.SrsSettings
import app.flashcards.domain.srs.StudyCalendar
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * An [AppContainer] for Robolectric tests: in-memory database, movable clock (Thursday
 * 26 Nov 2026, 09:00 Zurich, matching the design's "today"), preferences in [dir].
 */
fun testContainer(
  dir: File,
  clock: TestClock = TestClock(java.time.Instant.EPOCH).apply { setLocal("2026-11-26T09:00") },
  ai: FakeAi = FakeAi(),
  network: FakeNetwork = FakeNetwork(),
  keys: InMemoryApiKeyStore = InMemoryApiKeyStore(),
): AppContainer {
  val db =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FlashDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  val store =
    PreferenceDataStoreFactory.create(
      scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
      produceFile = { File(dir, "prefs.preferences_pb") },
    )
  val photos = PhotoStore(File(dir, "photos"), File(dir, "cache"))
  return AppContainer(db, clock, StudyCalendar(clock.zone), store, photos, keys, network, { ai }, Srs(SrsSettings(fuzz = false)))
}
