package app.flashcards

import app.flashcards.debug.SampleDeck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Debug builds seed the design's German sample deck on first launch (when there are no decks). */
object BuildVariant {
  fun onAppStart(scope: CoroutineScope, container: AppContainer) {
    scope.launch { SampleDeck.seedIfEmpty(container.db, container.calendar, container.clock.instant()) }
  }
}
