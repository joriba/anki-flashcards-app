package app.flashcards.data.ai

import app.flashcards.data.InMemoryApiKeyStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** The real client against a local server standing in for the Claude API. */
class ClaudeClientTest {
  private val server = MockWebServer()
  private val keys = InMemoryApiKeyStore("sk-ant-test")
  private lateinit var client: ClaudeClient

  @Before
  fun setUp() {
    server.start()
    client = ClaudeClient(keys, server.url("/").toString().trimEnd('/'), maxRetries = 0)
  }

  @After fun tearDown() = server.shutdown()

  private fun reply(text: String, stopReason: String = "end_turn") =
    MockResponse().setHeader("content-type", "application/json").setBody(
      """{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5",
         "content":[{"type":"thinking","thinking":"","signature":"x"},{"type":"text","text":${Json.encodeToString(String.serializer(), text)}}],
         "stop_reason":"$stopReason","stop_sequence":null,
         "usage":{"input_tokens":10,"output_tokens":5}}"""
    )

  private fun error(code: Int, type: String) =
    MockResponse().setResponseCode(code).setHeader("content-type", "application/json")
      .setBody("""{"type":"error","error":{"type":"$type","message":"nope"}}""")

  private suspend fun expect(error: AiError, block: suspend () -> Unit) {
    try {
      block()
      fail("expected $error")
    } catch (e: AiException) {
      assertEquals(error, e.error)
    }
  }

  @Test
  fun sendsTheRequestWithTheUsersKey() = runTest {
    server.enqueue(reply(" {\"translation\": \"der Apfel\"} "))
    val schema = mapOf<String, Any>("type" to "object", "properties" to mapOf("translation" to mapOf("type" to "string")))
    val text = client.send(AiRequest(listOf(AiMessage(true, "Translate: apple")), system = "Be brief.", maxTokens = 1000, jsonSchema = schema))
    // Only the text, without thinking blocks or surrounding space.
    assertEquals("{\"translation\": \"der Apfel\"}", text)

    val r = server.takeRequest()
    assertEquals("/v1/messages", r.requestUrl!!.encodedPath)
    // SDK 3.x (API version 2026-10-21) sends the key as a bearer token.
    assertEquals("Bearer sk-ant-test", r.getHeader("Authorization"))
    assertTrue(r.getHeader("anthropic-beta")!!.contains("server-side-fallback-2026-07-01"))
    val body = Json.parseToJsonElement(r.body.readUtf8()).jsonObject
    assertEquals("claude-sonnet-5-5", body.str("model"))
    assertEquals("1000", body["max_tokens"]!!.jsonPrimitive.content)
    assertEquals("default", body.str("fallbacks"))
    assertEquals("Be brief.", body.str("system"))
    val message = body["messages"]!!.jsonArray.single().jsonObject
    assertEquals("user", message.str("role"))
    val output = body["output_config"]!!.jsonObject
    assertEquals("low", output.str("effort"))
    val format = output["format"]!!.jsonObject
    assertEquals("json_schema", format.str("type"))
    assertEquals("object", format["schema"]!!.jsonObject.str("type"))
  }

  @Test
  fun withoutASchemaThereIsNoFormat() = runTest {
    server.enqueue(reply("Origin: …"))
    client.send(AiRequest(listOf(AiMessage(true, "Chat")), effort = AiEffort.Medium))
    val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
    assertEquals(null, body["output_config"]!!.jsonObject["format"])
    assertEquals("medium", body["output_config"]!!.jsonObject.str("effort"))
  }

  @Test fun noKeyFailsWithoutCalling() = runTest {
    keys.set(null)
    expect(AiError.NoKey) { client.send(AiRequest("hi")) }
    assertEquals(0, server.requestCount)
  }

  @Test fun rejectedKey() = runTest {
    server.enqueue(error(401, "authentication_error"))
    expect(AiError.BadKey) { client.send(AiRequest("hi")) }
  }

  @Test fun noCredits() = runTest {
    server.enqueue(
      MockResponse().setResponseCode(400).setHeader("content-type", "application/json").setBody(
        """{"type":"error","error":{"type":"invalid_request_error","message":"Your credit balance is too low to access the Anthropic API. Please go to Plans & Billing to upgrade or purchase credits."}}"""
      )
    )
    expect(AiError.NoCredits) { client.send(AiRequest("hi")) }
    server.enqueue(error(402, "billing_error"))
    expect(AiError.NoCredits) { client.send(AiRequest("hi")) }
  }

  @Test fun rateLimited() = runTest {
    server.enqueue(error(429, "rate_limit_error"))
    expect(AiError.RateLimited) { client.send(AiRequest("hi")) }
  }

  @Test fun overloaded() = runTest {
    server.enqueue(error(529, "overloaded_error"))
    expect(AiError.Unavailable) { client.send(AiRequest("hi")) }
  }

  @Test fun refusal() = runTest {
    server.enqueue(reply("", stopReason = "refusal"))
    expect(AiError.Refused) { client.send(AiRequest("hi")) }
  }

  @Test fun cutOff() = runTest {
    server.enqueue(reply("{\"transl", stopReason = "max_tokens"))
    expect(AiError.BadReply) { client.send(AiRequest("hi")) }
  }

  @Test fun noConnection() = runTest {
    server.shutdown()
    expect(AiError.Network) { client.send(AiRequest("hi")) }
  }

  private fun JsonObject.str(k: String) = this[k]!!.jsonPrimitive.content
}
