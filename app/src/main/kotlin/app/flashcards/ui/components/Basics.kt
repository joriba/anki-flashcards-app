package app.flashcards.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

/** Draws a line icon tinted with [tint] (default: current content colour). */
@Composable
fun FlashIcon(
  vector: ImageVector,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  size: Dp = 24.dp,
  tint: Color = LocalContentColor.current,
) {
  Image(
    painter = rememberVectorPainter(vector),
    contentDescription = contentDescription,
    modifier = modifier.size(size),
    colorFilter = ColorFilter.tint(tint),
  )
}

/** Monospace caption such as "DUE TODAY" or "API KEY". */
@Composable
fun MonoLabel(
  text: String,
  modifier: Modifier = Modifier,
  color: Color = Flash.colors.muted,
  style: TextStyle = FlashType.Label,
) {
  Text(text, modifier = modifier, color = color, style = style)
}

/** Small boxed tag: language codes ("DE·EN"), "AI · EDITABLE", card states. */
@Composable
fun Tag(
  text: String,
  modifier: Modifier = Modifier,
  borderColor: Color = Flash.colors.ink,
  textColor: Color = Flash.colors.ink,
  style: TextStyle = FlashType.Micro,
) {
  Text(
    text,
    modifier = modifier.border(1.dp, borderColor).padding(horizontal = 6.dp, vertical = 1.dp),
    color = textColor,
    style = style,
  )
}

/** A 7dp square status light followed by a mono label ("AI ON", "ONLINE · CLAUDE"). */
@Composable
fun StatusDot(
  text: String,
  modifier: Modifier = Modifier,
  dotColor: Color = Flash.colors.know,
  textColor: Color = Flash.colors.muted,
  style: TextStyle = FlashType.mono(10f, 0.4f),
) {
  Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(7.dp).background(dotColor))
    Text(text, color = textColor, style = style)
  }
}

/** Thin progress bar (2dp track in `line`, fill in [color]). */
@Composable
fun ProgressLine(
  fraction: Float,
  modifier: Modifier = Modifier,
  color: Color = Flash.colors.ink,
  track: Color = Flash.colors.line,
  thickness: Dp = 2.dp,
) {
  val f = fraction.coerceIn(0f, 1f)
  Box(
    modifier
      .fillMaxWidth()
      .height(thickness)
      .background(track)
      .semantics { progressBarRangeInfo = ProgressBarRangeInfo(f, 0f..1f) }
  ) {
    Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(color))
  }
}

/** The design's loading indicator: a quarter arc spinning every 0.9s. */
@Composable
fun Spinner(modifier: Modifier = Modifier, size: Dp = 18.dp, color: Color = LocalContentColor.current) {
  val t = rememberInfiniteTransition(label = "spinner")
  val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "angle")
  Canvas(modifier.size(size).rotate(angle)) {
    // Arc "M12 3a9 9 0 019 9" on a 24 grid, stroke 2.5.
    val u = this.size.width / 24f
    drawArc(
      color = color,
      startAngle = -90f,
      sweepAngle = 90f,
      useCenter = false,
      topLeft = Offset(3 * u, 3 * u),
      size = Size(18 * u, 18 * u),
      style = Stroke(width = 2.5f * u, cap = StrokeCap.Square),
    )
  }
}
