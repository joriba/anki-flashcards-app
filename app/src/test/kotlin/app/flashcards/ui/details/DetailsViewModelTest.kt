package app.flashcards.ui.details

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.domain.details.DetailSection
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.domain.model.Language
import app.flashcards.testing.TestClock
import app.flashcards.testing.testContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DetailsViewModelTest {
  @get:Rule val tmp = TemporaryFolder()
  private lateinit var app: AppContainer

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    app = testContainer(tmp.root, TestClock(java.time.Instant.EPOCH).apply { setLocal("2026-11-26T09:00") })
  }

  @After
  fun tearDown() {
    app.db.close()
    Dispatchers.resetMain()
  }

  private suspend fun DetailsViewModel.await(ok: (DetailsUiState) -> Boolean) =
    withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(ok) } }

  @Test
  fun loadsTheCardWithItsSectionsAndFollowsEdits() = runTest {
    val deck = app.repository.createDeck(Language("de"), Language("en"))
    val card = app.repository.addCard(deck.id, CardContent("der Apfel", "apple", details = "Origin: old\n\nForms: die Äpfel", detailsOrigin = DetailsOrigin.User))
    val vm = DetailsViewModel(app.repository, card.id)

    val ready = vm.await { it is DetailsUiState.Ready } as DetailsUiState.Ready
    assertEquals(deck.id, ready.deck.id)
    assertEquals(listOf(DetailSection("Origin", "old"), DetailSection("Forms", "die Äpfel")), ready.sections)

    app.repository.updateCard(card.id, CardContent("der Apfel", "apple", details = "Memory hook: a day"))
    vm.refresh()
    vm.await { it is DetailsUiState.Ready && it.sections == listOf(DetailSection("Memory hook", "a day")) }

    app.repository.deleteCard(card.id)
    vm.refresh()
    vm.await { it == DetailsUiState.Missing }
  }
}
