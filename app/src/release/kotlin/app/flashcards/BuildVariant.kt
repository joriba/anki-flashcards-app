package app.flashcards

import kotlinx.coroutines.CoroutineScope

/** Release builds start empty: Home prompts for the first deck. */
object BuildVariant {
  @Suppress("UNUSED_PARAMETER")
  fun onAppStart(scope: CoroutineScope, container: AppContainer) = Unit
}
