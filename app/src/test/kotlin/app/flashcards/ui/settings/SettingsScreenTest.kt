package app.flashcards.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiStatus
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Language
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

object SettingsFixtures {
  val deck = Deck(1, "Deutsch ⇄ English", Language("de"), Language("en"), Instant.parse("2026-11-26T08:00:00Z"))

  fun ready(keyHint: String? = null, reverse: Boolean = false) =
    SettingsUiState.Ready(
      deck = deck.copy(studyReverse = reverse),
      keyHint = keyHint,
      offlineOnly = false,
      aiWifiOnly = true,
      languages = listOf(PromptLanguage(Language("de"), 2), PromptLanguage(Language("en"), 0), PromptLanguage(Language("ja"), 0)),
      cards = 248,
      decks = 3,
    )
}

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class SettingsScreenTest {
  @get:Rule val rule = createComposeRule()
  private val calls = mutableListOf<String>()

  private fun show(state: SettingsUiState, mode: ThemeMode = ThemeMode.Light) {
    rule.setContent {
      FlashTheme(mode) {
        SettingsScreen(
          state,
          SettingsActions(
            onBack = { calls += "back" },
            onSaveKey = { calls += "save $it" },
            onRemoveKey = { calls += "remove" },
            onTestKey = { calls += "test" },
            onOfflineOnly = { calls += "offline $it" },
            onAiWifiOnly = { calls += "wifi $it" },
            onAiAutoGenerate = { calls += "auto $it" },
            onAiAutoDraw = { calls += "draw $it" },
            onStudyReverse = { calls += "reverse $it" },
            onPrompts = { calls += "prompts ${it.code}" },
          ),
        )
      }
    }
  }

  @Test
  fun savingAKey() {
    show(SettingsFixtures.ready())
    rule.onNodeWithText("NO KEY · AI OFF").assertIsDisplayed()
    rule.onNodeWithText("SAVE").assertIsNotEnabled()
    rule.onNodeWithContentDescription("API KEY").performTextInput("sk-ant-secret")
    // Hidden while typing, unless asked.
    val field = rule.onNodeWithContentDescription("API KEY")
    field.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("•".repeat(13))))
    rule.onNodeWithContentDescription("Show key").performClick()
    field.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("sk-ant-secret")))
    rule.onNodeWithText("SAVE").performClick()
    assertEquals(listOf("save sk-ant-secret"), calls)
  }

  @Test
  fun theKeyboardsDoneKeySavesToo() {
    show(SettingsFixtures.ready())
    rule.onNodeWithContentDescription("API KEY").performTextInput("sk-ant-secret")
    rule.onNodeWithContentDescription("API KEY").performImeAction()
    assertEquals(listOf("save sk-ant-secret"), calls)
  }

  @Test
  fun aSavedKeyCanBeTestedAndRemoved() {
    show(SettingsFixtures.ready(keyHint = "sk-ant-…a1b2").copy(ai = AiStatus.Ready))
    rule.onNodeWithText("sk-ant-…a1b2").assertIsDisplayed()
    rule.onNodeWithText("KEY SAVED").assertIsDisplayed()
    rule.onNodeWithText("TEST").performClick()
    rule.onNodeWithText("REMOVE").performClick()
    assertEquals(listOf("test", "remove"), calls)
  }

  @Test
  fun testResults() {
    show(SettingsFixtures.ready(keyHint = "sk-ant-…a1b2").copy(ai = AiStatus.Ready, keyTest = KeyTest.Failed(AiError.BadKey)))
    rule.onNodeWithText("KEY TEST FAILED").assertIsDisplayed()
    rule.onNodeWithText("Claude rejected the API key. Check it in Settings.").assertIsDisplayed()
  }

  @Test
  fun offlineKeysCantBeTested() {
    show(SettingsFixtures.ready(keyHint = "sk-ant-…a1b2").copy(ai = AiStatus.OfflineOnly))
    rule.onNodeWithText("TEST").assertIsNotEnabled()
    rule.onNodeWithText("OFFLINE ONLY · AI OFF").assertIsDisplayed()
  }

  @Test
  fun onlyClaudeCanBeChosen() {
    show(SettingsFixtures.ready())
    rule.onNodeWithText("OPENAI").assertIsNotEnabled()
    rule.onNodeWithText("CUSTOM").assertIsNotEnabled()
  }

  @Test
  fun switches() {
    show(SettingsFixtures.ready())
    rule.onNodeWithContentDescription("Examples and details with translations").performScrollTo().assertIsOn().performClick()
    rule.onNodeWithContentDescription("Icon with translations").performScrollTo().assertIsOn().performClick()
    rule.onNodeWithContentDescription("Offline only").performScrollTo().assertIsOff().performClick()
    rule.onNodeWithContentDescription("AI on Wi‑Fi only").assertIsOn().performClick()
    rule.onNodeWithContentDescription("Also study English → Deutsch").performScrollTo().assertIsOff().performClick()
    assertEquals(listOf("auto false", "draw false", "offline true", "wifi false", "reverse true"), calls)
  }

  @Test
  fun promptsPerLanguageAndData() {
    show(SettingsFixtures.ready())
    rule.onNodeWithText("5 PROMPTS · 2 CUSTOM", useUnmergedTree = true).performScrollTo()
    rule.onNodeWithText("日本語", useUnmergedTree = true).performScrollTo().performClick()
    rule.onNodeWithText("Deutsch", useUnmergedTree = true).performClick()
    assertEquals(listOf("prompts ja", "prompts de"), calls)
    rule.onNodeWithText("248 cards in 3 decks.", substring = true).performScrollTo().assertIsDisplayed()
  }

  @Test
  fun withoutADeckThereAreNoDeckOptions() {
    show(SettingsFixtures.ready().copy(deck = null, languages = emptyList()))
    rule.onNodeWithText("THIS DECK", substring = true).assertDoesNotExist()
    rule.onNodeWithText("Create a deck to edit its languages’ prompts.").performScrollTo().assertIsDisplayed()
  }
}

/** Settings at 390×844: top (AI), scrolled to the bottom, and dark. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class SettingsScreenshotTest {
  @get:Rule val rule = createComposeRule()

  private fun shot(name: String, mode: ThemeMode = ThemeMode.Light, content: @Composable () -> Unit) {
    rule.setContent { FlashTheme(mode) { content() } }
    rule.onRoot().captureRoboImage("screenshots/$name.png")
  }

  @Test fun noKey() = shot("settings_no_key") { SettingsScreen(SettingsFixtures.ready(), SettingsActions()) }

  @Test fun withKey() = shot("settings_key", ThemeMode.Dark) {
    SettingsScreen(SettingsFixtures.ready(keyHint = "sk-ant-…a1b2", reverse = true).copy(ai = AiStatus.Ready, keyTest = KeyTest.Works), SettingsActions())
  }

  @Test
  fun bottom() {
    rule.setContent { FlashTheme(ThemeMode.Light) { SettingsScreen(SettingsFixtures.ready(reverse = true), SettingsActions()) } }
    rule.onNodeWithText("DATA").performScrollTo()
    rule.onRoot().captureRoboImage("screenshots/settings_bottom.png")
  }
}
