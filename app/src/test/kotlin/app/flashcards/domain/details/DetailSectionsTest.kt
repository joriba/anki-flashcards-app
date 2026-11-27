package app.flashcards.domain.details

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailSectionsTest {
  @Test
  fun labelledParagraphsBecomeSections() {
    val text =
      """
      Origin: From “Schmetten” (cream).

      Forms: der Schmetterling,
      plural die Schmetterlinge.

      Memory hook: SCHMETTER-ling.
      """.trimIndent()
    assertEquals(
      listOf(
        DetailSection("Origin", "From “Schmetten” (cream)."),
        DetailSection("Forms", "der Schmetterling,\nplural die Schmetterlinge."),
        DetailSection("Memory hook", "SCHMETTER-ling."),
      ),
      DetailSections.parse(text),
    )
  }

  @Test
  fun freeTextAndWindowsLineBreaks() {
    assertEquals(
      listOf(DetailSection(null, "A note without a label."), DetailSection("Usage", "everyday.")),
      DetailSections.parse("A note without a label.\r\n\r\n  \nUsage: everyday."),
    )
  }

  @Test
  fun labelsAreShortWithASpaceAfterTheColonAndNoSentenceEnd() {
    assertNull(DetailSections.parse("Time 10:30 is fine.").single().label)
    assertNull(DetailSections.parse("This is a rather long opening sentence: then more").single().label)
    assertNull(DetailSections.parse("Done. Then: more").single().label)
    assertNull(DetailSections.parse(": nothing before").single().label)
    assertEquals(DetailSection("Plural", ""), DetailSections.parse("Plural:").single())
  }

  @Test
  fun emptyDetailsHaveNoSections() {
    assertEquals(emptyList<DetailSection>(), DetailSections.parse("  \n\n "))
  }
}
