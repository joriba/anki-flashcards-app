package app.flashcards.ui.prompts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.PromptPreview
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptDefaults
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Stand-in for [PromptsViewModel] without storage. */
class FakePrompts(kind: PromptKind = PromptKind.Translate, text: String? = null) : PromptsModel {
  override val languages = listOf(Language("de"), Language("en"), Language("ja"))
  override var language by mutableStateOf(languages[0])
  override var kind by mutableStateOf(kind)
  override var text by mutableStateOf(TextFieldValue(text ?: PromptDefaults.text(languages[0], kind)))
  override val loaded = true
  override val custom: Boolean get() = text.text != PromptDefaults.text(language, kind)
  val inserted = mutableListOf<String>()
  override var ai by mutableStateOf(AiStatus.NoKey)
  override var sample by mutableStateOf("butterfly")
  override var testing by mutableStateOf(false)
  override var preview by mutableStateOf<PromptPreview?>(null)
  override var testFailure by mutableStateOf<AiError?>(null)
  var tests = 0

  override fun changeSample(v: String) {
    sample = v
  }

  override fun test() {
    tests++
  }

  override fun selectLanguage(l: Language) {
    language = l
    text = TextFieldValue(PromptDefaults.text(l, kind))
  }

  override fun selectKind(k: PromptKind) {
    kind = k
    text = TextFieldValue(PromptDefaults.text(language, k))
  }

  override fun edit(v: TextFieldValue) {
    text = v
  }

  override fun insert(variable: String) {
    inserted += variable
  }

  override fun reset() {
    text = TextFieldValue(PromptDefaults.text(language, kind))
  }
}

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class PromptsScreenTest {
  @get:Rule val rule = createComposeRule()

  private fun show(model: PromptsModel) = rule.setContent { FlashTheme(ThemeMode.Light) { PromptsScreen(model, onBack = {}) } }

  @Test
  fun showsTheDefaultForTheLanguage() {
    show(FakePrompts())
    rule.onNodeWithText("DEUTSCH").assertIsSelected()
    rule.onNodeWithText("Translate").assertIsSelected()
    rule.onNodeWithText("TRANSLATE INTO DEUTSCH").assertIsDisplayed()
    rule.onNodeWithText("DEFAULT").assertIsDisplayed()
    rule.onNodeWithText("REPLY MUST STAY JSON").assertIsDisplayed()
    rule.onNodeWithText("RESET TO DEFAULT").performScrollTo().assertIsNotEnabled()
    rule.onNodeWithText("TEST PROMPT").assertIsNotEnabled()
  }

  @Test
  fun aChangedPromptIsMarkedAndCanBeReset() {
    val m = FakePrompts()
    show(m)
    m.edit(TextFieldValue("Mine", TextRange(4)))
    rule.onNodeWithText("CUSTOMISED").assertIsDisplayed()
    rule.onNodeWithText("4 CHARS").assertIsDisplayed()
    rule.onNodeWithText("RESET TO DEFAULT").performScrollTo().assertIsEnabled().performClick()
    rule.onNodeWithText("DEFAULT").assertIsDisplayed()
  }

  @Test
  fun kindsAndLanguagesSwitchAndOfferTheirVariables() {
    val m = FakePrompts()
    show(m)
    rule.onNodeWithText("Chat").performClick()
    rule.onNodeWithText("CHAT TUTOR FOR DEUTSCH").assertIsDisplayed()
    rule.onNodeWithText("REPLY MUST STAY JSON").assertDoesNotExist()
    rule.onNodeWithContentDescription("Insert {{details}}").performScrollTo().performClick()
    assertEquals(listOf("details"), m.inserted)
    rule.onNodeWithText("日本語").performClick()
    assertEquals(Language("ja"), m.language)
  }

  @Test
  fun testingNeedsAi() {
    val m = FakePrompts()
    show(m)
    rule.onNodeWithText("TEST PROMPT").performScrollTo().assertIsNotEnabled()
    rule.onNodeWithText("OFF", substring = true).performScrollTo().assertIsDisplayed()
    m.ai = AiStatus.Ready
    rule.onNodeWithText("Run a test to preview the AI’s reply before saving.").performScrollTo().assertIsDisplayed()
    rule.onNodeWithText("TEST PROMPT").assertIsEnabled().performClick()
    assertEquals(1, m.tests)
  }

  @Test
  fun showsTheResultOrWhyItFailed() {
    val m = FakePrompts().apply { ai = AiStatus.Ready; preview = PromptPreview("der Schmetterling", "Alternatives: der Falter") }
    show(m)
    rule.onNodeWithText("RESULT").performScrollTo().assertIsDisplayed()
    rule.onNodeWithText("der Schmetterling").performScrollTo().assertIsDisplayed()
    m.testFailure = AiError.BadReply
    rule.onNodeWithText("Claude’s reply couldn’t be used. Try again, or check the prompt.").performScrollTo().assertIsDisplayed()
  }
}

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class PromptsScreenshotTest {
  @get:Rule val rule = createComposeRule()

  private fun shot(name: String, mode: ThemeMode = ThemeMode.Light, content: @Composable () -> Unit) {
    rule.setContent { FlashTheme(mode) { content() } }
    rule.onRoot().captureRoboImage("screenshots/$name.png")
  }

  @Test fun translate() = shot("prompts_translate") { PromptsScreen(FakePrompts(), onBack = {}) }

  @Test
  fun tested() {
    rule.setContent {
      FlashTheme(ThemeMode.Light) {
        PromptsScreen(
          FakePrompts().apply { ai = AiStatus.Ready; preview = PromptPreview("der Schmetterling", "Alternatives: der Falter, der Sommervogel · Note: noun, masculine") },
          onBack = {},
        )
      }
    }
    rule.onNodeWithText("RESULT").performScrollTo()
    rule.onRoot().captureRoboImage("screenshots/prompts_tested.png")
  }

  @Test fun customDark() = shot("prompts_custom_dark", ThemeMode.Dark) { PromptsScreen(FakePrompts(PromptKind.Details, "Short note on {{word}} for a {{level}} learner."), onBack = {}) }
}
