package app.flashcards.ui.prompts

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptDefaults
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.testing.testContainer
import org.junit.Assert.assertNull
import app.flashcards.domain.model.CardContent
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.AiError
import app.flashcards.data.InMemoryApiKeyStore
import app.flashcards.testing.FakeAi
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
  private val ai = FakeAi()
  private val de = Language("de")
  private val en = Language("en")

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    app = testContainer(tmp.root, ai = ai, keys = InMemoryApiKeyStore("sk-ant-test"))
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

  @Test
  fun testsRunTheTextBeingEditedOnASampleFromTheCards() = runTest {
    val deck = app.repository.createDeck(de, en)
    app.repository.addCard(deck.id, CardContent("der Schmetterling", "butterfly"))
    ai.reply = { """{"translation":"der Schmetterling","alternatives":[],"note":"","pronunciation":""}""" }
    val vm = PromptsViewModel(app.repository, app.prefs, de, assistant = app.assistant, aiGate = app.aiGate)
    until { vm.loaded && vm.ai == AiStatus.Ready }
    // Translate turns the other side into this language.
    assertEquals("butterfly", vm.sample)
    vm.edit(TextFieldValue("Translate {{word}} please"))
    vm.test()
    until { !vm.testing && vm.preview != null }
    assertEquals("der Schmetterling", vm.preview!!.head)
    assertEquals("Translate butterfly please", ai.lastPrompt)

    vm.selectKind(PromptKind.Details)
    until { vm.loaded }
    assertNull(vm.preview) // results belong to the prompt they were made with
    assertEquals("der Schmetterling", vm.sample)

    ai.error = AiError.Refused
    vm.changeSample("die Raupe")
    vm.test()
    until { vm.testFailure != null }
    assertEquals(AiError.Refused, vm.testFailure)
    assertTrue(ai.lastPrompt.contains("\"die Raupe\""))
  }
}
