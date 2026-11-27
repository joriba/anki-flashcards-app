package app.flashcards.ui.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.testing.FakeAi
import app.flashcards.testing.testContainer
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SettingsViewModelTest {
  @get:Rule val tmp = TemporaryFolder()
  private lateinit var app: AppContainer
  private val ai = FakeAi { "OK" }
  private val de = Language("de")
  private val en = Language("en")
  private val ja = Language("ja")

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    app = testContainer(tmp.root, ai = ai)
  }

  @After
  fun tearDown() {
    app.db.close()
    Dispatchers.resetMain()
  }

  private fun vm(deckId: Long? = null) = SettingsViewModel(app.repository, app.prefs, app.apiKeys, deckId, app.assistant, app.aiGate)

  private suspend fun SettingsViewModel.ready(ok: (SettingsUiState.Ready) -> Boolean = { true }) =
    withContext(Dispatchers.Default) { withTimeout(5_000) { state.first { it is SettingsUiState.Ready && ok(it) } as SettingsUiState.Ready } }

  @Test
  fun countsAndLanguagesOfAllDecks() = runTest {
    val a = app.repository.createDeck(de, en)
    val b = app.repository.createDeck(ja, en)
    app.repository.addCard(a.id, CardContent("der Apfel", "apple"))
    app.repository.addCard(b.id, CardContent("猫", "cat"))
    app.repository.addCard(b.id, CardContent("犬", "dog"))
    app.prefs.setPrompt(ja, PromptKind.Chat, "Mine")

    val s = vm().ready { it.cards == 3 }
    assertEquals(2, s.decks)
    assertNull(s.deck)
    assertEquals(listOf(PromptLanguage(de, 0), PromptLanguage(en, 0), PromptLanguage(ja, 1)), s.languages)
  }

  @Test
  fun theKeyIsShownShortenedAndCanBeRemoved() = runTest {
    val vm = vm()
    assertNull(vm.ready().keyHint)
    vm.saveKey("  sk-ant-api03-abcdefghijklmnop-a1b2  ")
    assertEquals("sk-ant-…a1b2", vm.ready { it.keyHint != null }.keyHint)
    assertEquals("sk-ant-api03-abcdefghijklmnop-a1b2", app.apiKeys.get())
    vm.removeKey()
    vm.ready { it.keyHint == null }
    assertNull(app.apiKeys.get())
  }

  @Test
  fun shortKeysAreFullyHidden() {
    assertEquals("••••", SettingsViewModel.hint("abcd"))
  }

  @Test
  fun switchesAndTheDecksReverseOption() = runTest {
    val deck = app.repository.createDeck(de, en)
    val vm = vm(deck.id)
    assertEquals(deck.id, vm.ready().deck?.id)
    vm.setOfflineOnly(true)
    vm.setAiWifiOnly(true)
    vm.setStudyReverse(true)
    assertTrue(vm.ready().aiAutoGenerate)
    vm.setAiAutoGenerate(false)
    vm.setAiAutoDraw(false)
    val s = vm.ready { it.offlineOnly && it.aiWifiOnly && !it.aiAutoGenerate && !it.aiAutoDraw && it.deck?.studyReverse == true }
    assertTrue(s.deck!!.studyReverse)
    assertTrue(app.repository.deck(deck.id)!!.studyReverse)
  }

  @Test
  fun testingTheKey() = runTest {
    val vm = vm()
    vm.saveKey("sk-ant-api03-abcdefghijklmnop-a1b2")
    vm.ready { it.ai == AiStatus.Ready }
    vm.testKey()
    assertEquals(KeyTest.Works, vm.ready { it.keyTest == KeyTest.Works }.keyTest)
    assertEquals(1, ai.requests.size)

    ai.error = AiError.BadKey
    vm.testKey()
    assertEquals(KeyTest.Failed(AiError.BadKey), vm.ready { it.keyTest is KeyTest.Failed }.keyTest)
    // A new key starts untested.
    vm.saveKey("sk-ant-api03-zzzzzzzzzzzzzzzz-c3d4")
    vm.ready { it.keyTest == KeyTest.Idle }
  }
}
