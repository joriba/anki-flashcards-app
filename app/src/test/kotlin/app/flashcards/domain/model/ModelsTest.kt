package app.flashcards.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ModelsTest {
  @Test
  fun `languages are named in their own language and capitalised`() {
    assertEquals("Deutsch", Language("de").endonym)
    assertEquals("English", Language("en").endonym)
    assertEquals("Español", Language("es").endonym)
    assertEquals("日本語", Language("ja").endonym)
    assertEquals("DE", Language("de").tag)
  }

  @Test
  fun `invalid language codes are rejected`() {
    for (bad in listOf("", "D", "DE", "deu-ch", "d3")) {
      assertThrows(bad, IllegalArgumentException::class.java) { Language(bad) }
    }
  }

  @Test
  fun `deck names and tags follow the design`() {
    val de = Language("de")
    val en = Language("en")
    assertEquals("Deutsch ⇄ English", Deck.defaultName(de, en))
    assertEquals("DE·EN", Deck(1, "x", de, en, java.time.Instant.EPOCH).pairTag)
  }

  @Test
  fun `card content needs a front`() {
    assertThrows(IllegalArgumentException::class.java) { CardContent(front = "  ", back = "x") }
    CardContent(front = "der Apfel", back = "")
  }
}
