package app.flashcards.ui.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flashcards.R
import app.flashcards.domain.browse.CardFilter
import app.flashcards.domain.browse.DueLabel
import app.flashcards.domain.srs.CardPhase
import app.flashcards.ui.components.FlashIcon
import app.flashcards.ui.components.FlashTextField
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.ProgressLine
import app.flashcards.ui.components.SegmentedControl
import app.flashcards.ui.components.ShadowIconButton
import app.flashcards.ui.components.dashedBorder
import app.flashcards.ui.components.CardPicture
import app.flashcards.ui.components.CardPictureView
import app.flashcards.ui.components.rememberCardPicture
import app.flashcards.ui.components.rules
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

data class DeckActions(
  val onBack: () -> Unit = {},
  val onQuery: (String) -> Unit = {},
  val onFilter: (CardFilter) -> Unit = {},
  val onEdit: (cardId: Long) -> Unit = {},
  val onNewCard: () -> Unit = {},
  val onSettings: () -> Unit = {},
)

@Composable
fun DeckScreen(state: DeckUiState, actions: DeckActions, modifier: Modifier = Modifier) {
  val c = Flash.colors
  Box(modifier.fillMaxSize().background(c.bg)) {
    when (state) {
      DeckUiState.Loading, DeckUiState.Missing ->
        FlashTopBar(onBack = actions.onBack, backDescription = stringResource(R.string.back)) {}
      is DeckUiState.Ready -> Ready(state, actions)
    }
    Row(
      Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(84.dp).padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ShadowIconButton(UiIcons.Plus, stringResource(R.string.new_card), actions.onNewCard)
      Spacer(Modifier.weight(1f))
      ShadowIconButton(UiIcons.Settings, stringResource(R.string.settings), actions.onSettings)
    }
  }
}

@Composable
private fun Ready(s: DeckUiState.Ready, actions: DeckActions) {
  val c = Flash.colors
  // The field keeps its own text so typing never waits on the filtered list.
  var query by rememberSaveable { mutableStateOf(s.query) }
  Column(Modifier.fillMaxSize()) {
    FlashTopBar(onBack = actions.onBack, backDescription = stringResource(R.string.back)) {
      Column(Modifier.weight(1f)) {
        Text(
          s.deck.name,
          style = FlashType.display(20f, 600, -0.4f),
          color = c.ink,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.semantics { heading() },
        )
        MonoLabel(pluralStringResource(R.plurals.deck_shown, s.totalCards, s.rows.size, s.totalCards), style = FlashType.mono(10f, 0.6f))
      }
    }

    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
      val searchLabel = stringResource(R.string.deck_search)
      Row(
        Modifier.fillMaxWidth().height(48.dp).border(1.dp, c.ink).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FlashIcon(UiIcons.Search, contentDescription = null, size = 18.dp, tint = c.ink)
        FlashTextField(
          value = query,
          onValueChange = { query = it; actions.onQuery(it) },
          placeholder = stringResource(R.string.deck_search_hint),
          modifier = Modifier.weight(1f).semantics { contentDescription = searchLabel },
          textStyle = FlashType.body(15f),
        )
      }
      val filterLabel = stringResource(R.string.deck_filter)
      SegmentedControl(
        options =
          listOf(R.string.deck_filter_all, R.string.deck_filter_due, R.string.deck_filter_new, R.string.deck_filter_mature)
            .map { stringResource(it) },
        selectedIndex = s.filter.ordinal,
        onSelect = { actions.onFilter(CardFilter.entries[it]) },
        modifier = Modifier.padding(top = 10.dp).semantics { contentDescription = filterLabel },
        outline = c.line,
        height = 40.dp,
        textStyle = FlashType.mono(11f, 0.4f),
      )
    }

    LazyColumn(
      Modifier.weight(1f).padding(top = 8.dp),
      contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp),
    ) {
      if (s.rows.isEmpty()) {
        item {
          Text(
            if (s.query.isBlank()) stringResource(R.string.deck_no_cards) else stringResource(R.string.deck_no_match, s.query.trim()),
            style = FlashType.body(14f),
            color = c.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
          )
        }
      }
      items(s.rows, key = { it.card.id }) { row -> CardRowItem(row, onEdit = { actions.onEdit(row.card.id) }) }
    }
  }
}

@Composable
private fun CardRowItem(row: CardRow, onEdit: () -> Unit) {
  val c = Flash.colors
  val card = row.card
  val picture = rememberCardPicture(card.image)
  val mature = card.phase == CardPhase.Mature
  Row(
    Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(vertical = 12.dp).semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(44.dp).then(if (picture != null) Modifier.border(1.dp, c.ink) else Modifier.dashedBorder(c.line)),
      contentAlignment = Alignment.Center,
    ) {
      when (picture) {
        is CardPicture.Drawing -> CardPictureView(picture, 28.dp)
        is CardPicture.Photo -> CardPictureView(picture, 44.dp)
        null -> {}
      }
    }
    Column(Modifier.weight(1f)) {
      Row(verticalAlignment = Alignment.Bottom) {
        Text(
          card.front,
          style = FlashType.display(18f, 500, -0.4f),
          color = c.ink,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Text(dueText(row.due), style = FlashType.mono(11f), color = if (row.due == DueLabel.Today) c.ink else c.muted, maxLines = 1)
      }
      Text(card.back, style = FlashType.body(13f), color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
      Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          card.phase.label,
          style = FlashType.mono(10f, 0.4f),
          color = if (mature) c.know else c.muted,
          modifier = Modifier.border(1.dp, if (mature) c.know else c.line).padding(horizontal = 5.dp),
        )
        ProgressLine(row.maturity, Modifier.weight(1f))
        val days = card.srs.intervalDays
        Text(
          if (days == 0L) "—" else stringResource(R.string.deck_interval_days, days),
          style = FlashType.mono(10f),
          color = c.muted,
          textAlign = TextAlign.End,
          modifier = Modifier.defaultMinSize(minWidth = 44.dp),
        )
      }
    }
    val editLabel = stringResource(R.string.deck_edit_card, card.front)
    Box(
      Modifier
        .size(44.dp)
        .border(1.dp, c.line)
        .clickable(role = Role.Button, onClick = onEdit)
        .semantics { contentDescription = editLabel },
      contentAlignment = Alignment.Center,
    ) {
      FlashIcon(UiIcons.Edit, contentDescription = null, size = 18.dp, tint = c.ink)
    }
  }
}

@Composable
private fun dueText(due: DueLabel): String =
  when (due) {
    DueLabel.New -> stringResource(R.string.deck_due_new)
    DueLabel.Today -> stringResource(R.string.deck_due_today)
    DueLabel.Tomorrow -> stringResource(R.string.deck_due_tomorrow)
    is DueLabel.InDays -> pluralStringResource(R.plurals.deck_due_days, due.days, due.days)
    is DueLabel.InWeeks -> pluralStringResource(R.plurals.deck_due_weeks, due.weeks, due.weeks)
  }
