package app.flashcards.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

enum class FlashButtonStyle {
  /** Solid ink block with page-coloured text ("SAVE CARD", "TRANSLATE"). */
  Filled,
  /** 1dp outline in [FlashButton]'s colour ("TEST", "RESET TO DEFAULT"). */
  Outline,
  /** Dashed muted outline, ink text ("+ ADD EXAMPLE"). */
  Dashed,
  /** Bare text ("REMOVE", "NO IMAGE"). */
  Text,
}

/**
 * The design's rectangular button. Disabled buttons switch to a `line` outline with muted text,
 * as in the design's disabled Translate/Save states.
 */
@Composable
fun FlashButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  style: FlashButtonStyle = FlashButtonStyle.Filled,
  enabled: Boolean = true,
  color: Color = Flash.colors.ink,
  height: Dp = 52.dp,
  icon: ImageVector? = null,
  loading: Boolean = false,
  textStyle: TextStyle = FlashType.Button,
  contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
  val c = Flash.colors
  val (bg, fg, border) =
    when {
      !enabled && style != FlashButtonStyle.Text -> Triple(Color.Transparent, c.muted, c.line)
      !enabled -> Triple(Color.Transparent, c.muted, Color.Transparent)
      style == FlashButtonStyle.Filled -> Triple(color, c.bg, color)
      style == FlashButtonStyle.Outline -> Triple(Color.Transparent, color, color)
      style == FlashButtonStyle.Dashed -> Triple(Color.Transparent, color, Color.Transparent)
      else -> Triple(Color.Transparent, color, Color.Transparent)
    }
  val outline =
    when {
      style == FlashButtonStyle.Dashed && enabled -> Modifier.dashedBorder(c.muted)
      border == Color.Transparent -> Modifier
      else -> Modifier.border(1.dp, border)
    }
  Row(
    modifier
      .height(height)
      .background(bg)
      .then(outline)
      .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick)
      .padding(contentPadding),
    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    when {
      loading -> Spinner(color = fg)
      icon != null -> FlashIcon(icon, contentDescription = null, size = 18.dp, tint = fg)
    }
    Text(text, color = fg, style = textStyle, maxLines = 1)
  }
}

/** 52dp square button with a hard offset shadow: the floating New card / Settings buttons. */
@Composable
fun ShadowIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val c = Flash.colors
  Box(
    modifier
      .size(52.dp)
      .hardShadow(c.ink)
      .background(c.bg)
      .border(1.dp, c.ink)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { this.contentDescription = contentDescription },
    contentAlignment = Alignment.Center,
  ) {
    FlashIcon(icon, contentDescription = null, size = 22.dp, tint = c.ink)
  }
}

/** Borderless 44dp touch target with a 22dp icon (back arrows, close). */
@Composable
fun BareIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tint: Color = Flash.colors.ink,
  iconSize: Dp = 22.dp,
  bordered: Boolean = false,
) {
  Box(
    modifier
      .size(44.dp)
      .then(if (bordered) Modifier.border(1.dp, Flash.colors.line) else Modifier)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { this.contentDescription = contentDescription },
    contentAlignment = Alignment.Center,
  ) {
    FlashIcon(icon, contentDescription = null, size = iconSize, tint = tint)
  }
}
