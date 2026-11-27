package app.flashcards.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flashcards.data.FlashRepository
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiException
import app.flashcards.data.ai.AiGate
import app.flashcards.data.ai.AiMessage
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.Assistant
import app.flashcards.data.ai.aiCall
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Deck
import kotlinx.coroutines.launch

/**
 * "Ask AI" about one card. The conversation lives as long as the screen; it isn't saved.
 * State is Compose snapshot state, so the message field updates synchronously while typing.
 */
class ChatViewModel(
  private val repo: FlashRepository,
  private val assistant: Assistant,
  aiGate: AiGate,
  private val cardId: Long,
) : ViewModel(), ChatModel {
  override var deck by mutableStateOf<Deck?>(null)
    private set

  override var card by mutableStateOf<Card?>(null)
    private set

  /** The card or its deck doesn't exist (any more). */
  var missing by mutableStateOf(false)
    private set

  override var messages by mutableStateOf<List<AiMessage>>(emptyList())
    private set

  override var draft by mutableStateOf("")
    private set

  override var busy by mutableStateOf(false)
    private set

  override var failure by mutableStateOf<AiError?>(null)
    private set

  override var ai by mutableStateOf(AiStatus.NoKey)
    private set

  init {
    viewModelScope.launch { aiGate.status.collect { ai = it } }
    viewModelScope.launch {
      val c = repo.card(cardId)
      val d = c?.let { repo.deck(it.deckId) }
      if (c == null || d == null) missing = true
      else {
        card = c
        deck = d
      }
    }
  }

  override fun changeDraft(v: String) {
    draft = v
  }

  /** Sends [text] (the typed message by default) and waits for Claude's reply. */
  override fun send(text: String) {
    val q = text.trim()
    val c = card ?: return
    val d = deck ?: return
    if (q.isEmpty() || busy || ai != AiStatus.Ready) return
    val history = messages + AiMessage(fromUser = true, text = q)
    messages = history
    if (text == draft) draft = ""
    failure = null
    busy = true
    viewModelScope.launch {
      try {
        val reply = aiCall { assistant.chat(c, d, history) }
        messages = history + AiMessage(fromUser = false, text = reply)
      } catch (e: AiException) {
        // Take the question back so it can be sent again.
        messages = history.dropLast(1)
        if (draft.isEmpty()) draft = q
        failure = e.error
      } finally {
        busy = false
      }
    }
  }
}
