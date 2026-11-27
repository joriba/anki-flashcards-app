package app.flashcards.ui.editor

import androidx.activity.compose.BackHandler
import app.flashcards.ui.components.Spinner
import app.flashcards.ui.components.Stepper
import app.flashcards.ui.components.SegmentedControl
import app.flashcards.ui.components.aiErrorText
import app.flashcards.ui.components.AiStatusDot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextDecoration
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.AiError
import app.flashcards.data.ai.IconDrawing
import app.flashcards.ui.components.FlashIcon
import app.flashcards.data.ai.Tone
import app.flashcards.domain.model.Language
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.flashcards.R
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Pronunciation
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.domain.model.Example
import app.flashcards.ui.components.BareIconButton
import app.flashcards.ui.components.CardPicture
import app.flashcards.ui.components.CardPictureView
import app.flashcards.ui.components.ConfirmDialog
import app.flashcards.ui.components.FlashButton
import app.flashcards.ui.components.FlashButtonStyle
import app.flashcards.ui.components.FlashTextField
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.StatusDot
import app.flashcards.ui.components.Tag
import app.flashcards.ui.components.TopBarTitle
import app.flashcards.ui.components.dashedBorder
import app.flashcards.ui.components.rememberCardPicture
import app.flashcards.ui.components.rules
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType
import java.io.InputStream

/** What the editor screen shows and can do; the view model supplies it (tests can fake it). */
interface CardEditorModel {
  val isNew: Boolean
  val deck: Deck?
  val loaded: Boolean
  val draft: CardDraft
  val busy: Boolean
  val lastSaved: String?
  val hasChanges: Boolean
  val canSave: Boolean

  fun setFront(v: String)
  fun setBack(v: String)
  fun setNotes(v: String)
  fun setPronunciation(v: String)
  fun setImage(image: CardImage?)
  fun setDetails(v: String)
  fun addExample()
  fun setExample(index: Int, example: Example)
  fun removeExample(index: Int)
  fun importPhoto(open: () -> InputStream, done: (CardImage.Photo?) -> Unit)
  fun save(addAnother: Boolean = false)
  fun delete()

  // AI
  val ai: AiStatus
  val running: Set<AiTask>
  val translating: Side?
  val aiFailures: Map<AiTask, AiError>
  val aiFilled: Side?
  val alternatives: List<String>
  val undoSide: Side?
  val tone: Tone
  val exampleCount: Int

  val drawings: List<IconDrawing>

  fun drawIcons(description: String)
  fun translate(into: Side)
  fun undoTranslate()
  fun pickAlternative(text: String)
  fun chooseTone(t: Tone)
  fun changeExampleCount(n: Int)
  fun generateExamples()
  fun generateDetails()
}

@Composable
fun CardEditorScreen(
  model: CardEditorModel,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  initialPicker: Boolean = false,
  /** Opens the prompt behind an AI button, for the given language. */
  onEditPrompt: (Language, PromptKind) -> Unit = { _, _ -> },
) {
  val c = Flash.colors
  var picking by rememberSaveable { mutableStateOf(initialPicker) }
  var confirmDelete by rememberSaveable { mutableStateOf(false) }
  var confirmDiscard by rememberSaveable { mutableStateOf(false) }
  val close = { if (model.hasChanges) confirmDiscard = true else onClose() }
  BackHandler(enabled = !picking) { close() }

  val deck = model.deck
  Box(modifier.fillMaxSize().background(c.bg)) {
    // Stays composed under the picker (keeping scroll and typing), but out of reach.
    Column(Modifier.fillMaxSize().then(if (picking) Modifier.clearAndSetSemantics {} else Modifier)) {
      FlashTopBar(onBack = close, backDescription = stringResource(R.string.editor_close)) {
        TopBarTitle(stringResource(if (model.isNew) R.string.editor_new_title else R.string.editor_edit_title))
        if (deck != null) {
          Text(
            "${deck.front.tag} ⇄ ${deck.back.tag}",
            style = FlashType.mono(11f, 0.4f),
            color = c.ink,
            modifier = Modifier.border(1.dp, c.line).padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
      if (deck != null && model.loaded) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp)) {
          Fields(model, deck, onChooseImage = { picking = true }, onEditPrompt = onEditPrompt)
        }
        BottomBar(model, onDelete = { confirmDelete = true })
      }
    }

    if (picking && deck != null) {
      ImagePicker(
        front = model.draft.front,
        back = model.draft.back,
        deck = deck,
        current = model.draft.image,
        importPhoto = model::importPhoto,
        onUse = { model.setImage(it); picking = false },
        onClose = { picking = false },
        ai =
          PickerAi(
            status = model.ai,
            drawings = model.drawings,
            drawing = AiTask.Draw in model.running,
            failure = model.aiFailures[AiTask.Draw],
            canDraw = model.draft.front.isNotBlank(),
            draw = model::drawIcons,
            editPrompt = { onEditPrompt(deck.front, PromptKind.Icon) },
          ),
      )
    }
  }

  if (confirmDelete) {
    ConfirmDialog(
      title = stringResource(R.string.editor_delete_title),
      body = stringResource(R.string.editor_delete_body, model.draft.front.trim()),
      confirmLabel = stringResource(R.string.editor_delete_confirm),
      dismissLabel = stringResource(R.string.cancel),
      onConfirm = { confirmDelete = false; model.delete() },
      onDismiss = { confirmDelete = false },
      confirmColor = c.again,
    )
  }
  if (confirmDiscard) {
    ConfirmDialog(
      title = stringResource(R.string.editor_discard_title),
      body = stringResource(R.string.editor_discard_body),
      confirmLabel = stringResource(R.string.editor_discard_confirm),
      dismissLabel = stringResource(R.string.editor_keep_editing),
      onConfirm = { confirmDiscard = false; onClose() },
      onDismiss = { confirmDiscard = false },
      confirmColor = c.again,
    )
  }
}

@Composable
private fun ColumnScope.Fields(model: CardEditorModel, deck: Deck, onChooseImage: () -> Unit, onEditPrompt: (Language, PromptKind) -> Unit) {
  val c = Flash.colors
  val d = model.draft
  val frontName = deck.front.endonym
  val backName = deck.back.endonym

  model.lastSaved?.let {
    Text(
      stringResource(R.string.editor_saved_next, it),
      style = FlashType.mono(11f, 0.6f),
      color = c.know,
      modifier = Modifier.padding(bottom = 12.dp),
    )
  }

  // Front (the language being learnt) and back, each with a button that translates it into the
  // other side, so a word can go back and forth (e.g. romaji → English → Japanese script).
  val aiReady = model.ai == AiStatus.Ready
  TranslatableField(model, Side.Front, d.front, model::setFront, frontName, backName)

  Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FailureText(model, AiTask.Translate)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      AiStatusDot(model.ai)
      Text("/", style = FlashType.mono(11f), color = c.muted)
      // Translating into the language being learnt is the prompt that does the most (article, IPA).
      EditPromptLink { onEditPrompt(deck.front, PromptKind.Translate) }
    }
  }

  TranslatableField(model, Side.Back, d.back, model::setBack, backName, frontName)
  // Rows joined under the back box: each moves up one more border width so the lines overlap.
  InlineField(stringResource(R.string.editor_notes), d.notes, model::setNotes, stringResource(R.string.editor_notes_hint), Modifier.offset(y = (-1).dp))
  // The pronunciation of the front: IPA, or the kana reading for Japanese.
  val (pronLabel, pronHint) =
    when (deck.front.pronunciation) {
      Pronunciation.Ipa -> R.string.editor_ipa to R.string.editor_ipa_hint
      Pronunciation.Kana -> R.string.editor_reading to R.string.editor_reading_hint
    }
  InlineField(stringResource(pronLabel), d.pronunciation, model::setPronunciation, stringResource(pronHint), Modifier.offset(y = (-2).dp))
  ImageRow(d.image, AiTask.Image in model.running, onChoose = onChooseImage, onRemove = { model.setImage(null) }, Modifier.offset(y = (-3).dp))
  FailureText(model, AiTask.Image, Modifier.padding(top = 4.dp))

  // Examples
  SectionHeader(stringResource(R.string.editor_examples)) { onEditPrompt(deck.front, PromptKind.Examples) }
  val canGenerate = { task: AiTask -> aiReady && task !in model.running && d.front.isNotBlank() }
  ExampleOptions(model)
  FailureText(model, AiTask.Examples, Modifier.padding(top = 8.dp))
  if (AiTask.Examples in model.running) {
    Working(pluralStringResource(R.plurals.editor_writing_examples, model.exampleCount, model.exampleCount), 120.dp)
  } else if (d.examples.isEmpty()) {
    Column(
      Modifier.padding(top = 12.dp).fillMaxWidth().dashedBorder(c.muted).padding(horizontal = 16.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        stringResource(R.string.editor_examples_empty),
        style = FlashType.body(14f, lineHeight = 1.4f),
        color = c.muted,
        textAlign = TextAlign.Center,
      )
      Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FlashButton(stringResource(R.string.editor_generate_ai), model::generateExamples, enabled = canGenerate(AiTask.Examples), height = 44.dp)
        FlashButton(stringResource(R.string.editor_write_own), model::addExample, style = FlashButtonStyle.Outline, height = 44.dp)
      }
    }
  } else {
    Column(Modifier.padding(top = 4.dp)) {
      d.examples.forEachIndexed { i, ex ->
        val textLabel = stringResource(R.string.editor_example_text, frontName)
        val translationLabel = stringResource(R.string.editor_example_translation, backName)
        Row(Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(vertical = 12.dp)) {
          Column(Modifier.weight(1f)) {
            FlashTextField(
              ex.text,
              { model.setExample(i, ex.copy(text = it)) },
              singleLine = false,
              textStyle = FlashType.body(15f, 500, lineHeight = 1.35f),
              modifier = Modifier.fillMaxWidth().semantics { contentDescription = textLabel },
            )
            FlashTextField(
              ex.translation,
              { model.setExample(i, ex.copy(translation = it)) },
              singleLine = false,
              textStyle = FlashType.body(13f, lineHeight = 1.35f).copy(color = c.muted),
              modifier = Modifier.fillMaxWidth().padding(top = 2.dp).semantics { contentDescription = translationLabel },
            )
          }
          BareIconButton(
            UiIcons.Close,
            stringResource(R.string.editor_remove_example),
            { model.removeExample(i) },
            modifier = Modifier.offset(x = 10.dp, y = (-8).dp),
            iconSize = 16.dp,
            tint = c.muted,
          )
        }
      }
      Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FlashButton(stringResource(R.string.editor_add_example), model::addExample, Modifier.weight(1f), style = FlashButtonStyle.Dashed, height = 44.dp)
        FlashButton(stringResource(R.string.details_regenerate), model::generateExamples, Modifier.weight(1f), style = FlashButtonStyle.Outline, enabled = canGenerate(AiTask.Examples), height = 44.dp)
      }
    }
  }

  // Details
  SectionHeader(stringResource(R.string.editor_details)) { onEditPrompt(deck.front, PromptKind.Details) }
  Text(stringResource(R.string.editor_details_intro), style = FlashType.Caption, color = c.muted, modifier = Modifier.padding(top = 8.dp))
  val detailsLabel = stringResource(R.string.editor_details_label)
  if (AiTask.Details in model.running) Working(stringResource(R.string.editor_writing_details), 140.dp)
  else BoxedField(
    detailsLabel,
    Modifier.padding(top = 12.dp),
    aiTag = d.detailsOrigin == DetailsOrigin.Ai && d.details.isNotBlank(),
  ) {
    FlashTextField(
      d.details,
      model::setDetails,
      placeholder = stringResource(R.string.editor_details_hint),
      singleLine = false,
      minLines = 9,
      textStyle = FlashType.body(14f, lineHeight = 1.5f),
      modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { contentDescription = detailsLabel },
    )
  }
  FailureText(model, AiTask.Details, Modifier.padding(top = 8.dp))
  FlashButton(
    stringResource(if (d.details.isNotBlank() && d.detailsOrigin != DetailsOrigin.User) R.string.editor_regenerate_ai else R.string.editor_generate_ai),
    model::generateDetails,
    Modifier.padding(top = 12.dp).fillMaxWidth(),
    style = FlashButtonStyle.Outline,
    enabled = canGenerate(AiTask.Details),
    height = 48.dp,
  )
}

/**
 * The front or back box: the text, a button translating the other side into it, UNDO after a
 * translation replaced text, and the other translations.
 */
@Composable
private fun TranslatableField(model: CardEditorModel, side: Side, value: String, onChange: (String) -> Unit, name: String, otherName: String) {
  val c = Flash.colors
  val label = stringResource(if (side == Side.Front) R.string.editor_front_label else R.string.editor_back_label, name.uppercase())
  BoxedField(label, aiTag = model.aiFilled == side) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      FlashTextField(
        value,
        onChange,
        placeholder = stringResource(if (side == Side.Front) R.string.editor_front_hint else R.string.editor_back_hint, name),
        textStyle = BigField,
        modifier = Modifier.weight(1f).padding(top = 4.dp).padding(vertical = 6.dp).semantics { contentDescription = label },
      )
      // Translates this side into the other one: the arrow points at the box it fills.
      val into = if (side == Side.Front) Side.Back else Side.Front
      val busy = model.translating == into
      val enabled = model.ai == AiStatus.Ready && AiTask.Translate !in model.running && value.isNotBlank()
      val description = stringResource(R.string.editor_translate_into, otherName)
      Box(
        Modifier.padding(start = 10.dp)
          .size(44.dp)
          .border(1.dp, if (enabled || busy) c.ink else c.line)
          .clickable(enabled = enabled, role = Role.Button, onClickLabel = description) { model.translate(into) }
          .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
      ) {
        if (busy) Spinner(color = c.ink)
        else FlashIcon(if (side == Side.Front) UiIcons.Translate else UiIcons.TranslateUp, contentDescription = null, size = 20.dp, tint = if (enabled) c.ink else c.muted)
      }
    }
    if (model.undoSide == side) {
      Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.editor_replaced), style = FlashType.mono(11f), color = c.muted)
        Text(
          stringResource(R.string.editor_undo),
          style = FlashType.mono(11f).copy(textDecoration = TextDecoration.Underline),
          color = c.ink,
          modifier = Modifier.clickable(role = Role.Button) { model.undoTranslate() }.padding(vertical = 6.dp),
        )
      }
    }
    if (model.aiFilled == side) Alternatives(model)
  }
}

/** "ALSO" and other translations; tapping one uses it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Alternatives(model: CardEditorModel) {
  if (model.alternatives.isEmpty()) return
  val c = Flash.colors
  FlowRow(
    Modifier.padding(top = 8.dp).fillMaxWidth().rules(c.line, top = true).padding(top = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Text(stringResource(R.string.editor_also), style = FlashType.mono(11f), color = c.muted)
    for (alt in model.alternatives) {
      FlashButton(
        alt,
        { model.pickAlternative(alt) },
        style = FlashButtonStyle.Outline,
        color = c.ink,
        height = 36.dp,
        textStyle = FlashType.body(13f),
        contentPadding = PaddingValues(horizontal = 12.dp),
      )
    }
  }
}

/** Tone (SIMPLE / NATURAL / FORMAL) and how many examples to write. */
@Composable
private fun ExampleOptions(model: CardEditorModel) {
  val toneLabel = stringResource(R.string.editor_tone)
  Row(Modifier.padding(top = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    SegmentedControl(
      listOf(R.string.editor_tone_simple, R.string.editor_tone_natural, R.string.editor_tone_formal).map { stringResource(it) },
      model.tone.ordinal,
      { model.chooseTone(Tone.entries[it]) },
      Modifier.semantics { contentDescription = toneLabel },
      height = 40.dp,
      equalWidths = false,
      textStyle = FlashType.mono(11f, 0.4f),
    )
    Spacer(Modifier.weight(1f))
    Stepper(
      model.exampleCount,
      onDecrement = { model.changeExampleCount(model.exampleCount - 1) },
      onIncrement = { model.changeExampleCount(model.exampleCount + 1) },
      decrementLabel = stringResource(R.string.editor_fewer_examples),
      incrementLabel = stringResource(R.string.editor_more_examples),
    )
  }
}

/** A box with a spinner while the AI writes. */
@Composable
private fun Working(text: String, height: Dp) {
  val c = Flash.colors
  Row(
    Modifier.padding(top = 12.dp).fillMaxWidth().height(height).border(1.dp, c.line).semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
  ) {
    Spinner(color = c.muted)
    Text(text, style = FlashType.mono(12f), color = c.muted)
  }
}

/** Why the last AI request for [task] failed, if it did. */
@Composable
private fun FailureText(model: CardEditorModel, task: AiTask, modifier: Modifier = Modifier) {
  val error = model.aiFailures[task] ?: return
  Text(aiErrorText(error), style = FlashType.body(13f, lineHeight = 1.4f), color = Flash.colors.again, modifier = modifier)
}

private val BigField: TextStyle get() = FlashType.display(26f, 500, -0.8f)

/** A labelled box (front, back, details); the label row can carry an "AI · EDITABLE" tag. */
@Composable
private fun BoxedField(label: String, modifier: Modifier = Modifier, aiTag: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
  val c = Flash.colors
  Column(modifier.fillMaxWidth().border(1.dp, c.line).padding(horizontal = 14.dp, vertical = 12.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      MonoLabel(label)
      if (aiTag) Tag(stringResource(R.string.editor_ai_editable))
    }
    content()
  }
}

/** One-line field with its label in front (NOTES, IPA), joined to the box above. */
@Composable
private fun InlineField(label: String, value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier) {
  val c = Flash.colors
  Row(
    modifier.fillMaxWidth().border(1.dp, c.line).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    MonoLabel(label)
    FlashTextField(
      value,
      onChange,
      placeholder = hint,
      textStyle = FlashType.body(15f),
      modifier = Modifier.weight(1f).height(48.dp).semantics { contentDescription = label },
    )
  }
}

@Composable
private fun ImageRow(image: CardImage?, drawing: Boolean, onChoose: () -> Unit, onRemove: () -> Unit, modifier: Modifier) {
  val c = Flash.colors
  val picture = rememberCardPicture(image)
  Row(
    modifier.fillMaxWidth().border(1.dp, c.line).padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Box(
      Modifier.size(64.dp).then(if (picture != null) Modifier.border(1.dp, c.ink) else Modifier.dashedBorder(c.muted)),
      contentAlignment = Alignment.Center,
    ) {
      when {
        drawing -> Spinner(color = c.muted)
        picture is CardPicture.Drawing -> CardPictureView(picture, 40.dp)
        picture is CardPicture.Photo -> CardPictureView(picture, 64.dp)
      }
    }
    Column(Modifier.weight(1f)) {
      MonoLabel(stringResource(R.string.editor_image_label))
      Text(
        when {
          drawing -> stringResource(R.string.editor_drawing)
          picture != null -> stringResource(R.string.editor_image_some)
          else -> stringResource(R.string.editor_image_none)
        },
        style = FlashType.body(13f, lineHeight = 1.4f),
        color = c.muted,
        modifier = Modifier.padding(top = 2.dp),
      )
      Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FlashButton(
          stringResource(if (picture != null) R.string.editor_change_image else R.string.editor_choose_image),
          onChoose,
          style = FlashButtonStyle.Outline,
          height = 40.dp,
          textStyle = FlashType.mono(11f, 0.6f),
          contentPadding = PaddingValues(horizontal = 14.dp),
        )
        if (image != null) {
          FlashButton(
            stringResource(R.string.editor_remove_image),
            onRemove,
            style = FlashButtonStyle.Text,
            color = c.muted,
            height = 40.dp,
            textStyle = FlashType.mono(11f, 0.6f),
            contentPadding = PaddingValues(horizontal = 12.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SectionHeader(text: String, onEditPrompt: () -> Unit) {
  val c = Flash.colors
  Row(
    Modifier.padding(top = 28.dp).fillMaxWidth().rules(c.ink, bottom = true).padding(bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text, style = FlashType.display(18f, 600, -0.3f), color = c.ink, modifier = Modifier.weight(1f).semantics { heading() })
    EditPromptLink(onEditPrompt)
  }
}

/** Underlined "EDIT PROMPT" (the design's mono link). */
@Composable
private fun EditPromptLink(onClick: () -> Unit) {
  val c = Flash.colors
  Text(
    stringResource(R.string.editor_edit_prompt),
    style = FlashType.mono(11f).copy(textDecoration = TextDecoration.Underline),
    color = c.ink,
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
  )
}

@Composable
private fun BottomBar(model: CardEditorModel, onDelete: () -> Unit) {
  val c = Flash.colors
  Row(
    Modifier.fillMaxWidth().rules(c.line, top = true).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (model.isNew) {
      FlashButton(
        stringResource(R.string.editor_save_another),
        { model.save(addAnother = true) },
        Modifier.weight(1f),
        style = FlashButtonStyle.Outline,
        enabled = model.canSave,
        // The longest label: smaller so it fits half the width.
        textStyle = FlashType.mono(11f, 0.4f),
        contentPadding = PaddingValues(horizontal = 8.dp),
      )
      FlashButton(stringResource(R.string.editor_save_card), { model.save() }, Modifier.weight(1f), enabled = model.canSave, loading = model.busy)
    } else {
      FlashButton(stringResource(R.string.editor_delete_card), onDelete, Modifier.weight(1f), style = FlashButtonStyle.Outline, color = c.again, enabled = !model.busy)
      FlashButton(stringResource(R.string.editor_save_changes), { model.save() }, Modifier.weight(1f), enabled = model.canSave, loading = model.busy)
    }
  }
}
