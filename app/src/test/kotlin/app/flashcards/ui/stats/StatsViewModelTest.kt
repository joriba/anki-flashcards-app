package app.flashcards.ui.stats

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.Grade
import app.flashcards.testing.TestClock
import app.flashcards.testing.testContainer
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class StatsViewModelTest {
  @get:Rule val tmp = TemporaryFolder()
  private val clock = TestClock(java.time.Instant.EPOCH).apply { setLocal("2026-11-26T09:00") }
  private lateinit var app: AppContainer
  private var deckId = 0L
  private val tue = LocalDate.of(2026, 11, 24)
  private val thu = LocalDate.of(2026, 11, 26)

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

  private suspend fun StatsViewModel.ready(ok: (StatsUiState.Ready) -> Boolean = { true }) =
    withContext(Dispatchers.Default) { withTimeout(5_000) { state.first { it is StatsUiState.Ready && ok(it) } as StatsUiState.Ready } }

  /** Tuesday: one card learnt (Again, then Know), another sent days ahead (Easy). */
  private suspend fun history() {
    deckId = app.repository.createDeck(Language("de"), Language("en")).id
    clock.setLocal("2026-11-24T19:00")
    val a = app.repository.addCard(deckId, CardContent("der Apfel", "apple"))
    val b = app.repository.addCard(deckId, CardContent("die Straße", "street"))
    app.repository.grade(a.id, Grade.Again, 30_000)
    app.repository.grade(a.id, Grade.Know, 30_000)
    app.repository.grade(b.id, Grade.Easy, 30_000)
    clock.setLocal("2026-11-26T09:00")
  }

  @Test
  fun aPastDayShowsWhatWasStudied() = runTest {
    history()
    val s = StatsViewModel(app.repository, deckId, tue).ready()
    assertEquals(tue, s.selected)
    assertEquals(thu, s.today)
    assertEquals((23..29).map { LocalDate.of(2026, 11, it) }, s.week)
    val stats = (s.content as DayContent.Studied).stats
    assertEquals(3, stats.reviews)
    assertEquals(2, stats.minutes) // 90 s
    assertEquals(67, stats.recalledPercent)
    assertEquals(mapOf(Grade.Again to 1, Grade.Hard to 0, Grade.Know to 1, Grade.Easy to 1), stats.byGrade)
    assertEquals(2, stats.newCount)
    assertEquals(1, stats.learnCount)
  }

  @Test
  fun aFutureDayShowsWhatComesBack() = runTest {
    history()
    val vm = StatsViewModel(app.repository, deckId, thu)
    assertEquals(0, (vm.ready().content as DayContent.Studied).stats.reviews)

    // Find the day Straße comes back and select it.
    val due = app.repository.calendar.dayOf(app.repository.observeCards(deckId).first().first { it.front == "die Straße" }.srs.due)
    vm.select(due)
    val s = vm.ready { it.selected == due }
    assertTrue("Easy schedules days ahead, was $due", due.isAfter(thu.plusDays(1)))
    assertEquals(1, (s.content as DayContent.Upcoming).scheduled)
    vm.select(thu.plusDays(1))
    vm.ready { it.selected == thu.plusDays(1) && it.content is DayContent.Upcoming }
  }

  @Test
  fun refreshPicksUpNewReviews() = runTest {
    history()
    val vm = StatsViewModel(app.repository, deckId, thu)
    vm.ready()
    val card = app.repository.observeCards(deckId).first().first()
    app.repository.grade(card.id, Grade.Know, 5_000)
    vm.refresh()
    vm.ready { (it.content as DayContent.Studied).stats.reviews == 1 }
  }

  @Test
  fun aMissingDeck() = runTest {
    val vm = StatsViewModel(app.repository, 7, thu)
    withContext(Dispatchers.Default) { withTimeout(5_000) { vm.state.first { it == StatsUiState.Missing } } }
  }
}
