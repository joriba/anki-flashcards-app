package app.flashcards.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import app.flashcards.R
import app.flashcards.data.DeckOverview
import app.flashcards.ui.components.FlashButton
import app.flashcards.ui.components.FlashIcon
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.ShadowIconButton
import app.flashcards.ui.components.StatusDot
import app.flashcards.ui.components.Tag
import app.flashcards.ui.components.dashedBorder
import app.flashcards.ui.components.rules
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Everything Home can ask the app to do. */
data class HomeActions(
  val onSelectDeck: (Long) -> Unit = {},
  val onNewDeck: () -> Unit = {},
  val onStudy: (deckId: Long) -> Unit = {},
  val onBrowse: (deckId: Long) -> Unit = {},
  val onDay: (deckId: Long, LocalDate) -> Unit = { _, _ -> },
  val onNewCard: (deckId: Long?) -> Unit = {},
  val onSettings: () -> Unit = {},
)

@Composable
fun HomeScreen(
  state: HomeUiState,
  actions: HomeActions,
  modifier: Modifier = Modifier,
  initialMenuOpen: Boolean = false,
) {
  val c = Flash.colors
  var menuOpen by rememberSaveable { mutableStateOf(initialMenuOpen) }
  BackHandler(enabled = menuOpen) { menuOpen = false }

  Column(modifier.fillMaxSize().background(c.bg)) {
    when (state) {
      HomeUiState.Loading -> Unit
      HomeUiState.NoDecks -> NoDecks(actions)
      is HomeUiState.Ready -> {
        DeckHeader(state, menuOpen, onToggle = { menuOpen = !menuOpen })
        Box(Modifier.weight(1f).fillMaxWidth()) {
          ReadyContent(state, actions)
          BottomButtons(onNewCard = { actions.onNewCard(state.selected.deck.id) }, onSettings = actions.onSettings)
          if (menuOpen) {
            DeckMenu(
              state,
              onPick = { id -> menuOpen = false; actions.onSelectDeck(id) },
              onNewDeck = { menuOpen = false; actions.onNewDeck() },
              onDismiss = { menuOpen = false },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DeckHeader(state: HomeUiState.Ready, menuOpen: Boolean, onToggle: () -> Unit) {
  val c = Flash.colors
  val deck = state.selected.deck
  val switchLabel = stringResource(R.string.home_switch_deck)
  Row(
    Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(horizontal = 20.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      Modifier
        .padding(end = 12.dp)
        .weight(1f, fill = false)
        .defaultMinSize(minHeight = 44.dp)
        .clickable(role = Role.Button, onClick = onToggle)
        .semantics {
          contentDescription = "$switchLabel: ${deck.name}"
          stateDescription = if (menuOpen) "expanded" else "collapsed"
        },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Tag(deck.pairTag, style = FlashType.mono(10f))
      Text(
        deck.name,
        style = FlashType.display(22f, 600, -0.6f),
        color = c.ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
      )
      FlashIcon(UiIcons.ChevronDown, contentDescription = null, size = 18.dp, tint = c.ink)
    }
    StatusDot(
      stringResource(if (state.aiOn) R.string.ai_on else R.string.ai_off),
      dotColor = if (state.aiOn) c.know else c.muted,
    )
  }
}

@Composable
private fun ReadyContent(state: HomeUiState.Ready, actions: HomeActions) {
  val c = Flash.colors
  val o = state.selected
  val deckId = o.deck.id
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 84.dp)) {
    // Due / streak panel
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp).fillMaxWidth().border(1.dp, c.line)) {
      Row(Modifier.fillMaxWidth()) {
        BigStat(o.due.total.toString(), stringResource(R.string.home_due_today), Modifier.weight(1f).rules(c.line, end = true))
        BigStat(state.streak.toString(), stringResource(R.string.home_day_streak), Modifier.weight(1f))
      }
      Row(Modifier.fillMaxWidth().rules(c.line, top = true)) {
        MixCell(stringResource(R.string.home_new), o.due.new, Modifier.weight(1f).rules(c.line, end = true), startPadding = 16)
        MixCell(stringResource(R.string.home_learn), o.due.learn, Modifier.weight(1f).rules(c.line, end = true))
        MixCell(stringResource(R.string.home_review), o.due.review, Modifier.weight(1f))
      }
      WeekStrip(state.week, onDay = { actions.onDay(deckId, it) })
    }
    MonoLabel(
      stringResource(R.string.home_tap_a_day),
      Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
      style = FlashType.mono(10f, 0.6f),
    )

    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
      StartButton(o, onStudy = { actions.onStudy(deckId) }, onAddCard = { actions.onNewCard(deckId) })
      Row(
        Modifier
          .padding(top = 10.dp)
          .fillMaxWidth()
          .height(52.dp)
          .border(1.dp, c.line)
          .clickable(role = Role.Button) { actions.onBrowse(deckId) }
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(stringResource(R.string.home_browse_cards, o.totalCards), style = FlashType.mono(12f, 0.6f), color = c.ink, modifier = Modifier.weight(1f))
        Text("→", style = FlashType.mono(12f), color = c.ink)
      }
    }
  }
}

@Composable
private fun BigStat(value: String, label: String, modifier: Modifier) {
  Column(modifier.padding(16.dp).semantics(mergeDescendants = true) {}) {
    Text(value, style = FlashType.display(52f, 500, -2f, lineHeight = 1f), color = Flash.colors.ink)
    MonoLabel(label, Modifier.padding(top = 8.dp))
  }
}

@Composable
private fun MixCell(label: String, count: Int, modifier: Modifier, startPadding: Int = 12) {
  Row(modifier.padding(start = startPadding.dp, end = 12.dp, top = 10.dp, bottom = 10.dp).semantics(mergeDescendants = true) {}) {
    Text(label, style = FlashType.mono(11f, 0.6f), color = Flash.colors.muted)
    Text(" $count", style = FlashType.mono(11f, 0.6f), color = Flash.colors.ink)
  }
}

/** "M 23": narrow weekday + day of month, in the user's locale. */
fun weekLabel(date: LocalDate, locale: Locale): String =
  date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale) + " " + date.dayOfMonth

@Composable
private fun WeekStrip(week: List<WeekBar>, onDay: (LocalDate) -> Unit) {
  val c = Flash.colors
  val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
  val statsFor = stringResource(R.string.home_stats_for, "%s")
  Row(Modifier.fillMaxWidth().rules(c.line, top = true).padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
    for (bar in week) {
      val label = weekLabel(bar.date, locale)
      val longLabel = bar.date.dayOfWeek.getDisplayName(TextStyle.FULL, locale) + " " + bar.date.dayOfMonth
      Column(
        Modifier
          .weight(1f)
          .height(64.dp)
          .clickable(role = Role.Button) { onDay(bar.date) }
          .semantics(mergeDescendants = true) { contentDescription = statsFor.format(longLabel) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
      ) {
        Box(Modifier.height(34.dp).fillMaxWidth(0.6f), contentAlignment = Alignment.BottomCenter) {
          val (color, height) =
            when (bar.kind) {
              DayKind.Past -> c.ink to (34 * bar.fraction).coerceAtLeast(2f)
              DayKind.Today -> c.muted to (34 * bar.fraction).coerceAtLeast(2f)
              DayKind.Future -> c.line to 2f
            }
          Box(Modifier.fillMaxWidth().height(height.dp).background(color))
        }
        val today = bar.kind == DayKind.Today
        Text(
          label,
          style = FlashType.mono(10f),
          color = if (today) c.ink else c.muted,
          modifier = Modifier.rules(if (today) c.ink else Color.Transparent, bottom = true, width = 2.dp).padding(bottom = 2.dp),
        )
      }
    }
  }
}

@Composable
private fun StartButton(o: DeckOverview, onStudy: () -> Unit, onAddCard: () -> Unit) {
  val c = Flash.colors
  val empty = o.totalCards == 0
  val title =
    when {
      empty -> stringResource(R.string.home_add_first_card)
      o.due.total > 0 -> stringResource(R.string.home_start_studying)
      else -> stringResource(R.string.home_keep_studying)
    }
  val note =
    when {
      empty -> stringResource(R.string.home_deck_empty)
      o.due.total > 0 -> pluralStringResource(R.plurals.home_cards_due, o.due.total, o.due.total)
      else -> stringResource(R.string.home_nothing_due)
    }
  Row(
    Modifier
      .fillMaxWidth()
      .height(76.dp)
      .background(c.ink)
      .clickable(role = Role.Button, onClick = if (empty) onAddCard else onStudy)
      .semantics(mergeDescendants = true) {}
      .padding(horizontal = 20.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, style = FlashType.display(22f, 600, -0.5f), color = c.bg)
      Text(note, style = FlashType.mono(11f, 0.6f), color = c.bg, modifier = Modifier.padding(top = 2.dp).alpha(0.75f))
    }
    Text("→", style = FlashType.body(26f), color = c.bg)
  }
}

@Composable
private fun BottomButtons(onNewCard: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
  Box(Modifier.fillMaxSize()) {
    Row(
      modifier.align(Alignment.BottomCenter).fillMaxWidth().height(84.dp).padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ShadowIconButton(UiIcons.Plus, stringResource(R.string.new_card), onNewCard)
      Spacer(Modifier.weight(1f))
      ShadowIconButton(UiIcons.Settings, stringResource(R.string.settings), onSettings)
    }
  }
}

@Composable
private fun DeckMenu(state: HomeUiState.Ready, onPick: (Long) -> Unit, onNewDeck: () -> Unit, onDismiss: () -> Unit) {
  val c = Flash.colors
  val decksLabel = stringResource(R.string.home_decks)
  Box(
    Modifier
      .fillMaxSize()
      .background(c.scrim)
      .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
  ) {
    Column(
      Modifier
        .padding(horizontal = 20.dp)
        .fillMaxWidth()
        .border(1.dp, c.ink)
        .background(c.bg)
        .semantics { contentDescription = decksLabel }
    ) {
      for (o in state.decks) {
        val selected = o.deck.id == state.selected.deck.id
        val fg = if (selected) c.bg else c.ink
        Row(
          Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .background(if (selected) c.ink else Color.Transparent)
            .rules(c.line, bottom = true)
            .clickable(role = Role.Button) { onPick(o.deck.id) }
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Column(Modifier.weight(1f)) {
            Text(o.deck.name, style = FlashType.display(17f, 600, -0.3f), color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
              stringResource(R.string.home_deck_meta, o.due.total, o.totalCards),
              style = FlashType.mono(11f),
              color = fg,
              modifier = Modifier.alpha(0.75f),
            )
          }
          if (selected) Text("✓", style = FlashType.mono(12f), color = fg)
        }
      }
      Row(
        Modifier
          .fillMaxWidth()
          .height(52.dp)
          .clickable(role = Role.Button, onClick = onNewDeck)
          .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FlashIcon(UiIcons.PlusBold, contentDescription = null, size = 16.dp, tint = c.ink)
        Text(stringResource(R.string.home_new_deck), style = FlashType.mono(12f, 0.6f), color = c.ink)
      }
    }
  }
}

@Composable
private fun NoDecks(actions: HomeActions) {
  val c = Flash.colors
  Row(
    Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(horizontal = 20.dp, vertical = 12.dp).height(44.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      stringResource(R.string.app_name),
      style = FlashType.display(22f, 600, -0.6f),
      color = c.ink,
      modifier = Modifier.weight(1f).semantics { heading() },
    )
  }
  Box(Modifier.fillMaxSize()) {
    Column(
      Modifier.padding(20.dp).fillMaxWidth().dashedBorder(c.muted).padding(horizontal = 16.dp, vertical = 24.dp),
    ) {
      Text(stringResource(R.string.home_empty_title), style = FlashType.display(32f, 500, -1f), color = c.ink)
      Text(
        stringResource(R.string.home_empty_body),
        style = FlashType.body(14f, lineHeight = 1.5f),
        color = c.muted,
        modifier = Modifier.padding(top = 10.dp),
      )
      FlashButton(
        stringResource(R.string.home_create_deck),
        onClick = actions.onNewDeck,
        modifier = Modifier.padding(top = 20.dp).fillMaxWidth(),
        icon = UiIcons.PlusBold,
      )
    }
    Row(
      Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(84.dp).padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Spacer(Modifier.weight(1f))
      ShadowIconButton(UiIcons.Settings, stringResource(R.string.settings), actions.onSettings)
    }
  }
}
