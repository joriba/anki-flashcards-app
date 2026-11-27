package app.flashcards.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.flashcards.AppContainer
import app.flashcards.ui.deck.DeckActions
import app.flashcards.ui.deck.DeckScreen
import app.flashcards.ui.deck.DeckViewModel
import app.flashcards.ui.home.HomeActions
import app.flashcards.ui.home.HomeScreen
import app.flashcards.ui.home.HomeViewModel
import app.flashcards.ui.newdeck.NewDeckScreen
import app.flashcards.ui.review.ReviewActions
import app.flashcards.ui.review.ReviewScreen
import app.flashcards.ui.review.ReviewViewModel
import app.flashcards.ui.stats.StatsActions
import app.flashcards.ui.stats.StatsScreen
import app.flashcards.ui.stats.StatsViewModel
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute : NavKey

@Serializable data object NewDeckRoute : NavKey

@Serializable data class ReviewRoute(val deckId: Long) : NavKey

@Serializable data class DeckRoute(val deckId: Long) : NavKey

/** [epochDay]: the day to show ([java.time.LocalDate.toEpochDay]). */
@Serializable data class StatsRoute(val deckId: Long, val epochDay: Long) : NavKey

/** The whole app below the theme. Takes its dependencies explicitly so tests can supply fakes. */
@Composable
fun FlashAppContent(container: AppContainer, modifier: Modifier = Modifier) {
  val backStack = rememberNavBackStack(HomeRoute)
  val scope = rememberCoroutineScope()

  NavDisplay(
    backStack = backStack,
    modifier = modifier,
    onBack = { backStack.removeLastOrNull() },
    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider =
      entryProvider {
        entry<HomeRoute> {
          val vm = viewModel { HomeViewModel(container.repository, container.prefs) }
          LifecycleResumeEffect(vm) {
            vm.refresh()
            onPauseOrDispose {}
          }
          val state by vm.state.collectAsStateWithLifecycle()
          HomeScreen(
            state,
            HomeActions(
              onSelectDeck = vm::selectDeck,
              onNewDeck = { backStack.add(NewDeckRoute) },
              onStudy = { backStack.add(ReviewRoute(it)) },
              onBrowse = { backStack.add(DeckRoute(it)) },
              onDay = { id, day -> backStack.add(StatsRoute(id, day.toEpochDay())) },
              // New card and settings arrive in later milestones.
            ),
          )
        }
        entry<ReviewRoute> { route ->
          val vm = viewModel { ReviewViewModel(container.repository, route.deckId) }
          LifecycleResumeEffect(vm) {
            vm.refresh()
            onPauseOrDispose {}
          }
          val state by vm.state.collectAsStateWithLifecycle()
          ReviewScreen(
            state,
            ReviewActions(
              onBack = { backStack.removeLastOrNull() },
              onFlip = vm::flip,
              onGrade = vm::grade,
              // Edit, details, AI, new card and settings arrive in later milestones.
            ),
          )
        }
        entry<DeckRoute> { route ->
          val vm = viewModel { DeckViewModel(container.repository, route.deckId) }
          LifecycleResumeEffect(vm) {
            vm.refresh()
            onPauseOrDispose {}
          }
          val state by vm.state.collectAsStateWithLifecycle()
          DeckScreen(
            state,
            DeckActions(
              onBack = { backStack.removeLastOrNull() },
              onQuery = vm::setQuery,
              onFilter = vm::setFilter,
              // Editing, new card and settings arrive in later milestones.
            ),
          )
        }
        entry<StatsRoute> { route ->
          val vm = viewModel { StatsViewModel(container.repository, route.deckId, LocalDate.ofEpochDay(route.epochDay)) }
          LifecycleResumeEffect(vm) {
            vm.refresh()
            onPauseOrDispose {}
          }
          val state by vm.state.collectAsStateWithLifecycle()
          StatsScreen(state, StatsActions(onBack = { backStack.removeLastOrNull() }, onSelect = vm::select))
        }
        entry<NewDeckRoute> {
          NewDeckScreen(
            onBack = { backStack.removeLastOrNull() },
            onCreate = { front, back, name ->
              scope.launch {
                val deck = container.repository.createDeck(front, back, name)
                container.prefs.selectDeck(deck.id)
                backStack.removeLastOrNull()
              }
            },
          )
        }
      },
  )
}
