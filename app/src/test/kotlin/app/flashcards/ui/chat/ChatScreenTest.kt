package app.flashcards.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiMessage
import app.flashcards.data.ai.AiStatus
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Deck
import app.flashcards.ui.review.ReviewFixtures
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

class FakeChat(messages: List<AiMessage> = emptyList(), ai: AiStatus = AiStatus.Ready) : ChatModel {
  override val deck: Deck = ReviewFixtures.deck
  override val card: Card = ReviewFixtures.card(0)
  override var messages by mutableStateOf(messages)
  override var draft by mutableStateOf("")
  override var busy by mutableStateOf(false)
  override var failure by mutableStateOf<AiError?>(null)
  override var ai by mutableStateOf(ai)
  val sent = mutableListOf<String>()

  override fun changeDraft(v: String) {
    draft = v
  }

  override fun send(text: String) {
    sent += text
  }
}

object ChatFixtures {
  /** The design's conversation. */
  val talk =
    listOf(
      AiMessage(true, "Why is it masculine?"),
      AiMessage(false, "Most German nouns ending in -ling are masculine: der Frühling, der Liebling, der Schmetterling. Learn the suffix and you get the article for free."),
    )
}

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ChatScreenTest {
  @get:Rule val rule = createComposeRule()
  private val opened = mutableListOf<Long>()

  private fun show(model: FakeChat) = model.also { m -> rule.setContent { FlashTheme(ThemeMode.Light) { ChatScreen(m, onBack = {}, onCard = { opened += it }) } } }

  @Test
  fun showsTheCardAndTheConversation() {
    show(FakeChat(ChatFixtures.talk))
    rule.onNodeWithText("der Schmetterling").assertIsDisplayed()
    rule.onNodeWithText("butterfly · chat sees this card and its details").assertIsDisplayed()
    rule.onNodeWithText("Why is it masculine?").assertIsDisplayed()
    rule.onNodeWithText("CARD").performClick()
    assertEquals(listOf(ReviewFixtures.card(0).id), opened)
  }

  @Test
  fun typingAndQuickQuestionsSend() {
    val m = show(FakeChat())
    rule.onNodeWithContentDescription("Send").assertIsNotEnabled() // nothing typed
    rule.onNodeWithContentDescription("Message").performTextInput("How do I say it?")
    rule.onNodeWithContentDescription("Send").assertIsEnabled().performClick()
    rule.onNodeWithText("Quiz me").performClick()
    assertEquals(listOf("How do I say it?", "Quiz me"), m.sent)
  }

  @Test
  fun waitingForClaude() {
    val m = show(FakeChat(ChatFixtures.talk.take(1)))
    m.busy = true
    rule.onNodeWithText("CLAUDE IS WRITING…").assertIsDisplayed()
    rule.onNodeWithText("Quiz me").assertIsNotEnabled()
  }

  @Test
  fun failuresAndAiOffAreExplained() {
    val m = show(FakeChat(ai = AiStatus.NoConnection))
    rule.onNodeWithText("Give me a mnemonic").assertIsNotEnabled()
    rule.onNodeWithText("NO CONNECTION · AI OFF").assertIsDisplayed()
    m.ai = AiStatus.Ready
    m.failure = AiError.RateLimited
    rule.onNodeWithText("Give me a mnemonic").assertIsEnabled()
  }
}

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ChatScreenshotTest {
  @get:Rule val rule = createComposeRule()

  private fun shot(name: String, mode: ThemeMode = ThemeMode.Light, content: @Composable () -> Unit) {
    rule.setContent { FlashTheme(mode) { content() } }
    rule.onRoot().captureRoboImage("screenshots/$name.png")
  }

  @Test fun chat() = shot("chat") { ChatScreen(FakeChat(ChatFixtures.talk), {}, {}) }

  @Test fun chatDark() = shot("chat_dark", ThemeMode.Dark) { ChatScreen(FakeChat(ChatFixtures.talk.take(1)).apply { busy = true }, {}, {}) }

  @Test fun chatEmpty() = shot("chat_empty") { ChatScreen(FakeChat(), {}, {}) }
}
