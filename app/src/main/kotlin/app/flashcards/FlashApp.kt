package app.flashcards

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FlashApp : Application() {
  /** Lives as long as the process; for work that must outlive a screen (e.g. seeding). */
  val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer.create(this)
    // Debug builds seed the sample deck; release builds do nothing (see src/debug, src/release).
    BuildVariant.onAppStart(appScope, container)
    // Photos picked for a card that was never saved, or replaced since.
    appScope.launch { container.photos.sweep(container.repository.photosInUse()) }
  }
}
