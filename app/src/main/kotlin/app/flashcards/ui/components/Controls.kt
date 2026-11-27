package app.flashcards.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

/**
 * Boxed row of mutually exclusive cells; the selected one is filled with ink. Used for the deck
 * filter (ALL/DUE/NEW/MATURE), prompt languages, AI provider, tone and the 7-day picker.
 *
 * [cell] receives the index, whether it's selected, and the colour its content should use.
 */
@Composable
fun SegmentedRow(
  count: Int,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
  outline: Color = Flash.colors.ink,
  divider: Color = outline,
  height: Dp = 44.dp,
  equalWidths: Boolean = true,
  /** Options shown but not choosable (e.g. providers that aren't supported yet) are muted. */
  enabled: (Int) -> Boolean = { true },
  cell: @Composable (index: Int, selected: Boolean, contentColor: Color) -> Unit,
) {
  val c = Flash.colors
  Row(
    modifier
      .height(height)
      .then(if (equalWidths) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max))
      .border(1.dp, outline)
      .selectableGroup()
  ) {
    for (i in 0 until count) {
      val selected = i == selectedIndex
      Box(
        Modifier
          .then(if (equalWidths) Modifier.weight(1f) else Modifier)
          .fillMaxHeight()
          .rules(divider, start = i > 0)
          .background(if (selected) c.ink else Color.Transparent)
          .selectable(selected = selected, enabled = enabled(i), role = Role.Tab, onClick = { onSelect(i) }),
        contentAlignment = Alignment.Center,
      ) {
        cell(i, selected, if (selected) c.bg else if (enabled(i)) c.ink else c.muted)
      }
    }
  }
}

/** [SegmentedRow] with text labels. */
@Composable
fun SegmentedControl(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
  outline: Color = Flash.colors.ink,
  divider: Color = outline,
  height: Dp = 44.dp,
  equalWidths: Boolean = true,
  textStyle: TextStyle = FlashType.mono(12f, 0.4f),
  enabled: (Int) -> Boolean = { true },
) {
  SegmentedRow(options.size, selectedIndex, onSelect, modifier, outline, divider, height, equalWidths, enabled) { i, _, color ->
    Text(
      options[i],
      color = color,
      style = textStyle,
      modifier = if (equalWidths) Modifier else Modifier.padding(horizontal = 12.dp),
      maxLines = 1,
    )
  }
}

/**
 * Tabs marked by a 2dp underline: image-picker sources (centred mono, divided) and prompt kinds
 * (left-aligned sans).
 */
@Composable
fun UnderlineTabs(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
  height: Dp = 48.dp,
  textStyle: TextStyle = FlashType.mono(11f, 0.6f),
  centered: Boolean = true,
  dividers: Boolean = true,
) {
  val c = Flash.colors
  Row(modifier.fillMaxWidth().defaultMinSize(minHeight = height).rules(c.line, bottom = true).selectableGroup()) {
    options.forEachIndexed { i, label ->
      val selected = i == selectedIndex
      Box(
        Modifier
          .weight(1f)
          .height(height)
          .rules(c.line, start = dividers && i > 0)
          .rules(if (selected) c.ink else Color.Transparent, bottom = true, width = 2.dp)
          .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(i) }),
        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
      ) {
        Text(
          label,
          color = if (selected) c.ink else c.muted,
          style = textStyle,
          textAlign = if (centered) TextAlign.Center else TextAlign.Start,
          maxLines = 1,
        )
      }
    }
  }
}

/** Square on/off switch (48×28, 20dp knob). */
@Composable
fun FlashSwitch(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  contentDescription: String,
  modifier: Modifier = Modifier,
) {
  val c = Flash.colors
  val knobX by animateDpAsState(if (checked) 20.dp else 0.dp, label = "knob")
  Box(
    modifier
      .size(width = 48.dp, height = 28.dp)
      .background(if (checked) c.ink else Color.Transparent)
      .border(1.dp, c.ink)
      .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
      .semantics { this.contentDescription = contentDescription }
      .padding(3.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Box(Modifier.offset(x = knobX).size(20.dp).background(if (checked) c.bg else c.ink))
  }
}

/** "− 2 +" counter (example count). */
@Composable
fun Stepper(
  value: Int,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  modifier: Modifier = Modifier,
  decrementLabel: String = "Decrease",
  incrementLabel: String = "Increase",
) {
  val c = Flash.colors
  Row(modifier.border(1.dp, c.line), verticalAlignment = Alignment.CenterVertically) {
    StepperButton("−", decrementLabel, onDecrement)
    Text(
      value.toString(),
      style = FlashType.mono(13f),
      color = c.ink,
      textAlign = TextAlign.Center,
      modifier = Modifier.width(20.dp),
    )
    StepperButton("+", incrementLabel, onIncrement)
  }
}

@Composable
private fun RowScope.StepperButton(symbol: String, label: String, onClick: () -> Unit) {
  Box(
    Modifier
      .size(40.dp)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
  ) {
    Text(symbol, style = FlashType.body(18f), color = Flash.colors.ink)
  }
}
