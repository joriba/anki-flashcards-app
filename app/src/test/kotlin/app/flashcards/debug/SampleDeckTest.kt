package app.flashcards.debug

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.domain.srs.CardPhase
import app.flashcards.testing.testContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SampleDeckTest {
  @get:Rule val tmp = TemporaryFolder()
  private lateinit var app: AppContainer

  @Before fun setUp() { app = testContainer(tmp.root) }

  @After fun tearDown() = app.db.close()

  private suspend fun seed() = SampleDeck.seedIfEmpty(app.db, app.calendar, app.clock.instant(), app.srs)

  @Test
  fun seedsTheDesignsGermanDeckWithRealHistory() = runTest {
    assertTrue(seed())
    val overview = app.repository.observeDeckOverviews().first().single()
    assertEquals("Deutsch ⇄ English", overview.deck.name)
    assertEquals(14, overview.totalCards)

    val cards = app.repository.observeCards(overview.deck.id).first()
    val phases = cards.groupingBy { it.phase }.eachCount()
    assertEquals(SampleDeck.NEW_CARDS, phases[CardPhase.New])
    assertEquals(setOf("die Heimat", "die Entscheidung", "die Verspätung"), cards.filter { it.srs.isNew }.map { it.front }.toSet())
    // Three weeks of history produce studied cards past the learning stage.
    assertTrue("phases: $phases", (phases[CardPhase.Review] ?: 0) + (phases[CardPhase.Mature] ?: 0) >= 5)
    assertTrue(cards.all { it.examples.size == 2 && it.pronunciation.startsWith("/") })
  }

  @Test
  fun historyGivesAStreakAndStatsButLeavesTodayOpen() = runTest {
    seed()
    val deckId = app.repository.observeDeckOverviews().first().single().deck.id
    val today = app.repository.today()
    assertEquals(SampleDeck.HISTORY_DAYS.toInt(), app.repository.observeStreak().first())
    assertEquals(0, app.repository.dayStats(deckId, today).reviews)
    val yesterday = app.repository.dayStats(deckId, today.minusDays(1))
    assertTrue(yesterday.reviews > 0)
    assertTrue(yesterday.minutes > 0)
  }

  @Test
  fun neverSeedsOverExistingDecks() = runTest {
    assertTrue(seed())
    assertFalse(seed())
    assertEquals(1, app.repository.observeDeckOverviews().first().size)
  }
}
