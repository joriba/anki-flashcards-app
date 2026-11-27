package app.flashcards.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import app.flashcards.ui.components.LocalPhotoStore
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.ui.deck.DeckActions
import app.flashcards.ui.home.HomeUiState
import app.flashcards.ui.prompts.PromptsScreen
import app.flashcards.ui.prompts.PromptsViewModel
import app.flashcards.ui.settings.SettingsActions
import app.flashcards.ui.settings.SettingsScreen
import app.flashcards.ui.settings.SettingsViewModel
import app.flashcards.ui.details.DetailsActions
import app.flashcards.ui.details.DetailsScreen
import app.flashcards.ui.chat.ChatScreen
import app.flashcards.ui.chat.ChatViewModel
import app.flashcards.ui.details.DetailsUiState
import app.flashcards.ui.details.DetailsViewModel
import app.flashcards.ui.editor.CardEditorScreen
import app.flashcards.ui.editor.CardEditorViewModel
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

/** New card in [deckId] ([cardId] null) or edit [cardId]. */
@Serializable data class EditorRoute(val deckId: Long, val cardId: Long? = null) : NavKey

@Serializable data class DetailsRoute(val cardId: Long) : NavKey

/** "Ask AI" about a card. */
@Serializable data class ChatRoute(val cardId: Long) : NavKey

/** [deckId]: the deck it was opened from, for that deck's own options. */
@Serializable data class SettingsRoute(val deckId: Long? = null) : NavKey

/** [language]: ISO code of the language whose prompts to show first. */
@Serializable data class PromptsRoute(val language: String, val kind: PromptKind = PromptKind.Translate) : NavKey

/** The whole app below the theme. Takes its dependencies explicitly so tests can supply fakes. */
@Composable
fun FlashAppContent(container: AppContainer, modifier: Modifier = Modifier) {
  val backStack = rememberNavBackStack(HomeRoute)
  val scope = rememberCoroutineScope()

  CompositionLocalProvider(LocalPhotoStore provides container.photos) {
  NavDisplay(
    backStack = backStack,
    modifier = modifier,
    onBack = { backStack.removeLastOrNull() },
    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider =
      entryProvider {
        entry<HomeRoute> {
          val vm = viewModel { HomeViewModel(container.repository, container.prefs, container.aiGate) }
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
              onNewCard = { id -> id?.let { backStack.add(EditorRoute(it)) } },
              onSettings = { backStack.add(SettingsRoute((state as? HomeUiState.Ready)?.selected?.deck?.id)) },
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
              onEdit = { backStack.add(EditorRoute(route.deckId, it)) },
              onDetails = { backStack.add(DetailsRoute(it)) },
              onNewCard = { backStack.add(EditorRoute(route.deckId)) },
              onSettings = { backStack.add(SettingsRoute(route.deckId)) },
              onAskAi = { backStack.add(ChatRoute(it)) },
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
              onEdit = { backStack.add(EditorRoute(route.deckId, it)) },
              onNewCard = { backStack.add(EditorRoute(route.deckId)) },
              onSettings = { backStack.add(SettingsRoute(route.deckId)) },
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
        entry<EditorRoute> { route ->
          val vm = viewModel { CardEditorViewModel(container.repository, container.photos, route.deckId, route.cardId, container.assistant, container.aiGate, container.prefs) }
          LaunchedEffect(vm.result) {
            if (vm.result != null) backStack.removeLastOrNull()
          }
          CardEditorScreen(vm, onClose = { backStack.removeLastOrNull() }, onEditPrompt = { l, k -> backStack.add(PromptsRoute(l.code, k)) })
        }
        entry<DetailsRoute> { route ->
          val vm = viewModel { DetailsViewModel(container.repository, route.cardId) }
          LifecycleResumeEffect(vm) {
            vm.refresh()
            onPauseOrDispose {}
          }
          val state by vm.state.collectAsStateWithLifecycle()
          // Deleted from the editor opened here: nothing left to show.
          LaunchedEffect(state) {
            if (state == DetailsUiState.Missing) backStack.removeLastOrNull()
          }
          DetailsScreen(
            state,
            DetailsActions(
              onBack = { backStack.removeLastOrNull() },
              onEdit = { id -> (state as? DetailsUiState.Ready)?.let { backStack.add(EditorRoute(it.deck.id, id)) } },
            ),
          )
        }
        entry<ChatRoute> { route ->
          val vm = viewModel { ChatViewModel(container.repository, container.assistant, container.aiGate, route.cardId) }
          LaunchedEffect(vm.missing) { if (vm.missing) backStack.removeLastOrNull() }
          ChatScreen(vm, onBack = { backStack.removeLastOrNull() }, onCard = { backStack.add(DetailsRoute(it)) })
        }
        entry<SettingsRoute> { route ->
          val vm = viewModel { SettingsViewModel(container.repository, container.prefs, container.apiKeys, route.deckId, container.assistant, container.aiGate) }
          val state by vm.state.collectAsStateWithLifecycle()
          SettingsScreen(
            state,
            SettingsActions(
              onBack = { backStack.removeLastOrNull() },
              onSaveKey = vm::saveKey,
              onRemoveKey = vm::removeKey,
              onTestKey = vm::testKey,
              onOfflineOnly = vm::setOfflineOnly,
              onAiWifiOnly = vm::setAiWifiOnly,
              onAiAutoGenerate = vm::setAiAutoGenerate,
              onAiAutoDraw = vm::setAiAutoDraw,
              onStudyReverse = vm::setStudyReverse,
              onPrompts = { backStack.add(PromptsRoute(it.code)) },
            ),
          )
        }
        entry<PromptsRoute> { route ->
          val vm = viewModel { PromptsViewModel(container.repository, container.prefs, Language(route.language), route.kind, container.assistant, container.aiGate) }
          PromptsScreen(vm, onBack = { backStack.removeLastOrNull() })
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
}
