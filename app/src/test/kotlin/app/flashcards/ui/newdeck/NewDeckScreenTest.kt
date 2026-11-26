package app.flashcards.ui.newdeck

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.model.Language
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NewDeckScreenTest {
  @get:Rule val rule = createComposeRule()

  private val created = mutableListOf<Triple<Language, Language, String>>()
  private var backs = 0

  @Before
  fun setUp() {
    rule.setContent {
      FlashTheme(ThemeMode.Light) {
        NewDeckScreen(onBack = { backs++ }, onCreate = { f, b, n -> created += Triple(f, b, n) }, ownLanguage = Language("en"))
      }
    }
  }

  // Each language appears twice: [0] in "I'm learning", [1] in "My language".
  private fun learning(name: String) = rule.onAllNodesWithText(name)[0]

  private fun mine(name: String) = rule.onAllNodesWithText(name)[1]

  private val create get() = rule.onNodeWithText("CREATE DECK")

  @Test
  fun needsALanguageToLearnFirst() {
    mine("English").assertIsSelected()
    create.assertIsNotEnabled()
  }

  @Test
  fun choosingALanguageNamesTheDeckAndCreatesIt() {
    learning("Deutsch").performClick().assertIsSelected()
    rule.onNodeWithContentDescription("NAME").performScrollTo().assertTextEquals("Deutsch ⇄ English")
    create.assertIsEnabled().performClick()
    assertEquals(listOf(Triple(Language("de"), Language("en"), "Deutsch ⇄ English")), created)
  }

  @Test
  fun sameLanguageTwiceIsNotAllowed() {
    learning("English").performClick()
    rule.onNodeWithText("Pick two different languages.").performScrollTo()
    create.assertIsNotEnabled()
    mine("Deutsch").performScrollTo().performClick()
    rule.onNodeWithText("Pick two different languages.").assertDoesNotExist()
    create.assertIsEnabled()
  }

  @Test
  fun aTypedNameIsKeptWhenLanguagesChange() {
    learning("Español").performClick()
    rule.onNodeWithContentDescription("NAME").performScrollTo().performTextReplacement("  Reise  ")
    learning("Italiano").performScrollTo().performClick()
    rule.onNodeWithContentDescription("NAME").performScrollTo().assertTextEquals("  Reise  ")
    create.performClick()
    assertEquals("Reise", created.single().third)
    assertEquals(Language("it"), created.single().first)
  }

  @Test
  fun backLeavesWithoutCreating() {
    rule.onNodeWithContentDescription("Back").performClick()
    assertEquals(1, backs)
    assertEquals(emptyList<Any>(), created)
  }

  @Test
  fun ownLanguageDefaultsToTheDeviceLanguageWhenOffered() {
    assertEquals(Language("de"), defaultOwnLanguage(Locale.GERMANY))
    assertEquals(Language("en"), defaultOwnLanguage(Locale.forLanguageTag("fi-FI")))
  }
}
