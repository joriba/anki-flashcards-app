package app.flashcards.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.flashcards.R
import app.flashcards.data.ai.AiStatus
import app.flashcards.domain.model.Language
import app.flashcards.ui.components.AiStatusDot
import app.flashcards.ui.components.aiErrorText
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.ui.components.BareIconButton
import app.flashcards.ui.components.FlashButton
import app.flashcards.ui.components.FlashButtonStyle
import app.flashcards.ui.components.FlashIcon
import app.flashcards.ui.components.FlashSwitch
import app.flashcards.ui.components.FlashTextField
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.SegmentedControl
import app.flashcards.ui.components.StatusDot
import app.flashcards.ui.components.TopBarTitle
import app.flashcards.ui.components.rules
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.review.Swipe
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

data class SettingsActions(
  val onBack: () -> Unit = {},
  val onSaveKey: (String) -> Unit = {},
  val onRemoveKey: () -> Unit = {},
  val onTestKey: () -> Unit = {},
  val onOfflineOnly: (Boolean) -> Unit = {},
  val onAiWifiOnly: (Boolean) -> Unit = {},
  val onAiAutoGenerate: (Boolean) -> Unit = {},
  val onAiAutoDraw: (Boolean) -> Unit = {},
  val onStudyReverse: (Boolean) -> Unit = {},
  val onPrompts: (Language) -> Unit = {},
)

@Composable
fun SettingsScreen(state: SettingsUiState, actions: SettingsActions, modifier: Modifier = Modifier) {
  val c = Flash.colors
  Column(modifier.fillMaxSize().background(c.bg)) {
    FlashTopBar(onBack = actions.onBack, backDescription = stringResource(R.string.back)) {
      TopBarTitle(stringResource(R.string.settings_title))
    }
    if (state is SettingsUiState.Ready) {
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        AiSection(state, actions)
        Section(R.string.settings_connectivity, top = 20.dp, bottom = 4.dp) {
          SwitchRow(stringResource(R.string.settings_offline_only), stringResource(R.string.settings_offline_only_note), state.offlineOnly, actions.onOfflineOnly, divider = true)
          SwitchRow(stringResource(R.string.settings_wifi_only), stringResource(R.string.settings_wifi_only_note), state.aiWifiOnly, actions.onAiWifiOnly)
        }
        state.deck?.let { deck ->
          Section(R.string.settings_deck, deck.name.uppercase(), top = 20.dp, bottom = 4.dp) {
            SwitchRow(
              stringResource(R.string.settings_reverse, deck.back.endonym, deck.front.endonym),
              stringResource(R.string.settings_reverse_note),
              deck.studyReverse,
              actions.onStudyReverse,
            )
          }
        }
        Section(R.string.settings_prompts, top = 20.dp, bottom = 0.dp) {
          if (state.languages.isEmpty()) {
            Text(stringResource(R.string.settings_no_prompt_languages), style = FlashType.Caption, color = c.muted, modifier = Modifier.padding(bottom = 20.dp))
          }
          state.languages.forEachIndexed { i, l -> PromptRow(l, divider = i > 0) { actions.onPrompts(l.language) } }
        }
        Section(R.string.settings_swipes, top = 20.dp, bottom = 20.dp, titleGap = 12.dp) { SwipeGrid() }
        Column(Modifier.padding(vertical = 20.dp)) {
          SectionTitle(stringResource(R.string.settings_data), Modifier.padding(bottom = 8.dp))
          val cards = pluralStringResource(R.plurals.settings_cards, state.cards, state.cards)
          val decks = pluralStringResource(R.plurals.settings_decks, state.decks, state.decks)
          Text(
            buildAnnotatedString {
              withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = c.ink)) { append(stringResource(R.string.settings_data_stored)) }
              append(" ")
              append(stringResource(R.string.settings_data_counts, cards, decks))
            },
            style = FlashType.body(14f, lineHeight = 1.5f),
            color = c.muted,
          )
        }
      }
    }
  }
}

@Composable
private fun AiSection(s: SettingsUiState.Ready, actions: SettingsActions) {
  val c = Flash.colors
  Section(R.string.settings_ai, top = 20.dp, bottom = 20.dp, titleGap = 14.dp) {
    val providerLabel = stringResource(R.string.settings_provider)
    SegmentedControl(
      listOf(R.string.settings_provider_claude, R.string.settings_provider_openai, R.string.settings_provider_custom).map { stringResource(it) },
      selectedIndex = 0,
      onSelect = {},
      enabled = { it == 0 },
      modifier = Modifier.semantics { contentDescription = providerLabel },
    )
    Text(stringResource(R.string.settings_provider_later), style = FlashType.body(12f, lineHeight = 1.5f), color = c.muted, modifier = Modifier.padding(top = 6.dp))

    MonoLabel(stringResource(R.string.settings_api_key), Modifier.padding(top = 16.dp))
    if (s.keyHint == null) KeyEntry(actions.onSaveKey) else SavedKey(s.keyHint)

    Row(Modifier.padding(top = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      if (s.keyHint == null) {
        StatusDot(stringResource(R.string.settings_no_key), dotColor = c.muted, style = FlashType.mono(12f), modifier = Modifier.weight(1f))
      } else {
        val (status, dot) =
          when (s.keyTest) {
            KeyTest.Works -> stringResource(R.string.settings_key_works) to c.know
            is KeyTest.Failed -> stringResource(R.string.settings_key_failed) to c.again
            else -> stringResource(R.string.settings_key_saved) to c.muted
          }
        StatusDot(status, dotColor = dot, style = FlashType.mono(12f), modifier = Modifier.weight(1f))
        FlashButton(
          stringResource(R.string.settings_test),
          actions.onTestKey,
          style = FlashButtonStyle.Outline,
          enabled = s.ai == AiStatus.Ready && s.keyTest != KeyTest.Running,
          loading = s.keyTest == KeyTest.Running,
          height = 44.dp,
          textStyle = FlashType.mono(12f, 0.4f),
        )
        FlashButton(
          stringResource(R.string.settings_remove),
          actions.onRemoveKey,
          style = FlashButtonStyle.Text,
          color = c.again,
          height = 44.dp,
          textStyle = FlashType.mono(12f, 0.4f),
          contentPadding = PaddingValues(horizontal = 12.dp),
        )
      }
    }
    (s.keyTest as? KeyTest.Failed)?.let {
      Text(aiErrorText(it.error), style = FlashType.body(13f, lineHeight = 1.4f), color = c.again, modifier = Modifier.padding(top = 8.dp))
    }
    if (s.keyHint != null && s.ai != AiStatus.Ready && s.ai != AiStatus.NoKey) AiStatusDot(s.ai, Modifier.padding(top = 8.dp))
    Row(
      Modifier.padding(top = 12.dp).fillMaxWidth().height(48.dp).rules(c.line, top = true),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(stringResource(R.string.settings_model), style = FlashType.body(14f), color = c.ink)
      Text(stringResource(R.string.settings_model_name), style = FlashType.mono(12f), color = c.muted)
    }
    Box(Modifier.rules(c.line, top = true)) {
      SwitchRow(stringResource(R.string.settings_auto_generate), stringResource(R.string.settings_auto_generate_note), s.aiAutoGenerate, actions.onAiAutoGenerate, divider = true)
    }
    SwitchRow(stringResource(R.string.settings_auto_draw), stringResource(R.string.settings_auto_draw_note), s.aiAutoDraw, actions.onAiAutoDraw)
    Text(stringResource(R.string.settings_ai_privacy), style = FlashType.body(12f, lineHeight = 1.5f), color = c.muted)
  }
}

@Composable
private fun KeyEntry(onSave: (String) -> Unit) {
  val c = Flash.colors
  var key by rememberSaveable { mutableStateOf("") }
  var visible by rememberSaveable { mutableStateOf(false) }
  val label = stringResource(R.string.settings_api_key)
  Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      Modifier.weight(1f).height(48.dp).border(1.dp, c.line).padding(start = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FlashTextField(
        key,
        { key = it },
        placeholder = stringResource(R.string.settings_api_key_hint),
        textStyle = FlashType.mono(14f),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        // "Done" on the keyboard saves too.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { if (key.isNotBlank()) { onSave(key); key = "" } }),
        modifier = Modifier.weight(1f).semantics { contentDescription = label },
      )
      BareIconButton(
        UiIcons.Eye,
        stringResource(if (visible) R.string.settings_hide_key else R.string.settings_show_key),
        { visible = !visible },
        tint = c.muted,
        iconSize = 20.dp,
      )
    }
    FlashButton(
      stringResource(R.string.settings_save_key),
      { onSave(key); key = "" },
      enabled = key.isNotBlank(),
      height = 48.dp,
      textStyle = FlashType.mono(12f, 0.4f),
    )
  }
}

@Composable
private fun SavedKey(hint: String) {
  val c = Flash.colors
  Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(48.dp).border(1.dp, c.line).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
    Text(hint, style = FlashType.mono(14f), color = c.ink)
  }
}

@Composable
private fun Section(
  title: Int,
  vararg args: Any,
  top: androidx.compose.ui.unit.Dp,
  bottom: androidx.compose.ui.unit.Dp,
  titleGap: androidx.compose.ui.unit.Dp = 6.dp,
  content: @Composable ColumnScope.() -> Unit,
) {
  val c = Flash.colors
  Column(Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(top = top, bottom = bottom)) {
    SectionTitle(stringResource(title, *args), Modifier.padding(bottom = titleGap))
    content()
  }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
  MonoLabel(text, modifier.semantics { heading() })
}

@Composable
private fun SwitchRow(title: String, note: String, checked: Boolean, onChange: (Boolean) -> Unit, divider: Boolean = false) {
  val c = Flash.colors
  Row(
    Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).then(if (divider) Modifier.rules(c.line, bottom = true) else Modifier).padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, style = FlashType.body(15f, 500), color = c.ink)
      Text(note, style = FlashType.body(12f, lineHeight = 1.4f), color = c.muted)
    }
    FlashSwitch(checked, onChange, contentDescription = title)
  }
}

@Composable
private fun PromptRow(l: PromptLanguage, divider: Boolean, onClick: () -> Unit) {
  val c = Flash.colors
  val total = PromptKind.entries.size
  Row(
    Modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = 60.dp)
      .rules(if (divider) c.line else androidx.compose.ui.graphics.Color.Transparent, top = true)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Text(l.language.endonym, style = FlashType.body(15f, 500), color = c.ink)
      Text(
        if (l.custom > 0) pluralStringResource(R.plurals.settings_prompts_custom, l.custom, total, l.custom)
        else stringResource(R.string.settings_prompts_default, total),
        style = FlashType.mono(11f),
        color = c.muted,
      )
    }
    FlashIcon(UiIcons.ChevronRight, contentDescription = null, size = 18.dp, tint = c.ink)
  }
}

@Composable
private fun SwipeGrid() {
  val c = Flash.colors
  val names =
    mapOf(
      Swipe.Right to R.string.review_grade_know,
      Swipe.Left to R.string.review_grade_again,
      Swipe.Up to R.string.review_grade_hard,
      Swipe.Down to R.string.review_grade_easy,
    )
  Column(Modifier.fillMaxWidth().border(1.dp, c.line)) {
    listOf(Swipe.Right to Swipe.Left, Swipe.Up to Swipe.Down).forEachIndexed { row, (a, b) ->
      Row(Modifier.fillMaxWidth().then(if (row == 0) Modifier.rules(c.line, bottom = true) else Modifier)) {
        for ((i, swipe) in listOf(a, b).withIndex()) {
          Row(
            Modifier.weight(1f).height(48.dp).then(if (i == 0) Modifier.rules(c.line, end = true) else Modifier).padding(horizontal = 14.dp).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(swipe.glyph, style = FlashType.body(18f), color = swipe.color(c))
            Text(stringResource(names.getValue(swipe)), style = FlashType.body(14f, 600), color = c.ink)
          }
        }
      }
    }
  }
}
