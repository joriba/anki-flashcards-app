package app.flashcards.ui.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconLibraryTest {
  @Test
  fun `every library icon parses into a 24 by 24 line drawing`() {
    for (icon in CardIcon.entries) {
      val parsed = SvgParser.parse(icon.svg)
      assertEquals("${icon.key} width", 24f, parsed.width)
      assertTrue("${icon.key} has shapes", parsed.shapes.isNotEmpty())
      assertTrue("${icon.key} is stroked at 1.5", parsed.shapes.all { it.strokeWidth == 1.5f })
      assertEquals(24f, icon.vector.viewportWidth)
    }
  }

  @Test
  fun `library has the twelve icons from the design with unique keys`() {
    assertEquals(
      listOf("butterfly", "bug", "bird", "feather", "flower", "leaf", "sun", "apple", "house", "window", "road", "key"),
      CardIcon.entries.map { it.key },
    )
  }

  @Test
  fun `search matches English and German tags case-insensitively`() {
    assertTrue(CardIcon.Butterfly.matches("Schmetterling"))
    assertTrue(CardIcon.Leaf.matches("nachhalt"))
    assertTrue(CardIcon.Road.matches("STRASSE"))
    assertTrue(CardIcon.Key.matches("schlüssel"))
    assertTrue(CardIcon.Sun.matches("  "))
    assertFalse(CardIcon.Apple.matches("street"))
  }

  @Test
  fun `butterfly search yields only the butterfly, like the design`() {
    assertEquals(listOf(CardIcon.Butterfly), CardIcon.entries.filter { it.matches("butterfly") })
  }

  @Test
  fun `fromKey round-trips and tolerates unknown keys`() {
    CardIcon.entries.forEach { assertEquals(it, CardIcon.fromKey(it.key)) }
    assertNull(CardIcon.fromKey("unicorn"))
    assertNull(CardIcon.fromKey(null))
  }

  @Test
  fun `every interface icon builds`() {
    val all = listOf(
      UiIcons.Back, UiIcons.ChevronDown, UiIcons.ChevronRight, UiIcons.Close, UiIcons.Plus,
      UiIcons.PlusBold, UiIcons.Search, UiIcons.Settings, UiIcons.Edit, UiIcons.Details,
      UiIcons.Chat, UiIcons.Translate, UiIcons.Send, UiIcons.Folder, UiIcons.Camera, UiIcons.Eye,
      UiIcons.Image,
    )
    assertEquals(all.size, all.map { it.name }.toSet().size)
    all.forEach { assertEquals(24f, it.viewportWidth) }
  }
}
