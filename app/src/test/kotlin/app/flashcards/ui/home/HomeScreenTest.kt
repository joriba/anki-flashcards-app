package app.flashcards.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.stats.DueCounts
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

  private val calls = mutableListOf<String>()
  private val actions =
    HomeActions(
      onSelectDeck = { calls += "select $it" },
      onNewDeck = { calls += "newDeck" },
      onStudy = { calls += "study $it" },
      onBrowse = { calls += "browse $it" },
      onDay = { id, day -> calls += "day $id $day" },
      onNewCard = { calls += "newCard $it" },
      onSettings = { calls += "settings" },
    )

  private fun show(state: HomeUiState) = rule.setContent { FlashTheme(ThemeMode.Light) { HomeScreen(state, actions) } }

  @Test
  fun showsTheSelectedDecksNumbers() {
    show(HomeFixtures.ready())
    rule.onNodeWithText("Deutsch ⇄ English").assertIsDisplayed()
    rule.onNodeWithText("DE·EN").assertIsDisplayed()
    rule.onNode(hasText("5") and hasText("DUE TODAY")).assertIsDisplayed()
    rule.onNode(hasText("12") and hasText("DAY STREAK")).assertIsDisplayed()
    rule.onNode(hasText("NEW") and hasText(" 1")).assertIsDisplayed()
    rule.onNode(hasText("LEARN") and hasText(" 2")).assertIsDisplayed()
    rule.onNode(hasText("REVIEW") and hasText(" 2")).assertIsDisplayed()
    rule.onNodeWithText("AI ON").assertIsDisplayed()
  }

  @Test
  fun startStudyingWhenCardsAreDue() {
    show(HomeFixtures.ready())
    rule.onNode(hasText("Start studying") and hasText("5 CARDS DUE · NO DAILY LIMIT")).performClick()
    assertEquals(listOf("study 1"), calls)
  }

  @Test
  fun keepStudyingWhenNothingIsDue() {
    show(HomeFixtures.ready(selected = HomeFixtures.japanese))
    rule.onNode(hasText("Keep studying") and hasText("NOTHING DUE · STUDY AHEAD")).performClick()
    assertEquals(listOf("study 3"), calls)
  }

  @Test
  fun singularDueNote() {
    show(HomeFixtures.ready(selected = HomeFixtures.overview(9, "X", "fr", 1, DueCounts(new = 1))))
    rule.onNodeWithText("1 CARD DUE · NO DAILY LIMIT").assertIsDisplayed()
  }

  @Test
  fun anEmptyDeckOffersToAddACard() {
    show(HomeFixtures.ready(selected = HomeFixtures.overview(7, "Français ⇄ English", "fr", 0, DueCounts())))
    rule.onNode(hasText("Add a card") and hasText("THIS DECK IS EMPTY")).performClick()
    assertEquals(listOf("newCard 7"), calls)
  }

  @Test
  fun browseDaysAndFloatingButtons() {
    show(HomeFixtures.ready())
    rule.onNodeWithText("BROWSE CARDS · 128").performClick()
    rule.onNodeWithContentDescription("Statistics for Tuesday 24").performClick()
    rule.onNodeWithContentDescription("New card").performClick()
    rule.onNodeWithContentDescription("Settings").performClick()
    assertEquals(listOf("browse 1", "day 1 ${LocalDate.of(2026, 11, 24)}", "newCard 1", "settings"), calls)
  }

  @Test
  fun deckMenuSwitchesDecks() {
    show(HomeFixtures.ready())
    rule.onNodeWithContentDescription("Switch deck: Deutsch ⇄ English").performClick()
    rule.onNode(hasText("Deutsch ⇄ English") and hasText("5 due · 128 cards")).assertIsSelected()
    rule.onNode(hasText("日本語 ⇄ English") and hasText("0 due · 86 cards")).assertIsDisplayed()
    rule.onNode(hasText("Español ⇄ English") and hasText("12 due · 340 cards")).performClick()
    assertEquals(listOf("select 2"), calls)
    rule.onNodeWithText("12 due · 340 cards").assertDoesNotExist() // menu closed
  }

  @Test
  fun deckMenuCreatesDecksAndClosesOnBack() {
    show(HomeFixtures.ready())
    rule.onNodeWithContentDescription("Switch deck: Deutsch ⇄ English").performClick()
    rule.onNodeWithText("NEW DECK").assertIsDisplayed()
    rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
    rule.onNodeWithText("NEW DECK").assertDoesNotExist()

    rule.onNodeWithContentDescription("Switch deck: Deutsch ⇄ English").performClick()
    rule.onNodeWithText("NEW DECK").performClick()
    assertEquals(listOf("newDeck"), calls)
  }

  @Test
  fun followsStateChanges() {
    var state by mutableStateOf<HomeUiState>(HomeUiState.Loading)
    rule.setContent { FlashTheme(ThemeMode.Light) { HomeScreen(state, actions) } }
    state = HomeUiState.NoDecks
    rule.onNodeWithText("No decks yet").assertIsDisplayed()
    state = HomeFixtures.ready(aiOn = false)
    rule.onNodeWithText("AI OFF").assertIsDisplayed()
  }

  @Test
  fun withoutDecksItPromptsToCreateOne() {
    show(HomeUiState.NoDecks)
    rule.onNodeWithText("No decks yet").assertIsDisplayed()
    rule.onNodeWithContentDescription("New card").assertDoesNotExist()
    rule.onNodeWithText("CREATE DECK").performClick()
    assertEquals(listOf("newDeck"), calls)
  }

  @Test
  fun weekLabelsUseNarrowWeekdayAndDate() {
    assertEquals("T 26", weekLabel(LocalDate.of(2026, 11, 26), java.util.Locale.ENGLISH))
    assertEquals("D 26", weekLabel(LocalDate.of(2026, 11, 26), java.util.Locale.GERMAN))
  }
}
