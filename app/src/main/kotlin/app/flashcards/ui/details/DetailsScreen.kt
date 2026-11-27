package app.flashcards.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.flashcards.R
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.domain.model.FrontParts
import app.flashcards.ui.components.FlashButton
import app.flashcards.ui.components.FlashButtonStyle
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.Tag
import app.flashcards.ui.components.TopBarTitle
import app.flashcards.ui.components.rules
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

data class DetailsActions(val onBack: () -> Unit = {}, val onEdit: (cardId: Long) -> Unit = {})

@Composable
fun DetailsScreen(state: DetailsUiState, actions: DetailsActions, modifier: Modifier = Modifier) {
  val c = Flash.colors
  Column(modifier.fillMaxSize().background(c.bg)) {
    FlashTopBar(onBack = actions.onBack, backDescription = stringResource(R.string.details_back), endPadding = 8.dp) {
      TopBarTitle(stringResource(R.string.details_title))
      if (state is DetailsUiState.Ready) {
        FlashButton(
          "✎ " + stringResource(R.string.details_edit),
          { actions.onEdit(state.card.id) },
          style = FlashButtonStyle.Text,
          height = 44.dp,
          textStyle = FlashType.mono(12f, 0.6f),
          contentPadding = PaddingValues(horizontal = 12.dp),
        )
      }
    }
    if (state is DetailsUiState.Ready) Ready(state)
  }
}

@Composable
private fun ColumnScope.Ready(s: DetailsUiState.Ready) {
  val c = Flash.colors
  val card = s.card
  val parts = FrontParts.of(card.front, s.deck.front)
  Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
    // The word
    Column(Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 18.dp)) {
      if (parts.article.isNotEmpty()) Text(parts.article, style = FlashType.mono(13f), color = c.muted)
      Text(parts.word, style = FlashType.display(40f, 500, -1.5f), color = c.ink, modifier = Modifier.semantics { heading() })
      Text(
        buildAnnotatedString {
          if (card.pronunciation.isNotBlank()) append(card.pronunciation + " · ")
          withStyle(SpanStyle(color = c.ink)) { append(card.back) }
        },
        style = FlashType.mono(12f),
        color = c.muted,
        modifier = Modifier.padding(top = 6.dp),
      )
    }

    val origin =
      when (card.detailsOrigin) {
        DetailsOrigin.Ai -> R.string.details_by_ai
        DetailsOrigin.AiEdited -> R.string.details_by_ai_edited
        DetailsOrigin.User -> R.string.details_by_you
        DetailsOrigin.None -> null
      }
    if (origin != null && s.sections.isNotEmpty()) {
      Row(
        Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        MonoLabel(stringResource(origin), style = FlashType.mono(10f, 0.8f))
        if (card.detailsOrigin != DetailsOrigin.User) Tag(stringResource(R.string.details_ai_tag))
      }
    }

    if (s.sections.isEmpty()) {
      Text(
        stringResource(R.string.details_empty),
        style = FlashType.body(15f, lineHeight = 1.5f),
        color = c.muted,
        modifier = Modifier.padding(20.dp),
      )
    }
    for (section in s.sections) {
      Column(Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(horizontal = 20.dp, vertical = 16.dp)) {
        section.label?.let { MonoLabel(it.uppercase(), Modifier.padding(bottom = 6.dp).semantics { heading() }) }
        Text(section.text, style = FlashType.body(15f, lineHeight = 1.5f), color = c.ink)
      }
    }
  }
  // AI arrives in a later milestone: the design's buttons are shown, but off.
  Row(
    Modifier.fillMaxWidth().rules(c.line, top = true).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    FlashButton(stringResource(R.string.details_regenerate), {}, Modifier.weight(1f), style = FlashButtonStyle.Outline, enabled = false)
    FlashButton(stringResource(R.string.details_ask_ai), {}, Modifier.weight(1f), enabled = false)
  }
}
