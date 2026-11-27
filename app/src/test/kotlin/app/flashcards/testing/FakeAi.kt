package app.flashcards.testing

import app.flashcards.data.ai.AiClient
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiException
import app.flashcards.data.ai.AiRequest
import app.flashcards.data.ai.NetState
import app.flashcards.data.ai.NetworkMonitor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Stand-in for Claude: answers with [reply] (or fails with [error]), and records every request.
 * With [hold] set, calls wait until it's completed, so tests can see the "busy" state.
 */
class FakeAi(var reply: (AiRequest) -> String = { "" }) : AiClient {
  val requests = mutableListOf<AiRequest>()
  var error: AiError? = null
  var hold: CompletableDeferred<Unit>? = null

  override suspend fun send(request: AiRequest): String {
    synchronized(requests) { requests += request }
    hold?.await()
    error?.let { throw AiException(it) }
    return reply(request)
  }

  /** The text of the last request's last message. */
  val lastPrompt: String get() = synchronized(requests) { requests.last().messages.last().text }
}

class FakeNetwork(online: Boolean = true, unmetered: Boolean = true) : NetworkMonitor {
  val state = MutableStateFlow(NetState(online, unmetered))

  override fun state(): Flow<NetState> = state
}
