package app.flashcards.ui.icons

import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SvgParserTest {
  private val lineRoot =
    """viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="square" stroke-linejoin="miter""""

  @Test
  fun `path inherits stroke styling from the root svg`() {
    val icon = SvgParser.parse("""<svg $lineRoot><path d="M5 19L14 10"/></svg>""")
    val s = icon.shapes.single()
    assertEquals("M5 19L14 10", s.pathData)
    assertEquals(1.5f, s.strokeWidth)
    assertEquals(0f, s.fillAlpha)
    assertEquals(StrokeCap.Square, s.cap)
    assertEquals(StrokeJoin.Miter, s.join)
  }

  @Test
  fun `svg defaults apply when the root sets nothing`() {
    // SVG initial values: filled black, no stroke.
    val s = SvgParser.parse("""<svg viewBox="0 0 24 24"><path d="M0 0h4v4z"/></svg>""").shapes.single()
    assertEquals(0f, s.strokeWidth)
    assertEquals(1f, s.fillAlpha)
    assertEquals(StrokeCap.Butt, s.cap)
  }

  @Test
  fun `group stroke-width overrides root for its children only`() {
    val icon = SvgParser.parse(
      """<svg $lineRoot><g stroke-width="3"><path d="M1 1L2 2"/></g><path d="M3 3L4 4"/></svg>"""
    )
    assertEquals(listOf(3f, 1.5f), icon.shapes.map { it.strokeWidth })
  }

  @Test
  fun `fill-opacity tint fill is kept for currentColor fills`() {
    val s = SvgParser.parse(
      """<svg $lineRoot><path d="M12 12C9 4 3 4 3 9z" fill="currentColor" fill-opacity=".18"/></svg>"""
    ).shapes.single()
    assertEquals(0.18f, s.fillAlpha, 1e-6f)
    assertEquals(1.5f, s.strokeWidth)
  }

  @Test
  fun `opacity multiplies down the tree`() {
    val s = SvgParser.parse(
      """<svg viewBox="0 0 24 24" opacity="0.5"><g opacity="0.5"><path d="M0 0h1v1z" stroke="#000"/></g></svg>"""
    ).shapes.single()
    assertEquals(0.25f, s.fillAlpha, 1e-6f)
    assertEquals(0.25f, s.strokeAlpha, 1e-6f)
  }

  @Test
  fun `inline style overrides presentation attributes`() {
    val s = SvgParser.parse(
      """<svg viewBox="0 0 24 24"><path d="M0 0L1 1" stroke-width="1" style="stroke: black; stroke-width: 2.5; fill: none"/></svg>"""
    ).shapes.single()
    assertEquals(2.5f, s.strokeWidth)
    assertEquals(0f, s.fillAlpha)
  }

  @Test
  fun `circle becomes two half arcs`() {
    assertEquals(
      "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z",
      SvgParser.toPathData("circle", mapOf("cx" to "12", "cy" to "12", "r" to "3")),
    )
  }

  @Test
  fun `ellipse uses both radii`() {
    assertEquals(
      "M7.5 14a4.5 6 0 1 0 9 0a4.5 6 0 1 0 -9 0Z",
      SvgParser.toPathData("ellipse", mapOf("cx" to "12", "cy" to "14", "rx" to "4.5", "ry" to "6")),
    )
  }

  @Test
  fun `rect, line, polyline and polygon convert to paths`() {
    assertEquals("M4 4h16v16h-16Z", SvgParser.toPathData("rect", mapOf("x" to "4", "y" to "4", "width" to "16", "height" to "16")))
    assertEquals("M1 2L3 4", SvgParser.toPathData("line", mapOf("x1" to "1", "y1" to "2", "x2" to "3", "y2" to "4")))
    assertEquals("M0 0L5 5L10 0", SvgParser.toPathData("polyline", mapOf("points" to "0,0 5,5 10,0")))
    assertEquals("M0 0L5 5L10 0Z", SvgParser.toPathData("polygon", mapOf("points" to "0 0 5 5 10 0")))
  }

  @Test
  fun `degenerate shapes are skipped`() {
    assertEquals(null, SvgParser.toPathData("rect", mapOf("width" to "0", "height" to "5")))
    assertEquals(null, SvgParser.toPathData("circle", mapOf("r" to "0")))
    assertEquals(null, SvgParser.toPathData("polygon", mapOf("points" to "1 1")))
    assertEquals(null, SvgParser.toPathData("text", mapOf()))
  }

  @Test
  fun `comments, unknown elements and animation are ignored`() {
    val icon = SvgParser.parse(
      """
      <?xml version="1.0"?>
      <svg xmlns="http://www.w3.org/2000/svg" $lineRoot>
        <!-- <path d="M0 0L9 9"/> -->
        <title>Arc</title>
        <path d="M12 3a9 9 0 019 9"><animateTransform attributeName="transform" type="rotate"/></path>
      </svg>
      """.trimIndent()
    )
    assertEquals(listOf("M12 3a9 9 0 019 9"), icon.shapes.map { it.pathData })
  }

  @Test
  fun `viewBox falls back to width and height, then to 24`() {
    val sized = SvgParser.parse("""<svg width="48" height="32"><path d="M0 0L1 1"/></svg>""")
    assertEquals(48f to 32f, sized.width to sized.height)
    val bare = SvgParser.parse("""<svg><path d="M0 0L1 1"/></svg>""")
    assertEquals(24f to 24f, bare.width to bare.height)
  }

  @Test
  fun `invalid input is rejected with a parse error`() {
    assertThrows(SvgParseException::class.java) { SvgParser.parse("""<path d="M0 0L1 1"/>""") }
    assertThrows(SvgParseException::class.java) { SvgParser.parse("""<svg viewBox="0 0 24 24"></svg>""") }
    assertThrows(SvgParseException::class.java) { SvgParser.parse("""<svg viewBox="0 0 0 24"><path d="M0 0L1 1"/></svg>""") }
    assertThrows(SvgParseException::class.java) { SvgParser.parse("<svg>" + " ".repeat(SvgParser.MAX_LENGTH) + "</svg>") }
  }

  @Test
  fun `malformed path data never fails with anything but a parse error`() {
    // AI replies can be garbage; the only acceptable outcomes are SvgParseException or a drawable vector.
    val garbage = listOf("M0 0 Q", "M", "L 1", "M0 0 L abc", "M1e999 0L0 0", "Z Z Z", "M0,0 C 1,2", "M0 0 A 1 1 0 2 0 3 3", "\u0000")
    for (d in garbage) {
      try {
        SvgParser.parse("""<svg viewBox="0 0 24 24" stroke="#000"><path d="$d"/></svg>""").toImageVector()
      } catch (e: SvgParseException) {
        // fine
      } catch (e: Throwable) {
        throw AssertionError("d=\"$d\" threw ${e::class.simpleName}: ${e.message}", e)
      }
    }
  }

  @Test
  fun `image vector uses the viewBox as viewport and offsets its origin`() {
    val v = SvgParser.parse("""<svg viewBox="2 4 20 10" stroke="#000" fill="none"><path d="M2 4L22 14"/></svg>""").toImageVector("t")
    assertEquals(20f, v.viewportWidth)
    assertEquals(10f, v.viewportHeight)
    val group = v.root.single() as VectorGroup
    assertEquals(-2f, group.translationX)
    assertEquals(-4f, group.translationY)
    val path = group.single() as VectorPath
    assertTrue(path.stroke != null)
    assertTrue(path.fill == null)
  }
}
