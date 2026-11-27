package app.flashcards.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

/**
 * Screen header: optional back arrow, then [content], over a bottom hairline.
 * Matches the design's `padding: 12px 20px 12px 8px` header row.
 */
@Composable
fun FlashTopBar(
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
  backDescription: String = "Back",
  endPadding: Dp = 20.dp,
  content: @Composable RowScope.() -> Unit,
) {
  Row(
    modifier
      .fillMaxWidth()
      .rules(Flash.colors.line, bottom = true)
      .padding(start = if (onBack != null) 8.dp else 20.dp, end = endPadding, top = 12.dp, bottom = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (onBack != null) BareIconButton(UiIcons.Back, backDescription, onBack)
    content()
  }
}

/** The standard screen title inside a [FlashTopBar]. */
@Composable
fun RowScope.TopBarTitle(text: String, modifier: Modifier = Modifier) {
  Text(
    text,
    style = FlashType.ScreenTitle,
    color = Flash.colors.ink,
    modifier = modifier.weight(1f).semantics { heading() },
    maxLines = 1,
  )
}

/**
 * Borderless text input in the design's style (fields sit inside boxed rows the screen draws).
 * Shows [placeholder] in muted colour while empty.
 */
@Composable
fun FlashTextField(
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  placeholder: String = "",
  textStyle: TextStyle = FlashType.Body,
  singleLine: Boolean = true,
  minLines: Int = 1,
  readOnly: Boolean = false,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
  val c = Flash.colors
  BasicTextField(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier,
    // Ink unless the style asks for a colour (e.g. muted example translations).
    textStyle = if (textStyle.color.isSpecified) textStyle else textStyle.copy(color = c.ink),
    singleLine = singleLine,
    minLines = minLines,
    readOnly = readOnly,
    cursorBrush = SolidColor(c.ink),
    visualTransformation = visualTransformation,
    keyboardOptions = keyboardOptions,
    keyboardActions = keyboardActions,
    decorationBox = { inner ->
      Box(contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty() && placeholder.isNotEmpty()) {
          Text(placeholder, style = textStyle, color = c.muted, maxLines = if (singleLine) 1 else Int.MAX_VALUE)
        }
        inner()
      }
    },
  )
}
