package app.flashcards.ui.prompts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flashcards.R
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptDefaults
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.ui.components.FlashButton
import app.flashcards.ui.components.FlashButtonStyle
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.SegmentedControl
import app.flashcards.ui.components.Tag
import app.flashcards.ui.components.TopBarTitle
import app.flashcards.ui.components.UnderlineTabs
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType

/** What the prompt editor shows and can do; [PromptsViewModel] supplies it (tests can fake it). */
interface PromptsModel {
  val languages: List<Language>
  val language: Language
  val kind: PromptKind
  val text: TextFieldValue
  val loaded: Boolean
  val custom: Boolean

  fun selectLanguage(l: Language)
  fun selectKind(k: PromptKind)
  fun edit(v: TextFieldValue)
  fun insert(variable: String)
  fun reset()
}

@Composable
fun PromptsScreen(model: PromptsModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
  val c = Flash.colors
  Column(modifier.fillMaxSize().background(c.bg)) {
    FlashTopBar(onBack = onBack, backDescription = stringResource(R.string.back)) {
      TopBarTitle(stringResource(R.string.prompts_title))
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
      Text(stringResource(R.string.prompts_intro), style = FlashType.body(14f, lineHeight = 1.5f), color = c.muted, modifier = Modifier.padding(top = 16.dp))

      val languageLabel = stringResource(R.string.prompts_language)
      val langs = model.languages
      SegmentedControl(
        // Names while they fit, codes beyond three languages.
        langs.map { if (langs.size <= 3) it.endonym.uppercase() else it.tag },
        langs.indexOf(model.language),
        { model.selectLanguage(langs[it]) },
        Modifier.padding(top = 16.dp).semantics { contentDescription = languageLabel },
      )
      val kindLabel = stringResource(R.string.prompts_kind)
      UnderlineTabs(
        PromptKind.entries.map { stringResource(kindName(it)) },
        model.kind.ordinal,
        { model.selectKind(PromptKind.entries[it]) },
        Modifier.padding(top = 10.dp).semantics { contentDescription = kindLabel },
        height = 44.dp,
        textStyle = FlashType.body(12.5f, 600),
        dividers = false,
      )

      val title = stringResource(kindTitle(model.kind), model.language.endonym.uppercase())
      Row(Modifier.padding(top = 16.dp, bottom = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MonoLabel(title, Modifier.weight(1f))
        if (model.custom) Tag(stringResource(R.string.prompts_custom))
        else Tag(stringResource(R.string.prompts_default), borderColor = c.line, textColor = c.muted)
      }
      BasicTextField(
        model.text,
        model::edit,
        enabled = model.loaded,
        textStyle = FlashType.mono(12.5f).copy(color = c.ink, lineHeight = 20.sp),
        cursorBrush = SolidColor(c.ink),
        minLines = 12,
        modifier = Modifier.fillMaxWidth().border(1.dp, c.ink).padding(14.dp).semantics { contentDescription = title },
      )
      Row(Modifier.padding(top = 6.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.prompts_chars, model.text.text.length), style = FlashType.mono(11f), color = c.muted)
        if (model.kind.repliesJson) Text(stringResource(R.string.prompts_json), style = FlashType.mono(11f), color = c.muted)
      }

      MonoLabel(stringResource(R.string.prompts_insert), Modifier.padding(top = 16.dp))
      Variables(model)

      Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FlashButton(
          stringResource(R.string.prompts_reset),
          model::reset,
          Modifier.weight(1f),
          style = FlashButtonStyle.Outline,
          color = c.again,
          enabled = model.custom,
          height = 48.dp,
          textStyle = FlashType.mono(12f, 0.6f),
          contentPadding = PaddingValues(horizontal = 8.dp),
        )
        // Running a prompt needs the AI client (next milestone).
        FlashButton(stringResource(R.string.prompts_test), {}, Modifier.weight(1f), enabled = false, height = 48.dp, textStyle = FlashType.mono(12f, 0.6f))
      }
      Column(Modifier.padding(top = 16.dp).fillMaxWidth().border(1.dp, c.line)) {
        Text(
          stringResource(R.string.prompts_test_off),
          style = FlashType.body(13f, lineHeight = 1.45f),
          color = c.muted,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Variables(model: PromptsModel) {
  val c = Flash.colors
  FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (v in model.kind.variables) {
      val token = PromptDefaults.variable(v)
      val label = stringResource(R.string.prompts_insert_variable, token)
      FlashButton(
        token,
        { model.insert(v) },
        Modifier.semantics { contentDescription = label },
        style = FlashButtonStyle.Outline,
        color = c.ink,
        enabled = model.loaded,
        height = 40.dp,
        textStyle = FlashType.mono(12f),
        contentPadding = PaddingValues(horizontal = 12.dp),
      )
    }
  }
}

private fun kindName(k: PromptKind) =
  when (k) {
    PromptKind.Translate -> R.string.prompts_kind_translate
    PromptKind.Examples -> R.string.prompts_kind_examples
    PromptKind.Details -> R.string.prompts_kind_details
    PromptKind.Chat -> R.string.prompts_kind_chat
    PromptKind.Icon -> R.string.prompts_kind_icon
  }

private fun kindTitle(k: PromptKind) =
  when (k) {
    PromptKind.Translate -> R.string.prompts_label_translate
    PromptKind.Examples -> R.string.prompts_label_examples
    PromptKind.Details -> R.string.prompts_label_details
    PromptKind.Chat -> R.string.prompts_label_chat
    PromptKind.Icon -> R.string.prompts_label_icon
  }
