package app.flashcards.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorTokensTest {
  private fun hex(c: Color) = "#%06X".format(c.value.shr(32).toLong() and 0xFFFFFF)

  @Test
  fun `light tokens match the design's light-dark pairs`() {
    with(LightFlashColors) {
      assertEquals(
        listOf("#FAFAF8", "#0B0B0A", "#5E5E58", "#D6D6D0", "#16794A", "#C8321A", "#8F5F00", "#1F5ED1"),
        listOf(bg, ink, muted, line, know, again, hard, easy).map(::hex),
      )
      assertFalse(isDark)
    }
  }

  @Test
  fun `dark tokens match the design's light-dark pairs`() {
    with(DarkFlashColors) {
      assertEquals(
        listOf("#0A0A0B", "#F4F4F1", "#9C9C96", "#2A2A2C", "#4FD08E", "#FF7A5C", "#F0B53F", "#7DB0FF"),
        listOf(bg, ink, muted, line, know, again, hard, easy).map(::hex),
      )
      assertTrue(isDark)
    }
  }

  @Test
  fun `scrim is the page colour at 86 percent`() {
    assertEquals(0.86f, LightFlashColors.scrim.alpha, 0.01f)
    assertEquals(LightFlashColors.bg.copy(alpha = 1f), LightFlashColors.scrim.copy(alpha = 1f))
  }

  private fun contrast(a: Color, b: Color): Float {
    val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (hi + 0.05f) / (lo + 0.05f)
  }

  @Test
  fun `text colours meet WCAG AA contrast on the page in both themes`() {
    for (c in listOf(LightFlashColors, DarkFlashColors)) {
      val mode = if (c.isDark) "dark" else "light"
      // Body text and labels (muted is used for 10–13px labels, so it needs 4.5:1).
      for ((name, fg) in listOf("ink" to c.ink, "muted" to c.muted, "know" to c.know, "again" to c.again, "hard" to c.hard, "easy" to c.easy)) {
        val ratio = contrast(fg, c.bg)
        assertTrue("$mode $name on bg is %.2f:1".format(ratio), ratio >= 4.5f)
      }
      // Filled buttons put the page colour on ink.
      assertTrue(contrast(c.bg, c.ink) >= 4.5f)
    }
  }
}
