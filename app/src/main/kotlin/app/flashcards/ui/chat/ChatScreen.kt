package app.flashcards.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flashcards.R
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.AiMessage
import app.flashcards.data.ai.AiStatus
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Deck
import app.flashcards.ui.components.AiStatusDot
import app.flashcards.ui.components.FlashButton
import app.flashcards.ui.components.FlashButtonStyle
import app.flashcards.ui.components.FlashIcon
import app.flashcards.ui.components.FlashTextField
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.Spinner
import app.flashcards.ui.components.Tag
import app.flashcards.ui.components.TopBarTitle
import app.flashcards.ui.components.aiErrorText
import app.flashcards.ui.components.rules
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

/** What the chat screen shows and can do; [ChatViewModel] supplies it (tests can fake it). */
interface ChatModel {
  val deck: Deck?
  val card: Card?
  val messages: List<AiMessage>
  val draft: String
  val busy: Boolean
  val failure: AiError?
  val ai: AiStatus

  fun changeDraft(v: String)
  fun send(text: String = draft)
}

@Composable
fun ChatScreen(model: ChatModel, onBack: () -> Unit, onCard: (Long) -> Unit, modifier: Modifier = Modifier) {
  val c = Flash.colors
  Column(modifier.fillMaxSize().background(c.bg)) {
    FlashTopBar(onBack = onBack, backDescription = stringResource(R.string.chat_back)) {
      TopBarTitle(stringResource(R.string.chat_title))
      AiStatusDot(model.ai)
    }
    val card = model.card
    val deck = model.deck
    if (card == null || deck == null) return@Column
    CardStrip(card, deck, onCard)
    Messages(model, Modifier.weight(1f))
    Composer(model)
  }
}

/** The card being discussed, with a link to its details. */
@Composable
private fun CardStrip(card: Card, deck: Deck, onCard: (Long) -> Unit) {
  val c = Flash.colors
  Row(
    Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(horizontal = 20.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Tag(deck.front.tag, style = FlashType.mono(11f))
    Column(Modifier.weight(1f)) {
      Text(card.front, style = FlashType.display(18f, 500, -0.4f), color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(
        stringResource(R.string.chat_card_note, card.back),
        style = FlashType.body(13f),
        color = c.muted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Text(
      stringResource(R.string.chat_card),
      style = FlashType.mono(11f).copy(textDecoration = TextDecoration.Underline),
      color = c.ink,
      modifier = Modifier.clickable(role = Role.Button) { onCard(card.id) }.padding(vertical = 8.dp),
    )
  }
}

@Composable
private fun Messages(model: ChatModel, modifier: Modifier) {
  val c = Flash.colors
  val list = rememberLazyListState()
  val count = model.messages.size + if (model.busy) 1 else 0
  // Keep the newest message in view.
  LaunchedEffect(count) { if (count > 0) list.animateScrollToItem(count - 1) }
  LazyColumn(
    modifier.fillMaxWidth(),
    state = list,
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    if (count == 0) {
      item { Text(stringResource(R.string.chat_empty), style = FlashType.body(14f, lineHeight = 1.5f), color = c.muted) }
    }
    itemsIndexed(model.messages) { _, m -> Message(m) }
    if (model.busy) {
      item {
        Row(Modifier.padding(end = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Spinner(color = c.muted, size = 14.dp)
          MonoLabel(stringResource(R.string.chat_thinking))
        }
      }
    }
  }
}

@Composable
private fun Message(m: AiMessage) {
  val c = Flash.colors
  val who = stringResource(if (m.fromUser) R.string.chat_you else R.string.chat_claude)
  val box =
    if (m.fromUser) Modifier.padding(start = 48.dp).fillMaxWidth().border(1.dp, c.ink).padding(horizontal = 12.dp, vertical = 10.dp)
    else Modifier.padding(end = 24.dp).fillMaxWidth()
  Column(box.semantics(mergeDescendants = true) {}) {
    MonoLabel(who)
    Text(m.text, style = FlashType.body(15f, lineHeight = 1.5f), color = c.ink, modifier = Modifier.padding(top = 4.dp))
  }
}

/** Quick questions, why the last one failed, and the message field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Composer(model: ChatModel) {
  val c = Flash.colors
  val ready = model.ai == AiStatus.Ready
  val canSend = ready && !model.busy
  Column(Modifier.fillMaxWidth().rules(c.line, top = true).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      for (q in listOf(R.string.chat_quick_mnemonic, R.string.chat_quick_quiz, R.string.chat_quick_sentence)) {
        val text = stringResource(q)
        FlashButton(
          text,
          { model.send(text) },
          style = FlashButtonStyle.Outline,
          color = c.ink,
          enabled = canSend,
          height = 40.dp,
          textStyle = FlashType.body(13f),
          contentPadding = PaddingValues(horizontal = 12.dp),
        )
      }
    }
    model.failure?.let {
      Text(aiErrorText(it), style = FlashType.body(13f, lineHeight = 1.4f), color = c.again, modifier = Modifier.padding(top = 10.dp))
    }
    val label = stringResource(R.string.chat_message)
    val send = stringResource(R.string.chat_send)
    Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(52.dp)) {
      FlashTextField(
        model.draft,
        model::changeDraft,
        placeholder = stringResource(R.string.chat_hint),
        textStyle = FlashType.body(15f),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (canSend) model.send() }),
        modifier = Modifier.weight(1f).height(52.dp).border(1.dp, c.ink).padding(horizontal = 14.dp).semantics { contentDescription = label },
      )
      val on = canSend && model.draft.isNotBlank()
      Box(
        Modifier.size(52.dp)
          .background(if (on) c.ink else c.bg)
          .border(1.dp, if (on) c.ink else c.line)
          .clickable(enabled = on, role = Role.Button, onClickLabel = send) { model.send() }
          .semantics { contentDescription = send },
        contentAlignment = Alignment.Center,
      ) {
        FlashIcon(UiIcons.Send, contentDescription = null, size = 20.dp, tint = if (on) c.bg else c.muted)
      }
    }
  }
}
