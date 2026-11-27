package app.flashcards.domain.prompts

import app.flashcards.domain.model.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptDefaultsTest {
  private val variable = Regex("""\{\{(\w+)}}""")

  @Test
  fun promptsNameTheLanguageInEnglish() {
    assertEquals("German", PromptDefaults.englishName(Language("de")))
    assertEquals("Japanese", PromptDefaults.englishName(Language("ja")))
    assertTrue(PromptDefaults.text(Language("de"), PromptKind.Translate).contains("into German"))
  }

  @Test
  fun articlesOnlyForLanguagesThatHaveThem() {
    val de = PromptDefaults.text(Language("de"), PromptKind.Translate)
    assertTrue(de.contains("der / die / das"))
    assertTrue(de.contains("part of speech and gender"))
    assertTrue(de.contains("No explanations"))
    val ja = PromptDefaults.text(Language("ja"), PromptKind.Translate)
    assertFalse(ja.contains("article"))
    assertFalse(ja.contains("gender"))
  }

  @Test
  fun everyDefaultUsesOnlyItsOwnVariables() {
    for (l in listOf("de", "ja", "fr", "en").map(::Language)) {
      for (k in PromptKind.entries) {
        val used = variable.findAll(PromptDefaults.text(l, k)).map { it.groupValues[1] }.toSet()
        assertTrue("$l $k uses $used", k.variables.containsAll(used))
        assertTrue("$l $k", used.isNotEmpty())
      }
    }
  }

  @Test
  fun jsonPromptsAskForJson() {
    for (k in PromptKind.entries) {
      assertEquals(k.name, k.repliesJson, PromptDefaults.text(Language("de"), k).contains("JSON"))
    }
  }

  @Test
  fun fillReplacesKnownPlaceholdersOnly() {
    assertEquals("Text: apple {x} {{other}} }}", PromptDefaults.fill("Text: {{word}} {x} {{other}} }}", mapOf("word" to "apple")))
  }

  @Test
  fun japaneseAsksForTheKanaReadingInsteadOfIpa() {
    val ja = PromptDefaults.text(Language("ja"), PromptKind.Translate)
    assertTrue(ja.contains("reading in hiragana"))
    assertFalse(ja.contains("IPA"))
    assertTrue(PromptDefaults.text(Language("de"), PromptKind.Translate).contains("IPA"))
  }
}
