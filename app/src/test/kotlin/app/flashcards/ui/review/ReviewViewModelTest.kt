package app.flashcards.ui.review

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.Direction
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.CardPhase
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ReviewViewModelTest {
  @get:Rule val tmp = TemporaryFolder()
  private val clock = TestClock(java.time.Instant.EPOCH).apply { setLocal("2026-11-26T09:00") }
  private lateinit var app: AppContainer
  private var deckId = 0L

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

  private suspend fun deckWith(vararg fronts: String) {
    deckId = app.repository.createDeck(Language("de"), Language("en")).id
    for (f in fronts) {
      app.repository.addCard(deckId, CardContent(f, "$f-en"))
      clock.advance(Duration.ofSeconds(1)) // distinct creation times: new cards come oldest first
    }
  }

  private suspend inline fun <reified T : ReviewUiState> ReviewViewModel.await(crossinline ok: (T) -> Boolean = { true }): T =
    // Real time, not runTest's virtual clock: Room works on its own threads.
    withContext(Dispatchers.Default) { withTimeout(5_000) { state.first { it is T && ok(it) } as T } }

  private suspend fun ReviewViewModel.studying(ok: (ReviewUiState.Studying) -> Boolean = { true }) =
    await<ReviewUiState.Studying>(ok)

  @Test
  fun startsWithTheOldestNewCardAndTheDueCount() = runTest {
    deckWith("der Apfel", "die Straße", "das Fenster")
    val s = ReviewViewModel(app.repository, deckId).studying()
    assertEquals("der Apfel", s.card.front)
    assertEquals(3, s.left)
    assertEquals(0, s.done)
    assertFalse(s.flipped)
    assertFalse(s.ahead)
    assertEquals(0f, s.progress)
  }

  @Test
  fun gradingNeedsTheAnswerShownFirst() = runTest {
    deckWith("der Apfel")
    val vm = ReviewViewModel(app.repository, deckId)
    val card = vm.studying().card
    vm.grade(Grade.Know)
    assertNull(app.repository.card(card.id)!!.srs.lastReview)

    vm.flip()
    vm.studying { it.flipped }
    vm.grade(Grade.Know)
    // The only card, now on a 10-minute learning step: shown again, question side up.
    val again = vm.studying { it.done == 1 }
    assertEquals(card.id, again.card.id)
    assertFalse(again.flipped)
    assertEquals(CardPhase.Learning, again.card.phase)
  }

  @Test
  fun aSessionRunsThroughTheDueCardsThenContinuesAhead() = runTest {
    deckWith("der Apfel", "die Straße")
    val vm = ReviewViewModel(app.repository, deckId)

    // Easy sends a new card out by days, so each one leaves today's queue at once.
    val first = vm.studying().card
    vm.flip()
    vm.grade(Grade.Easy)
    val second = vm.studying { it.done == 1 }
    assertNotEquals(first.id, second.card.id)
    assertEquals(1, second.left)
    assertEquals(0.5f, second.progress)

    vm.flip()
    vm.grade(Grade.Easy)
    val ahead = vm.studying { it.ahead }
    assertEquals(0, ahead.left)
    assertEquals(2, ahead.done)
    assertEquals(1f, ahead.progress)
    // Studying ahead picks the card graded longest ago, not the one just seen.
    assertEquals(first.id, ahead.card.id)
  }

  @Test
  fun againComesBackLaterInTheSession() = runTest {
    deckWith("der Apfel", "die Straße")
    val vm = ReviewViewModel(app.repository, deckId)
    val apfel = vm.studying().card
    vm.flip()
    vm.grade(Grade.Again)
    val next = vm.studying { it.done == 1 }
    assertEquals("die Straße", next.card.front)
    assertEquals(2, next.left) // Apfel is still due today

    clock.advance(Duration.ofMinutes(2))
    vm.flip()
    vm.grade(Grade.Know)
    val back = vm.studying { it.done == 2 }
    assertEquals(apfel.id, back.card.id)
    assertEquals(CardPhase.Learning, back.card.phase)
  }

  @Test
  fun logsTheTimeSpentOnEachCard() = runTest {
    deckWith("der Apfel")
    val vm = ReviewViewModel(app.repository, deckId)
    vm.studying()
    clock.advance(Duration.ofSeconds(12))
    vm.flip()
    vm.grade(Grade.Know)
    vm.studying { it.done == 1 }
    val today = app.repository.today()
    val stats = withContext(Dispatchers.Default) { app.repository.dayStats(deckId, today) }
    assertEquals(1, stats.reviews)
    assertEquals(1, stats.minutes) // 12 s shows as the minimum of one minute
    assertEquals(1, stats.byGrade[Grade.Know])
  }

  @Test
  fun refreshKeepsTheCardOnScreenWithItsLatestContent() = runTest {
    deckWith("der Apfel", "die Straße")
    val vm = ReviewViewModel(app.repository, deckId)
    val card = vm.studying().card
    vm.flip()
    app.repository.updateCard(card.id, CardContent("der Apfel", "apple (fruit)"))
    vm.refresh()
    val s = vm.studying { it.card.back == "apple (fruit)" }
    assertEquals(card.id, s.card.id)
    assertTrue("flip survives an edit", s.flipped)
  }

  @Test
  fun refreshMovesOnWhenTheCardWasDeleted() = runTest {
    deckWith("der Apfel", "die Straße")
    val vm = ReviewViewModel(app.repository, deckId)
    val card = vm.studying().card
    app.repository.deleteCard(card.id)
    vm.refresh()
    val s = vm.studying { it.card.id != card.id }
    assertEquals("die Straße", s.card.front)
    assertEquals(1, s.left)
  }

  @Test
  fun emptyAndMissingDecks() = runTest {
    deckWith()
    val empty = ReviewViewModel(app.repository, deckId).await<ReviewUiState.Nothing>()
    assertEquals(deckId, empty.deck!!.id)
    val missing = ReviewViewModel(app.repository, 999).await<ReviewUiState.Nothing>()
    assertNull(missing.deck)
  }

  @Test
  fun aReverseDeckAsksTheOtherWayRoundOnceTheFrontWasStudied() = runTest {
    deckWith("der Apfel", "die Straße")
    app.repository.setStudyReverse(deckId, true)
    val vm = ReviewViewModel(app.repository, deckId)
    val apfel = vm.studying().card
    assertEquals(Direction.Forward, vm.studying().direction)
    vm.flip()
    vm.grade(Grade.Easy)

    // Never the other side of the card just seen: Straße first, then Apfel reversed.
    val strasse = vm.studying { it.done == 1 }
    assertEquals("die Straße", strasse.card.front)
    assertEquals(Direction.Forward, strasse.direction)
    vm.flip()
    vm.grade(Grade.Easy)

    val reverse = vm.studying { it.done == 2 }
    assertEquals(apfel.id, reverse.card.id)
    assertEquals(Direction.Reverse, reverse.direction)
    vm.flip()
    vm.grade(Grade.Easy)
    vm.studying { it.done == 3 }
    val graded = app.repository.card(apfel.id)!!
    assertFalse(graded.reverse!!.isNew)
    assertTrue(graded.reverse!!.due.isAfter(clock.now))
  }
}
