package app.flashcards.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

class SvgParseException(message: String) : IllegalArgumentException(message)

/** One drawable shape of a monochrome line icon, already reduced to SVG path data. */
data class SvgShape(
  val pathData: String,
  /** 0 = no stroke. */
  val strokeWidth: Float,
  val strokeAlpha: Float,
  /** 0 = no fill. */
  val fillAlpha: Float,
  val cap: StrokeCap,
  val join: StrokeJoin,
)

data class SvgIcon(
  val minX: Float,
  val minY: Float,
  val width: Float,
  val height: Float,
  val shapes: List<SvgShape>,
)

/**
 * A deliberately small SVG reader for monochrome line icons: the design's icon set and the
 * icons Claude draws (prompted for "stroke only, currentColor").
 *
 * Supports `svg`, `g`, `path`, `circle`, `ellipse`, `rect`, `line`, `polyline`, `polygon`, and the
 * inheritable presentation attributes `stroke`, `stroke-width`, `stroke-opacity`, `fill`,
 * `fill-opacity`, `opacity`, `stroke-linecap`, `stroke-linejoin`. Any non-`none` colour counts as
 * the current colour, since icons are tinted when drawn. Unknown elements (title, desc,
 * animate…) are skipped.
 */
object SvgParser {
  /** Upper bound on input size, so a runaway AI reply can't stall the UI. */
  const val MAX_LENGTH = 50_000

  private val tagRegex = Regex("""<(/?)([a-zA-Z][\w:-]*)([^>]*?)(/?)>""", RegexOption.DOT_MATCHES_ALL)
  private val attrRegex = Regex("""([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
  private val numberRegex = Regex("""[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?""")

  private data class Style(
    val stroke: Boolean,
    val strokeWidth: Float,
    val strokeOpacity: Float,
    val fill: Boolean,
    val fillOpacity: Float,
    val opacity: Float,
    val cap: StrokeCap,
    val join: StrokeJoin,
  )

  // SVG's own initial values: black fill, no stroke, width 1, butt caps, miter joins.
  private val initial =
    Style(
      stroke = false, strokeWidth = 1f, strokeOpacity = 1f, fill = true, fillOpacity = 1f,
      opacity = 1f, cap = StrokeCap.Butt, join = StrokeJoin.Miter,
    )

  fun parse(svg: String): SvgIcon {
    if (svg.length > MAX_LENGTH) throw SvgParseException("SVG is too large (${svg.length} chars)")
    // Strip comments so markup inside them is ignored.
    val src = svg.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")

    val stack = ArrayDeque<Pair<String, Style>>()
    val shapes = mutableListOf<SvgShape>()
    var viewBox: FloatArray? = null
    var sawRoot = false

    for (m in tagRegex.findAll(src)) {
      val closing = m.groupValues[1] == "/"
      val name = m.groupValues[2].substringAfter(':').lowercase()
      val selfClosing = m.groupValues[4] == "/"
      if (closing) {
        // Pop back to the matching element (tolerates sloppy nesting).
        while (stack.isNotEmpty()) if (stack.removeLast().first == name) break
        continue
      }
      val attrs = parseAttrs(m.groupValues[3])
      val parent = stack.lastOrNull()?.second ?: initial
      val style = applyStyle(parent, attrs)

      if (name == "svg" && !sawRoot) {
        sawRoot = true
        viewBox = attrs["viewbox"]?.let(::numbers)?.takeIf { it.size == 4 }
          ?: run {
            val w = attrs["width"]?.let(::numbers)?.firstOrNull()
            val h = attrs["height"]?.let(::numbers)?.firstOrNull()
            if (w != null && h != null) floatArrayOf(0f, 0f, w, h) else null
          }
      } else if (sawRoot) {
        toPathData(name, attrs)?.let { d ->
          if (d.isNotBlank()) {
            val nodes =
              try {
                addPathNodes(d)
              } catch (e: RuntimeException) {
                throw SvgParseException("Invalid path data in <$name>: ${e.message}")
              }
            if (nodes.isNotEmpty()) shapes += shapeFor(d, style)
          }
        }
      }
      if (!selfClosing) stack.addLast(name to style)
    }

    if (!sawRoot) throw SvgParseException("No <svg> element found")
    val vb = viewBox ?: floatArrayOf(0f, 0f, 24f, 24f)
    if (vb[2] <= 0f || vb[3] <= 0f) throw SvgParseException("viewBox must have a positive size")
    if (shapes.isEmpty()) throw SvgParseException("SVG contains no drawable shapes")
    return SvgIcon(vb[0], vb[1], vb[2], vb[3], shapes)
  }

  private fun parseAttrs(raw: String): Map<String, String> {
    val out = mutableMapOf<String, String>()
    for (a in attrRegex.findAll(raw)) {
      out[a.groupValues[1].lowercase()] = a.groupValues[2].ifEmpty { a.groupValues[3] }.trim()
    }
    // Inline `style="stroke-width:2; fill:none"` overrides attributes, as in CSS.
    out["style"]?.split(';')?.forEach { decl ->
      val (k, v) = decl.split(':', limit = 2).takeIf { it.size == 2 } ?: return@forEach
      out[k.trim().lowercase()] = v.trim()
    }
    return out
  }

  private fun applyStyle(parent: Style, a: Map<String, String>): Style {
    fun paint(v: String?, inherited: Boolean) =
      when (v?.lowercase()) {
        null, "inherit" -> inherited
        "none", "transparent" -> false
        else -> true
      }
    fun num(v: String?, inherited: Float) = v?.let { numbers(it).firstOrNull() } ?: inherited
    return Style(
      stroke = paint(a["stroke"], parent.stroke),
      strokeWidth = num(a["stroke-width"], parent.strokeWidth).coerceAtLeast(0f),
      strokeOpacity = num(a["stroke-opacity"], parent.strokeOpacity).coerceIn(0f, 1f),
      fill = paint(a["fill"], parent.fill),
      fillOpacity = num(a["fill-opacity"], parent.fillOpacity).coerceIn(0f, 1f),
      // `opacity` isn't inherited in SVG but multiplies down the tree, which is equivalent here.
      opacity = parent.opacity * (a["opacity"]?.let { numbers(it).firstOrNull() } ?: 1f).coerceIn(0f, 1f),
      cap =
        when (a["stroke-linecap"]) {
          "round" -> StrokeCap.Round
          "square" -> StrokeCap.Square
          "butt" -> StrokeCap.Butt
          else -> parent.cap
        },
      join =
        when (a["stroke-linejoin"]) {
          "round" -> StrokeJoin.Round
          "bevel" -> StrokeJoin.Bevel
          "miter" -> StrokeJoin.Miter
          else -> parent.join
        },
    )
  }

  private fun shapeFor(d: String, s: Style) =
    SvgShape(
      pathData = d,
      strokeWidth = if (s.stroke) s.strokeWidth else 0f,
      strokeAlpha = s.strokeOpacity * s.opacity,
      fillAlpha = if (s.fill) s.fillOpacity * s.opacity else 0f,
      cap = s.cap,
      join = s.join,
    )

  private fun numbers(s: String): FloatArray =
    numberRegex.findAll(s).map { it.value.toFloat() }.toList().toFloatArray()

  private fun f(v: Float): String = if (v == v.toLong().toFloat()) v.toLong().toString() else v.toString()

  /** Converts a basic shape to equivalent path data; null for non-drawing elements. */
  internal fun toPathData(name: String, a: Map<String, String>): String? {
    fun n(key: String) = a[key]?.let { numbers(it).firstOrNull() } ?: 0f
    return when (name) {
      "path" -> a["d"]
      "circle" -> ellipsePath(n("cx"), n("cy"), n("r"), n("r"))
      "ellipse" -> ellipsePath(n("cx"), n("cy"), n("rx"), n("ry"))
      "rect" -> {
        val x = n("x"); val y = n("y"); val w = n("width"); val h = n("height")
        if (w <= 0f || h <= 0f) null else "M${f(x)} ${f(y)}h${f(w)}v${f(h)}h${f(-w)}Z"
      }
      "line" -> "M${f(n("x1"))} ${f(n("y1"))}L${f(n("x2"))} ${f(n("y2"))}"
      "polyline", "polygon" -> {
        val p = numbers(a["points"] ?: "")
        if (p.size < 4) null
        else buildString {
          append("M${f(p[0])} ${f(p[1])}")
          var i = 2
          while (i + 1 < p.size) { append("L${f(p[i])} ${f(p[i + 1])}"); i += 2 }
          if (name == "polygon") append("Z")
        }
      }
      else -> null
    }
  }

  private fun ellipsePath(cx: Float, cy: Float, rx: Float, ry: Float): String? {
    if (rx <= 0f || ry <= 0f) return null
    // Two half-arcs; a single 360° arc is degenerate in SVG.
    return "M${f(cx - rx)} ${f(cy)}" +
      "a${f(rx)} ${f(ry)} 0 1 0 ${f(2 * rx)} 0" +
      "a${f(rx)} ${f(ry)} 0 1 0 ${f(-2 * rx)} 0Z"
  }
}

/**
 * Builds a Compose vector. Shapes are painted black; draw them with a tint (`ColorFilter.tint`)
 * to get the current ink colour, which preserves each shape's alpha (e.g. the 18% fills).
 */
fun SvgIcon.toImageVector(name: String = "svg", size: Float = 24f): ImageVector =
  ImageVector.Builder(
      name = name,
      defaultWidth = size.dp,
      defaultHeight = size.dp * (height / width),
      viewportWidth = width,
      viewportHeight = height,
    )
    .apply {
      addGroup(translationX = -minX, translationY = -minY)
      for (s in shapes) {
        addPath(
          pathData = addPathNodes(s.pathData),
          fill = if (s.fillAlpha > 0f) SolidColor(Color.Black) else null,
          fillAlpha = s.fillAlpha,
          stroke = if (s.strokeWidth > 0f) SolidColor(Color.Black) else null,
          strokeAlpha = s.strokeAlpha,
          strokeLineWidth = s.strokeWidth,
          strokeLineCap = s.cap,
          strokeLineJoin = s.join,
        )
      }
      clearGroup()
    }
    .build()

fun svgToImageVector(name: String, svg: String): ImageVector = SvgParser.parse(svg).toImageVector(name)
