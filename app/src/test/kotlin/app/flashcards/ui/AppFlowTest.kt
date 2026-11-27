package app.flashcards.ui

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.debug.SampleDeck
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.Language
import app.flashcards.testing.testContainer
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/** End to end through navigation, view models, repository, Room and DataStore. */
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
  @get:Rule val tmp = TemporaryFolder()
  @get:Rule val rule = createComposeRule()
  private lateinit var app: AppContainer

  @Before fun setUp() { app = testContainer(tmp.root) }

  @After fun tearDown() = app.db.close()

  private fun start() = rule.setContent { FlashTheme(ThemeMode.Light) { FlashAppContent(app) } }

  /** Room and DataStore work on their own threads, so wait for the UI to catch up. */
  private fun ComposeContentTestRule.waitFor(m: SemanticsMatcher) =
    waitUntil(5_000) { onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }

  @Test
  fun firstLaunchCreatesADeckAndLandsOnIt() {
    start()
    rule.waitFor(hasText("No decks yet"))
    rule.onNodeWithText("CREATE DECK").performClick()

    rule.onAllNodesWithText("Deutsch")[0].performClick()
    rule.onNodeWithText("CREATE DECK").performClick()

    rule.waitFor(hasText("Add a card") and hasText("THIS DECK IS EMPTY"))
    rule.onNodeWithText("Deutsch ⇄ English").assertExists()
    rule.onNodeWithText("BROWSE CARDS · 0").assertExists()
  }

  @Test
  fun switchingDecksIsRemembered() {
    runBlocking {
      app.repository.createDeck(Language("de"), Language("en"))
      app.repository.createDeck(Language("es"), Language("en"))
    }
    start()
    rule.waitFor(hasText("Deutsch ⇄ English"))
    rule.onNodeWithContentDescription("Switch deck: Deutsch ⇄ English").performClick()
    rule.onNodeWithText("Español ⇄ English").performClick()

    rule.waitFor(hasText("Español ⇄ English"))
    val esId = runBlocking { app.repository.observeDeckOverviews().first().first { it.deck.front.code == "es" }.deck.id }
    rule.waitUntil(5_000) { runBlocking { app.prefs.selectedDeckId.first() } == esId }
  }

  @Test
  fun newDeckFromTheMenuBecomesTheSelectedDeck() {
    runBlocking { app.repository.createDeck(Language("de"), Language("en")) }
    start()
    rule.waitFor(hasText("Deutsch ⇄ English"))
    rule.onNodeWithContentDescription("Switch deck: Deutsch ⇄ English").performClick()
    rule.onNodeWithText("NEW DECK").performClick()
    rule.onAllNodesWithText("日本語")[0].performScrollTo().performClick()
    rule.onNodeWithText("CREATE DECK").performClick()

    // Back on Home, with the new deck selected.
    rule.waitFor(hasContentDescription("Switch deck: 日本語 ⇄ English"))
    rule.onNodeWithText("BROWSE CARDS · 0").assertExists()
  }

  @Test
  fun seededDebugDeckShowsItsHistory() {
    runBlocking { SampleDeck.seedIfEmpty(app.db, app.calendar, app.clock.instant(), app.srs) }
    start()
    rule.waitFor(hasText("BROWSE CARDS · 14"))
    rule.onNode(hasText("${SampleDeck.HISTORY_DAYS}") and hasText("DAY STREAK")).assertExists()
    val due = runBlocking { app.repository.observeDeckOverviews().first().single().due }
    assertEquals(SampleDeck.NEW_CARDS, due.new)
    rule.onNode(hasText("${due.total}") and hasText("DUE TODAY")).assertExists()
  }

  @Test
  fun studyingFromHomeGradesCardsAndUpdatesTheCounts() {
    runBlocking {
      val deck = app.repository.createDeck(Language("de"), Language("en"))
      app.repository.addCard(deck.id, CardContent("der Apfel", "apple"))
      app.repository.addCard(deck.id, CardContent("die Straße", "street"))
    }
    start()
    rule.waitFor(hasText("Start studying"))
    rule.onNodeWithText("Start studying").performClick()

    rule.waitFor(hasContentDescription("Question: der Apfel"))
    rule.onNodeWithText("2 LEFT").assertExists()
    rule.onNodeWithContentDescription("Question: der Apfel").performClick()
    rule.onNodeWithContentDescription("Answer: apple").performTouchInput { swipeDown() } // Easy

    rule.waitFor(hasContentDescription("Question: die Straße"))
    rule.onNodeWithText("1 LEFT").assertExists()
    rule.onNodeWithContentDescription("Question: die Straße").performClick()
    rule.onNodeWithContentDescription("Answer: street").performTouchInput { swipeDown() }

    rule.waitFor(hasText("DUE DONE · STUDYING AHEAD"))
    rule.onNodeWithContentDescription("Back").performClick()
    rule.waitFor(hasText("Keep studying"))
    rule.onNode(hasText("0") and hasText("DUE TODAY")).assertExists()
    rule.onNode(hasText("1") and hasText("DAY STREAK")).assertExists()
  }

  @Test
  fun browseAndStatisticsFromHome() {
    runBlocking { SampleDeck.seedIfEmpty(app.db, app.calendar, app.clock.instant(), app.srs) }
    start()
    rule.waitFor(hasText("BROWSE CARDS · 14"))
    rule.onNodeWithText("BROWSE CARDS · 14").performClick()
    rule.waitFor(hasText("14 OF 14 CARDS"))
    rule.onNode(hasText("NEW") and hasClickAction()).performClick() // the tab, not the rows
    rule.waitFor(hasText("3 OF 14 CARDS"))
    rule.onNodeWithText("die Heimat").assertExists()
    rule.onNodeWithContentDescription("Back").performClick()

    // Yesterday (Wednesday 25) was the last day of seeded history.
    rule.waitFor(hasContentDescription("Statistics for Wednesday 25"))
    rule.onNodeWithContentDescription("Statistics for Wednesday 25").performClick()
    rule.waitFor(hasText("Wednesday 25 Nov"))
    rule.onNodeWithText("RECALLED", substring = true).assertExists()
    rule.onNodeWithContentDescription("Friday 27 Nov").performClick()
    rule.waitFor(hasText("CARDS COME BACK ON THIS DAY"))
  }
}
