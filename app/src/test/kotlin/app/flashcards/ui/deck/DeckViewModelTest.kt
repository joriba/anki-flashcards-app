package app.flashcards.ui.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.domain.browse.CardFilter
import app.flashcards.domain.browse.DueLabel
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.Grade
import app.flashcards.testing.TestClock
import app.flashcards.testing.testContainer
import java.time.Duration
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DeckViewModelTest {
  @get:Rule val tmp = TemporaryFolder()
  private val clock = TestClock(java.time.Instant.EPOCH).apply { setLocal("2026-11-26T09:00") }
  private lateinit var app: AppContainer

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    app = testContainer(tmp.root, clock)
  }

  @After
  fun tearDown() {
    app.db.close()
    Dispatchers.resetMain()
  }

  private suspend fun DeckViewModel.ready(ok: (DeckUiState.Ready) -> Boolean = { true }) =
    withContext(Dispatchers.Default) { withTimeout(5_000) { state.first { it is DeckUiState.Ready && ok(it) } as DeckUiState.Ready } }

  @Test
  fun listsSearchesAndFiltersTheDecksCards() = runTest {
    val deck = app.repository.createDeck(Language("de"), Language("en"))
    val apfel = app.repository.addCard(deck.id, CardContent("der Apfel", "apple"))
    app.repository.addCard(deck.id, CardContent("die Straße", "street"))
    app.repository.grade(apfel.id, Grade.Easy, 1_000)
    val vm = DeckViewModel(app.repository, deck.id)

    val all = vm.ready { it.rows.size == 2 }
    assertEquals(2, all.totalCards)
    assertEquals(listOf("die Straße", "der Apfel"), all.rows.map { it.card.front }) // new before later
    assertEquals(DueLabel.New, all.rows[0].due)

    vm.setQuery("APF")
    assertEquals(listOf("der Apfel"), vm.ready { it.query == "APF" }.rows.map { it.card.front })
    vm.setQuery("")
    vm.setFilter(CardFilter.New)
    val fresh = vm.ready { it.filter == CardFilter.New && it.query.isEmpty() }
    assertEquals(listOf("die Straße"), fresh.rows.map { it.card.front })
    assertEquals(2, fresh.totalCards) // the header still knows the whole deck
  }

  @Test
  fun followsChangesAndTheDate() = runTest {
    val deck = app.repository.createDeck(Language("de"), Language("en"))
    val card = app.repository.addCard(deck.id, CardContent("der Apfel", "apple"))
    app.repository.grade(card.id, Grade.Easy, 1_000)
    val vm = DeckViewModel(app.repository, deck.id)
    val due = vm.ready().rows.single().due
    assertTrue("Easy sends it out by days, was $due", due != DueLabel.Today && due != DueLabel.New)

    app.repository.addCard(deck.id, CardContent("das Fenster", "window"))
    vm.ready { it.rows.size == 2 }

    clock.advance(Duration.ofDays(60))
    vm.refresh()
    vm.ready { r -> r.rows.any { it.card.id == card.id && it.due == DueLabel.Today } }
  }

  @Test
  fun aMissingDeck() = runTest {
    val vm = DeckViewModel(app.repository, 42)
    withContext(Dispatchers.Default) { withTimeout(5_000) { vm.state.first { it == DeckUiState.Missing } } }
  }
}
