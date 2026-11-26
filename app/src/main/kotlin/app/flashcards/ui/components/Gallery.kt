package app.flashcards.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.flashcards.ui.icons.CardIcon
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.FlashType
import app.flashcards.ui.theme.ThemeMode

/**
 * Every design-system piece on one scrolling page. Temporary start screen until Home exists;
 * also rendered by the screenshot tests for visual review.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComponentGallery(modifier: Modifier = Modifier) {
  val c = Flash.colors
  var filter by remember { mutableIntStateOf(0) }
  var tab by remember { mutableIntStateOf(0) }
  var offline by remember { mutableStateOf(false) }
  var wifi by remember { mutableStateOf(true) }
  var count by remember { mutableIntStateOf(2) }
  var query by remember { mutableStateOf("") }

  Column(modifier.fillMaxSize().background(c.bg)) {
    FlashTopBar(onBack = {}) {
      TopBarTitle("Design system")
      StatusDot("AI ON")
    }
    Column(
      Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Tag("DE·EN")
        Tag("AI · EDITABLE")
        Tag("MATURE", borderColor = c.know, textColor = c.know)
        Tag("NEW", borderColor = c.line, textColor = c.muted)
      }
      Text("Schmetterling", style = FlashType.display(42f, 500, -1.5f, 1.05f))
      MonoLabel("DUE TODAY")

      Row(Modifier.fillMaxWidth().border(1.dp, c.ink).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        FlashIcon(UiIcons.Search, null, size = 18.dp, tint = c.ink)
        Spacer(Modifier.size(10.dp))
        FlashTextField(query, { query = it }, Modifier.weight(1f).height(44.dp), placeholder = "Search front, back or notes")
      }

      SegmentedControl(
        listOf("ALL", "DUE", "NEW", "MATURE"), filter, { filter = it },
        outline = c.line, height = 40.dp, textStyle = FlashType.mono(11f, 0.4f),
      )
      UnderlineTabs(listOf("LIBRARY", "DRAW WITH AI", "FILE"), tab, { tab = it })

      FlashButton("TRANSLATE TO DEUTSCH", {}, Modifier.fillMaxWidth(), icon = UiIcons.Translate)
      FlashButton("TRANSLATING…", {}, Modifier.fillMaxWidth(), loading = true)
      FlashButton("TRANSLATE TO DEUTSCH", {}, Modifier.fillMaxWidth(), enabled = false)
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FlashButton("RESET TO DEFAULT", {}, Modifier.weight(1f), style = FlashButtonStyle.Outline, color = c.again, height = 48.dp)
        FlashButton("+ ADD EXAMPLE", {}, Modifier.weight(1f), style = FlashButtonStyle.Dashed, height = 48.dp)
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text("Offline only", style = FlashType.body(15f, 500))
          Text("Turns every AI button off", style = FlashType.body(12f), color = c.muted)
        }
        FlashSwitch(offline, { offline = it }, "Offline only")
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("AI on Wi‑Fi only", style = FlashType.body(15f, 500), modifier = Modifier.weight(1f))
        FlashSwitch(wifi, { wifi = it }, "AI on Wi-Fi only")
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Examples", style = FlashType.body(15f, 500), modifier = Modifier.weight(1f))
        Stepper(count, { count = (count - 1).coerceAtLeast(1) }, { count = (count + 1).coerceAtMost(4) })
      }
      ProgressLine(0.4f)

      MonoLabel("IMAGE LIBRARY")
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardIcon.entries.forEach { icon ->
          Box(Modifier.size(64.dp).border(1.dp, c.line), contentAlignment = Alignment.Center) {
            FlashIcon(icon.vector, icon.label, size = 40.dp)
          }
        }
      }
      Spacer(Modifier.height(72.dp))
    }
    Row(Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
      ShadowIconButton(UiIcons.Plus, "New card", {})
      Spacer(Modifier.weight(1f))
      ShadowIconButton(UiIcons.Settings, "Settings", {})
    }
  }
}

@Preview(widthDp = 390, heightDp = 1400)
@Composable
private fun GalleryLightPreview() = FlashTheme(ThemeMode.Light) { ComponentGallery() }

@Preview(widthDp = 390, heightDp = 1400)
@Composable
private fun GalleryDarkPreview() = FlashTheme(ThemeMode.Dark) { ComponentGallery() }
