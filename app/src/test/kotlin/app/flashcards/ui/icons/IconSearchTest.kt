package app.flashcards.ui.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconSearchTest {
  @Test
  fun matchesThenRelatedFromTheSameGroup() {
    val r = IconSearch.search(" Butterfly ")
    assertEquals("Butterfly", r.query)
    assertEquals(listOf(CardIcon.Butterfly), r.matches)
    assertEquals(listOf(CardIcon.Bug, CardIcon.Bird, CardIcon.Feather), r.related)
  }

  @Test
  fun searchesGermanTagsToo() {
    assertEquals(listOf(CardIcon.Apple), IconSearch.search("apfel").matches)
    assertEquals(listOf(CardIcon.Butterfly, CardIcon.Bird, CardIcon.Feather), IconSearch.search("wings").matches)
  }

  @Test
  fun emptyQueryShowsEverythingWithoutRelated() {
    val r = IconSearch.search("")
    assertEquals(CardIcon.entries, r.matches)
    assertTrue(r.related.isEmpty())
  }

  @Test
  fun noMatchesNoRelated() {
    val r = IconSearch.search("zebra")
    assertTrue(r.matches.isEmpty() && r.related.isEmpty())
  }

  @Test
  fun suggestsTheFirstQueryThatFindsSomething() {
    assertEquals("butterfly", IconSearch.suggestQuery("der Schmetterling", "butterfly"))
    // The whole back finds nothing, so single words are tried, longest first.
    assertEquals("street", IconSearch.suggestQuery("die Straße", "street, road"))
    assertEquals("Heimat", IconSearch.suggestQuery("die Heimat", "homeland"))
    assertEquals("", IconSearch.suggestQuery("gemütlich", "cozy, comfortable"))
    assertEquals("", IconSearch.suggestQuery("", ""))
  }
}
