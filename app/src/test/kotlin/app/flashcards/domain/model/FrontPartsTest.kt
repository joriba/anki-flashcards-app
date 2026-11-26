package app.flashcards.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FrontPartsTest {
  private fun split(front: String, lang: String) = FrontParts.of(front, Language(lang))

  @Test
  fun germanArticlesSitAboveTheNoun() {
    assertEquals(FrontParts("der", "Schmetterling"), split("der Schmetterling", "de"))
    assertEquals(FrontParts("die", "Nachhaltigkeit"), split("  die Nachhaltigkeit ", "de"))
    assertEquals(FrontParts("das", "Fenster"), split("das Fenster", "de"))
  }

  @Test
  fun nonNounsAndUnknownLanguagesStayWhole() {
    assertEquals(FrontParts("", "sich erinnern"), split("sich erinnern", "de"))
    assertEquals(FrontParts("", "gemütlich"), split("gemütlich", "de"))
    assertEquals(FrontParts("", "der Schmetterling"), split("der Schmetterling", "ja"))
    // An article alone isn't split into an empty word.
    assertEquals(FrontParts("", "die"), split("die", "de"))
  }

  @Test
  fun otherLanguages() {
    assertEquals(FrontParts("la", "casa"), split("la casa", "es"))
    assertEquals(FrontParts("het", "huis"), split("het huis", "nl"))
    assertEquals(FrontParts("l'", "arbre"), split("l'arbre", "fr"))
    assertEquals(FrontParts("l’", "amore"), split("l’amore", "it"))
    assertEquals(FrontParts("", "lago"), split("lago", "it"))
  }
}
