package app.flashcards.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

/**
 * A confirmation in the app's flat style: ink-bordered box, title, short text, two buttons.
 * [confirmColor] marks destructive actions (e.g. `again` red for delete).
 */
@Composable
fun ConfirmDialog(
  title: String,
  body: String,
  confirmLabel: String,
  dismissLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  confirmColor: Color = Flash.colors.ink,
) {
  val c = Flash.colors
  Dialog(onDismissRequest = onDismiss) {
    Column(Modifier.fillMaxWidth().background(c.bg).border(1.dp, c.ink).padding(20.dp).semantics { paneTitle = title }) {
      Text(title, style = FlashType.display(22f, 600, -0.5f), color = c.ink, modifier = Modifier.semantics { heading() })
      Text(body, style = FlashType.body(14f, lineHeight = 1.5f), color = c.muted, modifier = Modifier.padding(top = 8.dp))
      Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FlashButton(dismissLabel, onDismiss, Modifier.weight(1f), style = FlashButtonStyle.Outline)
        FlashButton(confirmLabel, onConfirm, Modifier.weight(1f), color = confirmColor)
      }
    }
  }
}
