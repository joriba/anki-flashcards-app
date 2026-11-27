package app.flashcards.ui.deck

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.browse.CardFilter
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeckScreenTest {
  @get:Rule val rule = createComposeRule()
  private val calls = mutableListOf<String>()
  private val actions =
    DeckActions(
      onBack = { calls += "back" },
      onQuery = { calls += "q=$it" },
      onFilter = { calls += "filter $it" },
      onEdit = { calls += "edit $it" },
      onNewCard = { calls += "newCard" },
      onSettings = { calls += "settings" },
    )

  private fun show(state: DeckUiState) = rule.setContent { FlashTheme(ThemeMode.Light) { DeckScreen(state, actions) } }

  @Test
  fun showsTheCardsWithTheirScheduleAtAGlance() {
    show(DeckFixtures.ready())
    rule.onNodeWithText("Deutsch ⇄ English").assertIsDisplayed()
    rule.onNodeWithText("14 OF 14 CARDS").assertIsDisplayed()
    rule.onNode(hasText("der Schmetterling") and hasText("butterfly") and hasText("Today") and hasText("LEARNING")).assertIsDisplayed()
    rule.onNode(hasText("die Heimat") and hasText("New") and hasText("NEW")).assertIsDisplayed()
    rule.onNode(hasText("vergessen") and hasText("8 d") and hasText("REVIEW")).assertIsDisplayed()
  }

  @Test
  fun typingSearches() {
    show(DeckFixtures.ready())
    rule.onNodeWithContentDescription("Search cards").performTextInput("apf")
    assertEquals(listOf("q=apf"), calls)
  }

  @Test
  fun filterTabs() {
    show(DeckFixtures.ready(filter = CardFilter.Due))
    rule.onNodeWithText("DUE").assertIsSelected()
    rule.onNodeWithText("MATURE").performClick()
    assertEquals(listOf("filter Mature"), calls)
  }

  @Test
  fun editAndBottomButtons() {
    show(DeckFixtures.ready())
    rule.onNodeWithContentDescription("Edit der Schmetterling").performClick()
    rule.onNodeWithContentDescription("New card").performClick()
    rule.onNodeWithContentDescription("Settings").performClick()
    rule.onNodeWithContentDescription("Back").performClick()
    assertEquals(listOf("edit 1", "newCard", "settings", "back"), calls)
  }

  @Test
  fun noMatches() {
    show(DeckFixtures.ready(query = "zebra ", rows = emptyList()))
    rule.onNodeWithText("No cards match “zebra”.").assertIsDisplayed()
    rule.onNodeWithText("0 OF 14 CARDS").assertIsDisplayed()
  }
}
