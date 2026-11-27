package app.flashcards.ui.details

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class DetailsScreenTest {
  @get:Rule val rule = createComposeRule()
  private val calls = mutableListOf<String>()
  private val actions = DetailsActions(onBack = { calls += "back" }, onEdit = { calls += "edit $it" })

  private fun show(state: DetailsUiState) = rule.setContent { FlashTheme(ThemeMode.Light) { DetailsScreen(state, actions) } }

  @Test
  fun showsTheWordAndItsSections() {
    show(DetailsFixtures.ready())
    rule.onNodeWithText("der").assertIsDisplayed()
    rule.onNodeWithText("Schmetterling").assertIsDisplayed()
    rule.onNodeWithText("/ˈʃmɛtɐlɪŋ/ · butterfly").assertIsDisplayed()
    rule.onNodeWithText("WRITTEN BY AI · EDITED BY YOU").assertIsDisplayed()
    for (label in listOf("ORIGIN", "FORMS", "USAGE", "MEMORY HOOK")) rule.onNodeWithText(label).performScrollTo()
    rule.onNodeWithText("Picture colour being scattered over a meadow: SCHMETTER-ling.").performScrollTo().assertIsDisplayed()
    rule.onNodeWithText("REGENERATE").assertIsNotEnabled()
    rule.onNodeWithText("ASK AI →").assertIsNotEnabled()
  }

  @Test
  fun sayWhoWroteThem() {
    show(DetailsFixtures.ready(DetailsOrigin.User))
    rule.onNodeWithText("WRITTEN BY YOU").assertIsDisplayed()
  }

  @Test
  fun noDetailsYet() {
    show(DetailsFixtures.ready(DetailsOrigin.None, details = ""))
    rule.onNodeWithText("No details yet. Add origin, forms, usage or a memory hook when you edit the card.").assertIsDisplayed()
  }

  @Test
  fun backAndEdit() {
    show(DetailsFixtures.ready())
    rule.onNodeWithText("✎ EDIT").performClick()
    rule.onNodeWithContentDescription("Back to card").performClick()
    assertEquals(listOf("edit 1", "back"), calls)
  }
}
