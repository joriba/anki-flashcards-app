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
import androidx.compose.ui.text.style.TextAlign
import app.flashcards.ui.components.rules
import app.flashcards.ui.components.FlashTextField
import app.flashcards.ui.components.aiErrorText
import app.flashcards.ui.components.AiStatusDot
import app.flashcards.data.ai.PromptPreview
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.AiError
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

  val ai: AiStatus
  val sample: String
  val testing: Boolean
  val preview: PromptPreview?
  val testFailure: AiError?

  fun changeSample(v: String)
  fun test()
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
        FlashButton(
          stringResource(R.string.prompts_test),
          model::test,
          Modifier.weight(1f),
          enabled = model.testing || (model.ai == AiStatus.Ready && model.loaded && model.sample.isNotBlank()),
          loading = model.testing,
          height = 48.dp,
          textStyle = FlashType.mono(12f, 0.6f),
        )
      }
      TestPanel(model)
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

/** SAMPLE WORD, then the result of the last test (or why testing is off). */
@Composable
private fun TestPanel(model: PromptsModel) {
  val c = Flash.colors
  Column(Modifier.padding(top = 16.dp).fillMaxWidth().border(1.dp, c.line)) {
    val sampleLabel = stringResource(R.string.prompts_sample)
    Row(
      Modifier.fillMaxWidth().height(44.dp).rules(c.line, bottom = true).padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      MonoLabel(sampleLabel)
      FlashTextField(
        model.sample,
        model::changeSample,
        textStyle = FlashType.body(15f, 500).copy(textAlign = TextAlign.End),
        modifier = Modifier.weight(1f).semantics { contentDescription = sampleLabel },
      )
    }
    val pad = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
    val preview = model.preview
    val failure = model.testFailure
    when {
      failure != null -> Text(aiErrorText(failure), style = FlashType.body(13f, lineHeight = 1.45f), color = c.again, modifier = pad)
      preview != null ->
        Column(pad) {
          MonoLabel(stringResource(R.string.prompts_result))
          if (preview.head.isNotBlank()) {
            Text(preview.head, style = FlashType.display(22f, 500, -0.5f), color = c.ink, modifier = Modifier.padding(top = 4.dp))
          }
          if (preview.body.isNotBlank()) {
            Text(preview.body, style = FlashType.body(13f, lineHeight = 1.45f), color = c.muted, modifier = Modifier.padding(top = 4.dp))
          }
        }
      model.ai != AiStatus.Ready ->
        Column(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(stringResource(R.string.prompts_test_off), style = FlashType.body(13f, lineHeight = 1.45f), color = c.muted)
          AiStatusDot(model.ai)
        }
      else -> Text(stringResource(R.string.prompts_test_hint), style = FlashType.body(13f, lineHeight = 1.45f), color = c.muted, modifier = pad)
    }
  }
}
