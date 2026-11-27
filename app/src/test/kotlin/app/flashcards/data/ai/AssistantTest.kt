package app.flashcards.data.ai

import app.flashcards.ui.icons.CardIcon
import kotlinx.serialization.json.JsonPrimitive
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.flashcards.data.UserPrefs
import app.flashcards.domain.model.Example
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.testing.FakeAi
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AssistantTest {
  @get:Rule val tmp = TemporaryFolder()
  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val prefs by lazy { UserPrefs(PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "p.preferences_pb") }) }
  private val ai = FakeAi()
  private val assistant by lazy { Assistant(ai, prefs) }
  private val de = Language("de")
  private val en = Language("en")

  @After fun tearDown() = scope.cancel()

  private suspend fun expectBadReply(block: suspend () -> Unit) {
    try {
      block()
      fail()
    } catch (e: AiException) {
      assertEquals(AiError.BadReply, e.error)
    }
  }

  @Test
  fun translateUsesTheTargetLanguagesPromptAndAsksForJson() = runTest {
    ai.reply = { """{"translation":" der Schmetterling ","alternatives":["der Falter","der Schmetterling",""," der Falter"],"note":"noun · masc.","pronunciation":"/ˈʃmɛtɐlɪŋ/"}""" }
    val t = assistant.translate(" butterfly ", from = en, to = de)
    assertEquals(Translation("der Schmetterling", listOf("der Falter"), "noun · masc.", "/ˈʃmɛtɐlɪŋ/"), t)

    val prompt = ai.lastPrompt
    assertTrue(prompt.contains("into German"))
    assertTrue(prompt.contains("Text: butterfly\nFrom: English"))
    assertNotNull(ai.requests.single().jsonSchema)
  }

  @Test
  fun customPromptsAreUsed() = runTest {
    prefs.setPrompt(en, PromptKind.Translate, "Mine: {{word}} ({{unknown}})")
    ai.reply = { """{"translation":"apple"}""" }
    assertEquals("apple", assistant.translate("der Apfel", de, en).text)
    assertEquals("Mine: der Apfel ({{unknown}})", ai.lastPrompt)
  }

  @Test
  fun unusableRepliesAreBadReplies() = runTest {
    ai.reply = { "Sure! Here is the translation: apple" }
    expectBadReply { assistant.translate("der Apfel", de, en) }
    ai.reply = { """{"translation":"  "}""" }
    expectBadReply { assistant.translate("der Apfel", de, en) }
    ai.reply = { """{"examples":[]}""" }
    expectBadReply { assistant.examples("der Apfel", "apple", de, en, 2, Tone.Natural) }
  }

  @Test
  fun examplesAreCappedAtTheCount() = runTest {
    ai.reply = { """{"examples":[{"text":"Ich esse einen Apfel.","translation":"I eat an apple."},{"text":" ","translation":"x"},{"text":"Der Apfel ist rot.","translation":"The apple is red."},{"text":"Drei","translation":"Three"}]}""" }
    val list = assistant.examples("der Apfel", "apple", de, en, 2, Tone.Formal)
    assertEquals(listOf(Example("Ich esse einen Apfel.", "I eat an apple."), Example("Der Apfel ist rot.", "The apple is red.")), list)
    val prompt = ai.lastPrompt
    assertTrue(prompt.startsWith("Write 2 natural German example sentences that use \"der Apfel\""))
    assertTrue(prompt.contains("Tone: formal"))
    assertTrue(prompt.contains("in the meaning \"apple\""))
    assertTrue(prompt.contains("translation into English"))
  }

  @Test
  fun detailsArePlainText() = runTest {
    ai.reply = { "  Origin: Old High German apful.\n\nMemory hook: …  " }
    assertEquals("Origin: Old High German apful.\n\nMemory hook: …", assistant.details("der Apfel", "apple", de))
    assertNull(ai.requests.single().jsonSchema)
    assertTrue(ai.lastPrompt.contains("German word \"der Apfel\" (meaning \"apple\")"))
    // No back yet: any common sense.
    assistant.details("der Apfel", " ", de)
    assertTrue(ai.lastPrompt.contains("(meaning \"any common meaning\")"))
  }

  private fun icon(svg: String) = """{"svg":${JsonPrimitive(svg)}}"""

  @Test
  fun eachStyleIsItsOwnRequestAndUnreadableIconsAreDropped() = runTest {
    val good = CardIcon.fromKey("butterfly")!!.svg
    ai.reply = { r ->
      val p = r.messages.last().text
      when {
        "geometric" in p -> icon("<svg><script/></svg>")
        "bold" in p -> icon("not svg")
        else -> icon(good)
      }
    }
    val list = assistant.drawIcons("der Schmetterling", "butterfly", de)
    assertEquals(listOf(IconStyle.LineTint, IconStyle.Minimal), list.map { it.style })
    assertEquals(4, ai.requests.size)
    assertTrue(ai.requests.all { it.effort == AiEffort.Low && it.jsonSchema != null })
    val prompts = ai.requests.map { it.messages.last().text }
    assertTrue(prompts.all { it.startsWith("Draw a simple SVG icon for the German word \"der Schmetterling\", showing: butterfly.") })
    assertEquals(IconStyle.entries.map { it.prompt }.toSet(), prompts.map { it.substringAfter("Style: ").substringBefore(".\n") }.toSet())

    ai.reply = { icon("nope") }
    expectBadReply { assistant.drawIcons("der Schmetterling", "", de, listOf(IconStyle.Bold)) }
    // Without a description the word itself is drawn.
    assertTrue(ai.lastPrompt.contains("showing: der Schmetterling."))
  }

  @Test
  fun previewsShowTheMainResultFirst() = runTest {
    ai.reply = { """{"translation":"der Schmetterling","alternatives":["der Falter"],"note":"noun","pronunciation":""}""" }
    val p = assistant.preview(de, en, PromptKind.Translate, "Translate {{word}}", "butterfly")
    assertEquals(PromptPreview("der Schmetterling", "Alternatives: der Falter · Note: noun"), p)
    // The template being edited is used, not the saved one.
    assertEquals("Translate butterfly", ai.lastPrompt)

    ai.reply = { "A mnemonic." }
    val chat = assistant.preview(de, en, PromptKind.Chat, "Tutor for {{front}}", "der Schmetterling")
    assertEquals("A mnemonic.", chat.body)
    assertEquals("Tutor for der Schmetterling", ai.requests.last().system)
  }
}
