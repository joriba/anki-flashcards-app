package app.flashcards.ui.home

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.Grade
import app.flashcards.domain.stats.DueCounts
import app.flashcards.testing.TestClock
import app.flashcards.testing.testContainer
import java.time.Duration
import java.time.LocalDate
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
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class HomeViewModelTest {
  @get:Rule val tmp = TemporaryFolder()
  private val clock = TestClock(java.time.Instant.EPOCH).apply { setLocal("2026-11-26T09:00") }
  private lateinit var app: AppContainer
  private lateinit var vm: HomeViewModel

  private val de = Language("de")
  private val en = Language("en")

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    app = testContainer(tmp.root, clock)
    vm = HomeViewModel(app.repository, app.prefs, app.aiGate)
  }

  @After
  fun tearDown() {
    app.db.close()
    Dispatchers.resetMain()
  }

  private suspend inline fun <reified T : HomeUiState> await(crossinline ok: (T) -> Boolean = { true }): T =
    // Real time, not runTest's virtual clock: Room emits from its own threads.
    withContext(Dispatchers.Default) { withTimeout(5_000) { vm.state.first { it is T && ok(it) } as T } }

  @Test
  fun withoutDecksItAsksForOne() = runTest {
    await<HomeUiState.NoDecks>()
  }

  @Test
  fun showsTheFirstDeckUntilAnotherIsChosen_andRemembersTheChoice() = runTest {
    val first = app.repository.createDeck(de, en)
    val second = app.repository.createDeck(Language("es"), en)
    assertEquals(first.id, await<HomeUiState.Ready>().selected.deck.id)

    vm.selectDeck(second.id)
    await<HomeUiState.Ready> { it.selected.deck.id == second.id }
    // A fresh ViewModel (e.g. after process death) restores it from preferences.
    val again = HomeViewModel(app.repository, app.prefs, app.aiGate)
    withContext(Dispatchers.Default) {
      withTimeout(5_000) { again.state.first { it is HomeUiState.Ready && it.selected.deck.id == second.id } }
    }
  }

  @Test
  fun aDeletedSelectionFallsBackToTheFirstDeck() = runTest {
    val first = app.repository.createDeck(de, en)
    val second = app.repository.createDeck(Language("es"), en)
    vm.selectDeck(second.id)
    await<HomeUiState.Ready> { it.selected.deck.id == second.id }
    app.repository.deleteDeck(second.id)
    await<HomeUiState.Ready> { it.selected.deck.id == first.id && it.decks.size == 1 }
  }

  @Test
  fun reportsDueCountsStreakAndTheWeek() = runTest {
    val deck = app.repository.createDeck(de, en)
    val a = app.repository.addCard(deck.id, CardContent("der Apfel", "apple"))
    app.repository.addCard(deck.id, CardContent("die Straße", "street"))
    clock.setLocal("2026-11-24T19:00") // Tuesday
    app.repository.grade(a.id, Grade.Again, 1_000)
    app.repository.grade(a.id, Grade.Know, 1_000)
    clock.setLocal("2026-11-26T09:00")
    vm.refresh()

    val s = await<HomeUiState.Ready> { it.streak == 0 }
    assertEquals(DueCounts(new = 1, learn = 1), s.selected.due)
    assertEquals((23..29).map { LocalDate.of(2026, 11, it) }, s.week.map { it.date })
    assertEquals(listOf(0, 2, 0, 0, 0, 0, 0), s.week.map { it.reviews })
    assertEquals(listOf(DayKind.Past, DayKind.Past, DayKind.Past, DayKind.Today, DayKind.Future, DayKind.Future, DayKind.Future), s.week.map { it.kind })
    assertEquals(1f, s.week[1].fraction)
    assertFalse(s.aiOn)
  }

  @Test
  fun refreshPicksUpANewDay() = runTest {
    val deck = app.repository.createDeck(de, en)
    val card = app.repository.addCard(deck.id, CardContent("der Apfel", "apple"))
    app.repository.grade(card.id, Grade.Easy, 1_000) // due on a later day
    await<HomeUiState.Ready> { it.selected.due.total == 0 }

    clock.advance(Duration.ofDays(30))
    vm.refresh()
    await<HomeUiState.Ready> { it.selected.due == DueCounts(review = 1) }
  }

  @Test
  fun weekRunsMondayToSunday() {
    assertEquals(LocalDate.of(2026, 11, 23), HomeViewModel.weekOf(LocalDate.of(2026, 11, 29)).first())
    assertEquals(LocalDate.of(2026, 11, 30), HomeViewModel.weekOf(LocalDate.of(2026, 11, 30)).first())
    assertEquals(7, HomeViewModel.weekOf(LocalDate.of(2026, 11, 26)).size)
  }

  @Test
  fun barsScaleToTheBusiestDayAndHandleEmptyWeeks() {
    val today = LocalDate.of(2026, 11, 26)
    val week = HomeViewModel.weekOf(today)
    val bars = HomeViewModel.bars(week.zip(listOf(24, 31, 27, 5, 0, 0, 0)).toMap(), today)
    assertEquals(listOf(24 / 31f, 1f, 27 / 31f, 5 / 31f, 0f, 0f, 0f), bars.map { it.fraction })
    assertEquals(List(7) { 0f }, HomeViewModel.bars(week.associateWith { 0 }, today).map { it.fraction })
  }

  @Test
  fun aiIsOnOnceAKeyIsSaved() = runTest {
    app.repository.createDeck(de, en)
    assertFalse(await<HomeUiState.Ready>().aiOn)
    app.apiKeys.set("sk-ant-test")
    await<HomeUiState.Ready> { it.aiOn }
  }
}
