package app.flashcards.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Draws 1dp rules on chosen sides, like the design's `border-top` / `border-left` hairlines. */
fun Modifier.rules(
  color: Color,
  top: Boolean = false,
  bottom: Boolean = false,
  start: Boolean = false,
  end: Boolean = false,
  width: Dp = 1.dp,
): Modifier = drawBehind {
  val w = width.toPx()
  val left = if (layoutDirection == LayoutDirection.Ltr) start else end
  val right = if (layoutDirection == LayoutDirection.Ltr) end else start
  if (top) drawRect(color, Offset.Zero, Size(size.width, w))
  if (bottom) drawRect(color, Offset(0f, size.height - w), Size(size.width, w))
  if (left) drawRect(color, Offset.Zero, Size(w, size.height))
  if (right) drawRect(color, Offset(size.width - w, 0f), Size(w, size.height))
}

/** The design's hard, unblurred offset shadow (`box-shadow: 3px 3px 0 ink`). Apply before `background`. */
fun Modifier.hardShadow(color: Color, offset: Dp = 3.dp): Modifier = drawBehind {
  val o = offset.toPx()
  drawRect(color, Offset(o, o), size)
}

/** A 1dp dashed outline (`border: 1px dashed`). */
fun Modifier.dashedBorder(color: Color, width: Dp = 1.dp, dash: Dp = 3.dp): Modifier = drawBehind {
  val w = width.toPx()
  val d = dash.toPx()
  drawRect(
    color = color,
    topLeft = Offset(w / 2, w / 2),
    size = Size(size.width - w, size.height - w),
    style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(d, d))),
  )
}
