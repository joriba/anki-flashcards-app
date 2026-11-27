package app.flashcards.data.ai

import app.flashcards.data.ApiKeyStore
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaThinkingConfigBetweenTools
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.MessageCreateParams
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Calls Claude with the user's own key, straight from the device.
 * Effort is chosen per request ([AiEffort]); a refused request falls back to another model
 * on Anthropic's side ("fallbacks: default") instead of failing.
 */
class ClaudeClient(
  private val keys: ApiKeyStore,
  private val baseUrl: String? = null,
  private val maxRetries: Int = 2,
  private val model: String = MODEL,
  /** Turns Claude's thinking off (Sonnet's "between_tools"); only used to compare speed. */
  private val thinkingOff: Boolean = false,
) : AiClient {
  private var cached: Pair<String, AnthropicClient>? = null

  /** Input and output tokens of the last reply (for the debug speed comparison). */
  @Volatile internal var lastUsage: Pair<Long, Long> = 0L to 0L
    private set

  @Synchronized
  private fun client(key: String): AnthropicClient {
    cached?.let { (k, c) -> if (k == key) return c }
    val c =
      AnthropicOkHttpClient.builder()
        .apiKey(key)
        .apply { baseUrl?.let { baseUrl(it) } }
        .timeout(Duration.ofSeconds(90))
        .maxRetries(maxRetries)
        .build()
    cached = key to c
    return c
  }

  override suspend fun send(request: AiRequest): String =
    withContext(Dispatchers.IO) {
      val key = keys.get() ?: throw AiException(AiError.NoKey)
      val params = params(request)
      val started = System.nanoTime()
      val message =
        try {
          client(key).beta().messages().create(params)
        } catch (e: AnthropicServiceException) {
          // Status and Anthropic's error message, never the key.
          log("Claude API ${e.statusCode()}: ${e.message}")
          val error =
            when {
              e is UnauthorizedException || e is PermissionDeniedException -> AiError.BadKey
              e is RateLimitException -> AiError.RateLimited
              // 402 billing_error, or a 400 about the credit balance.
              e.statusCode() == 402 || e.message.orEmpty().contains("credit balance", ignoreCase = true) -> AiError.NoCredits
              e.statusCode() >= 500 -> AiError.Unavailable
              else -> AiError.Other
            }
          throw AiException(error, e.message, e)
        } catch (e: AnthropicIoException) {
          log("Claude API unreachable: ${e.message}")
          throw AiException(AiError.Network, cause = e)
        }
      when (val stop = message.stopReason().map { it.asString() }.orElse("")) {
        "refusal" -> throw AiException(AiError.Refused).also { log("Claude refused") }
        "max_tokens" -> throw AiException(AiError.BadReply, "Reply cut off").also { log("Claude reply cut off ($stop)") }
      }
      // Timing and token counts for tuning speed and cost; no content, no key.
      val u = message.usage()
      lastUsage = u.inputTokens() to u.outputTokens()
      log("Claude ${message.model().asString()} ${request.effort}: ${(System.nanoTime() - started) / 1_000_000} ms, ${u.inputTokens()} in, ${u.outputTokens()} out")
      message.content().mapNotNull { block -> block.text().map { it.text() }.orElse(null) }.joinToString("").trim()
    }

  private fun log(text: String) {
    // android.util.Log isn't available in plain JVM tests.
    runCatching { android.util.Log.w("FlashAi", text) }
  }

  private fun params(r: AiRequest): MessageCreateParams =
    MessageCreateParams.builder()
      .model(model)
      .maxTokens(r.maxTokens)
      .apply {
        r.system?.let { system(it) }
        for (m in r.messages) if (m.fromUser) addUserMessage(m.text) else addAssistantMessage(m.text)
        val output =
          BetaOutputConfig.builder().effort(if (r.effort == AiEffort.Medium) BetaOutputConfig.Effort.MEDIUM else BetaOutputConfig.Effort.LOW)
        r.jsonSchema?.let { schema ->
          output.format(BetaJsonOutputFormat.builder().schema(BetaJsonOutputFormat.Schema.builder().putAllAdditionalProperties(schema.mapValues { JsonValue.from(it.value) }).build()).build())
        }
        outputConfig(output.build())
      }
      .apply {
        if (thinkingOff) thinking(BetaThinkingConfigBetweenTools.builder().build())
        // Haiku has no server-side fallback and rejects the field.
        if (!model.startsWith("claude-haiku")) {
          addBeta(FALLBACK_BETA)
          putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
        }
      }
      .build()

  companion object {
    /** Sonnet: plenty for these short language tasks, at half Opus's price. */
    const val MODEL = "claude-sonnet-5-5"
    private const val FALLBACK_BETA = "server-side-fallback-2026-07-01"
  }
}
