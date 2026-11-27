package app.flashcards.data.ai

/** One turn of a conversation with the AI. */
data class AiMessage(val fromUser: Boolean, val text: String)

/**
 * A request to the AI. With [jsonSchema] (a JSON Schema object as nested maps/lists) the reply
 * is guaranteed to be JSON matching it, however the user edited the prompt.
 */
data class AiRequest(
  val messages: List<AiMessage>,
  val system: String? = null,
  val maxTokens: Long = 16_000,
  val jsonSchema: Map<String, Any>? = null,
  val effort: AiEffort = AiEffort.Low,
) {
  constructor(prompt: String, jsonSchema: Map<String, Any>? = null) : this(listOf(AiMessage(true, prompt)), jsonSchema = jsonSchema)
}

/**
 * How hard the model thinks. Short, well-defined jobs (translate, examples, details) run [Low];
 * drawing icons, where a little thinking shows, [Medium].
 */
enum class AiEffort {
  Low,
  Medium,
}

/** Why an AI call failed, in terms the app can explain. */
enum class AiError {
  NoKey,
  /** The key was rejected (401/403). */
  BadKey,
  RateLimited,
  /** The key works, but the API account has no credits left (billed separately from a Claude plan). */
  NoCredits,
  /** The service is busy or failing (5xx, 529). */
  Unavailable,
  /** No connection or a timeout. */
  Network,
  /** The model declined to answer. */
  Refused,
  /** The reply couldn't be used (cut off, or not the expected format). */
  BadReply,
  Other,
}

class AiException(val error: AiError, message: String? = null, cause: Throwable? = null) : Exception(message ?: error.name, cause)

/**
 * Runs [block], turning anything unexpected (other than cancellation) into [AiError.Other], so a
 * bug in an AI feature shows an error instead of crashing the app.
 */
suspend fun <T> aiCall(block: suspend () -> T): T =
  try {
    block()
  } catch (e: AiException) {
    throw e
  } catch (e: kotlinx.coroutines.CancellationException) {
    throw e
  } catch (e: Exception) {
    runCatching { android.util.Log.e("FlashAi", "AI call failed", e) }
    throw AiException(AiError.Other, e.message, e)
  }

/** Sends requests to the AI. The real one is [ClaudeClient]; tests use a fake. */
fun interface AiClient {
  /** The reply's text. Throws [AiException]. */
  suspend fun send(request: AiRequest): String
}
