package app.flashcards.ui.prompts

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptDefaults
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.testing.testContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PromptsViewModelTest {
  @get:Rule val tmp = TemporaryFolder()
  private lateinit var app: AppContainer
  private val de = Language("de")
  private val en = Language("en")

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    app = testContainer(tmp.root)
  }

  @After
  fun tearDown() {
    app.db.close()
    Dispatchers.resetMain()
  }

  private suspend fun until(cond: suspend () -> Boolean) =
    withContext(Dispatchers.Default) { withTimeout(5_000) { while (!cond()) delay(5) } }

  private suspend fun saved(kind: PromptKind = PromptKind.Translate, language: Language = de) =
    app.prefs.prompt(language, kind).first()

  @Test
  fun opensWithTheDefaultAndTheDecksLanguages() = runTest {
    app.repository.createDeck(de, en)
    val vm = PromptsViewModel(app.repository, app.prefs, de)
    until { vm.loaded && vm.languages.size == 2 }
    assertEquals(listOf(de, en), vm.languages)
    assertEquals(PromptDefaults.text(de, PromptKind.Translate), vm.text.text)
    assertFalse(vm.custom)
  }

  @Test
  fun editsAreSavedAtOnceAndResetRestoresTheDefault() = runTest {
    val vm = PromptsViewModel(app.repository, app.prefs, de, PromptKind.Details)
    until { vm.loaded }
    vm.edit(TextFieldValue("Short notes for {{word}}"))
    assertTrue(vm.custom)
    until { saved(PromptKind.Details).text == "Short notes for {{word}}" }

    vm.reset()
    assertFalse(vm.custom)
    until { app.prefs.customPromptCounts.first().isEmpty() }
  }

  @Test
  fun variablesGoWhereTheCursorIs() = runTest {
    val vm = PromptsViewModel(app.repository, app.prefs, de)
    until { vm.loaded }
    vm.edit(TextFieldValue("Translate  now", TextRange(10)))
    vm.insert("word")
    assertEquals("Translate {{word}} now", vm.text.text)
    assertEquals(TextRange(18), vm.text.selection)
    // A selection is replaced.
    vm.edit(vm.text.copy(selection = TextRange(19, 22)))
    vm.insert("source_language")
    assertEquals("Translate {{word}} {{source_language}}", vm.text.text)
  }

  @Test
  fun switchingLanguageOrKindLoadsThatPrompt() = runTest {
    app.prefs.setPrompt(en, PromptKind.Examples, "English examples")
    val vm = PromptsViewModel(app.repository, app.prefs, de)
    until { vm.loaded }
    vm.selectKind(PromptKind.Examples)
    until { vm.loaded }
    assertEquals(PromptDefaults.text(de, PromptKind.Examples), vm.text.text)
    vm.selectLanguage(en)
    until { vm.loaded }
    assertEquals("English examples", vm.text.text)
    assertTrue(vm.custom)
    // The language opened stays first even when no deck uses it.
    assertEquals(de, vm.languages.first())
  }
}
