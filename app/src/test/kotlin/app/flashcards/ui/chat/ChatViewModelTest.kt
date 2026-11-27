package app.flashcards.ui.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.AppContainer
import app.flashcards.data.InMemoryApiKeyStore
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiMessage
import app.flashcards.data.ai.AiStatus
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.Language
import app.flashcards.testing.FakeAi
import app.flashcards.testing.testContainer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ChatViewModelTest {
  @get:Rule val tmp = TemporaryFolder()
  private lateinit var app: AppContainer
  private val ai = FakeAi()
  private val keys = InMemoryApiKeyStore("sk-ant-test")

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    app = testContainer(tmp.root, ai = ai, keys = keys)
  }

  @After
  fun tearDown() {
    app.db.close()
    Dispatchers.resetMain()
  }

  private suspend fun until(what: () -> Boolean) =
    withContext(Dispatchers.Default) { withTimeout(5_000) { while (!what()) delay(5) } }

  private suspend fun chat(): ChatViewModel {
    val deck = app.repository.createDeck(Language("de"), Language("en"))
    val card = app.repository.addCard(deck.id, CardContent("der Schmetterling", "butterfly", notes = "noun · masc.", details = "Origin: …"))
    return ChatViewModel(app.repository, app.assistant, app.aiGate, card.id).also { vm -> until { vm.card != null && vm.ai == AiStatus.Ready } }
  }

  @Test
  fun aConversationKeepsItsHistoryAndTheCardIsTheContext() = runTest {
    var n = 0
    ai.reply = { "Reply ${++n}" }
    val vm = chat()
    vm.changeDraft("Why is it masculine?")
    vm.send()
    until { !vm.busy }
    assertEquals("", vm.draft)
    vm.send("Quiz me")
    until { !vm.busy }
    assertEquals(
      listOf(AiMessage(true, "Why is it masculine?"), AiMessage(false, "Reply 1"), AiMessage(true, "Quiz me"), AiMessage(false, "Reply 2")),
      vm.messages,
    )
    // The whole conversation goes with each request; the card is in the system prompt.
    val last = ai.requests.last()
    assertEquals(3, last.messages.size)
    val system = last.system!!
    assertTrue(system.contains("German tutor"))
    assertTrue(system.contains("Front: der Schmetterling"))
    assertTrue(system.contains("Back: butterfly"))
    assertTrue(system.contains("noun · masc.") && system.contains("Origin: …"))
  }

  @Test
  fun aFailedQuestionComesBackToTheField() = runTest {
    ai.error = AiError.RateLimited
    val vm = chat()
    vm.changeDraft("Why?")
    vm.send()
    until { !vm.busy }
    assertEquals(emptyList<AiMessage>(), vm.messages)
    assertEquals("Why?", vm.draft)
    assertEquals(AiError.RateLimited, vm.failure)

    ai.error = null
    ai.reply = { "Because." }
    vm.send()
    until { !vm.busy }
    assertNull(vm.failure)
    assertEquals(2, vm.messages.size)
  }

  @Test
  fun oneQuestionAtATime() = runTest {
    ai.reply = { "Hi" }
    ai.hold = CompletableDeferred()
    val vm = chat()
    vm.send("One")
    assertTrue(vm.busy)
    vm.send("Two")
    ai.hold!!.complete(Unit)
    until { !vm.busy }
    assertEquals(1, ai.requests.size)
  }

  @Test
  fun nothingIsSentWhileAiIsOff() = runTest {
    val vm = chat()
    keys.set(null)
    until { vm.ai == AiStatus.NoKey }
    vm.send("Hello")
    assertFalse(vm.busy)
    assertEquals(0, ai.requests.size)
  }

  @Test
  fun aMissingCardIsReported() = runTest {
    val vm = ChatViewModel(app.repository, app.assistant, app.aiGate, 999)
    until { vm.missing }
  }
}
