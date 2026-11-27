package app.flashcards.ui.editor

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.text.style.TextDecoration
import app.flashcards.ui.components.aiErrorText
import app.flashcards.ui.components.AiStatusDot
import app.flashcards.data.ai.IconDrawing
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.AiError
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.flashcards.R
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.Deck
import app.flashcards.ui.components.CardPicture
import app.flashcards.ui.components.CardPictureView
import app.flashcards.ui.components.FlashButton
import app.flashcards.ui.components.FlashButtonStyle
import app.flashcards.ui.components.FlashIcon
import app.flashcards.ui.components.FlashTextField
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.LocalPhotoStore
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.Tag
import app.flashcards.ui.components.TopBarTitle
import app.flashcards.ui.components.UnderlineTabs
import app.flashcards.ui.components.dashedBorder
import app.flashcards.ui.components.rememberCardPicture
import app.flashcards.ui.components.rules
import app.flashcards.ui.icons.CardIcon
import app.flashcards.ui.icons.IconSearch
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType
import java.io.InputStream

enum class PickerTab { Library, Ai, File }

/** What the DRAW WITH AI tab needs from the editor. */
data class PickerAi(
  val status: AiStatus = AiStatus.NoKey,
  /** The last options drawn, in style order. */
  val drawings: List<IconDrawing> = emptyList(),
  val drawing: Boolean = false,
  val failure: AiError? = null,
  /** There is a front word to draw. */
  val canDraw: Boolean = true,
  val draw: (description: String) -> Unit = {},
  val editPrompt: () -> Unit = {},
)

/**
 * Full-screen image chooser over the editor: library icons, AI drawings (needs Claude) or a
 * photo. Nothing changes on the card until "Use image".
 */
@Composable
fun ImagePicker(
  front: String,
  back: String,
  deck: Deck,
  current: CardImage?,
  importPhoto: (open: () -> InputStream, done: (CardImage.Photo?) -> Unit) -> Unit,
  onUse: (CardImage?) -> Unit,
  onClose: () -> Unit,
  ai: PickerAi = PickerAi(),
  initialTab: PickerTab =
    when (current) {
      is CardImage.Photo -> PickerTab.File
      is CardImage.Svg -> PickerTab.Ai
      else -> PickerTab.Library
    },
) {
  val c = Flash.colors
  BackHandler(onBack = onClose)
  var tab by rememberSaveable { mutableStateOf(initialTab) }
  var query by rememberSaveable { mutableStateOf(IconSearch.suggestQuery(front, back)) }
  var selected by remember { mutableStateOf(current) }
  // Swallows taps so nothing reaches the editor underneath.
  Column(
    Modifier.fillMaxSize().background(c.bg).clickable(remember { MutableInteractionSource() }, indication = null) {}
  ) {
    FlashTopBar(onBack = onClose, backDescription = stringResource(R.string.editor_close), endPadding = 8.dp) {
      TopBarTitle(stringResource(R.string.picker_title))
      FlashButton(
        stringResource(R.string.picker_no_image),
        { onUse(null) },
        style = FlashButtonStyle.Text,
        height = 44.dp,
        contentPadding = PaddingValues(horizontal = 14.dp),
      )
    }
    Row(
      Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(horizontal = 20.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Tag(deck.front.tag)
      Text(front, style = FlashType.display(16f, 500, -0.3f), color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(back, style = FlashType.body(13f), color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val sourceLabel = stringResource(R.string.picker_source)
    UnderlineTabs(
      listOf(R.string.picker_tab_library, R.string.picker_tab_ai, R.string.picker_tab_file).map { stringResource(it) },
      tab.ordinal,
      { tab = PickerTab.entries[it] },
      Modifier.semantics { contentDescription = sourceLabel },
    )
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) {
      when (tab) {
        PickerTab.Library -> LibraryTab(query, { query = it }, deck, selected, { selected = it }, onDrawWithAi = { tab = PickerTab.Ai })
        // The search text, else the meaning: the library suggests nothing for words it lacks.
        PickerTab.Ai -> AiTab(query.ifBlank { back.trim().ifEmpty { front.trim() } }, ai, selected, { selected = it })
        PickerTab.File -> FileTab(selected, importPhoto, { selected = it })
      }
    }
    Footer(selected, ai.drawings, onUse = { onUse(selected) })
  }
}

@Composable
private fun ColumnScope.LibraryTab(
  query: String,
  onQuery: (String) -> Unit,
  deck: Deck,
  selected: CardImage?,
  onSelect: (CardImage) -> Unit,
  onDrawWithAi: () -> Unit,
) {
  val c = Flash.colors
  val results = remember(query) { IconSearch.search(query) }
  val searchLabel = stringResource(R.string.picker_search)
  Row(
    Modifier.fillMaxWidth().height(48.dp).border(1.dp, c.ink).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    FlashIcon(UiIcons.Search, contentDescription = null, size = 18.dp, tint = c.ink)
    FlashTextField(
      query,
      onQuery,
      placeholder = stringResource(R.string.picker_search_hint, deck.front.endonym),
      textStyle = FlashType.body(15f),
      modifier = Modifier.weight(1f).semantics { contentDescription = searchLabel },
    )
  }
  val count = pluralStringResource(R.plurals.picker_matches, results.matches.size, results.matches.size)
  MonoLabel(
    if (results.query.isEmpty()) count else stringResource(R.string.picker_matches_for, count, results.query.uppercase()),
    Modifier.padding(top = 16.dp, bottom = 8.dp),
  )
  if (results.matches.isEmpty()) {
    Text(
      stringResource(R.string.picker_no_match, results.query),
      style = FlashType.body(14f, lineHeight = 1.5f),
      color = c.muted,
      modifier = Modifier.padding(vertical = 12.dp),
    )
    FlashButton(stringResource(R.string.picker_draw_ai), onDrawWithAi, style = FlashButtonStyle.Outline, height = 48.dp)
  }
  IconGrid(results.matches, selected, onSelect)
  if (results.related.isNotEmpty()) {
    MonoLabel(stringResource(R.string.picker_related), Modifier.padding(top = 20.dp, bottom = 8.dp))
    IconGrid(results.related, selected, onSelect)
  }
}

@Composable
private fun IconGrid(icons: List<CardIcon>, selected: CardImage?, onSelect: (CardImage) -> Unit) {
  val c = Flash.colors
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (row in icons.chunked(4)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (icon in row) {
          val on = selected == CardImage.Library(icon.key)
          Column(
            Modifier
              .weight(1f)
              .height(88.dp)
              .border(if (on) 2.dp else 1.dp, if (on) c.ink else c.line)
              .selectable(on, role = Role.RadioButton) { onSelect(CardImage.Library(icon.key)) }
              .semantics { contentDescription = icon.label },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
          ) {
            FlashIcon(icon.vector, contentDescription = null, size = 28.dp, tint = c.ink)
            Text(icon.label, style = FlashType.mono(9f, 0.4f), color = c.muted)
          }
        }
        repeat(4 - row.size) { Box(Modifier.weight(1f)) }
      }
    }
  }
}

/** Claude draws options for a description ([start] to begin with); tapping one selects it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiTab(start: String, ai: PickerAi, selected: CardImage?, onSelect: (CardImage) -> Unit) {
  val c = Flash.colors
  var description by rememberSaveable { mutableStateOf(start) }
  val label = stringResource(R.string.picker_describe)
  MonoLabel(label)
  FlashTextField(
    description,
    { description = it },
    textStyle = FlashType.body(15f),
    modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(48.dp).border(1.dp, c.ink).padding(horizontal = 14.dp).semantics { contentDescription = label },
  )
  Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    AiStatusDot(ai.status)
    Text("/", style = FlashType.mono(11f), color = c.muted)
    Text(
      stringResource(R.string.editor_edit_prompt),
      style = FlashType.mono(11f).copy(textDecoration = TextDecoration.Underline),
      color = c.ink,
      modifier = Modifier.clickable(role = Role.Button, onClick = ai.editPrompt).padding(vertical = 6.dp),
    )
  }
  val ready = ai.status == AiStatus.Ready
  FlashButton(
    when {
      ai.drawing -> stringResource(R.string.picker_drawing)
      ai.drawings.isNotEmpty() -> stringResource(R.string.picker_draw_again)
      else -> stringResource(R.string.picker_draw_options)
    },
    { ai.draw(description) },
    Modifier.padding(top = 12.dp).fillMaxWidth(),
    enabled = ai.drawing || (ready && ai.canDraw && description.isNotBlank()),
    loading = ai.drawing,
  )
  ai.failure?.let { Text(aiErrorText(it), style = FlashType.body(13f, lineHeight = 1.4f), color = c.again, modifier = Modifier.padding(top = 10.dp)) }
  if (!ready) {
    Text(stringResource(R.string.picker_ai_off), style = FlashType.body(13f, lineHeight = 1.5f), color = c.ink, modifier = Modifier.padding(top = 12.dp))
  }
  if (ai.drawings.isNotEmpty()) {
    MonoLabel(pluralStringResource(R.plurals.picker_options, ai.drawings.size, ai.drawings.size), Modifier.padding(top = 20.dp))
    ai.drawings.chunked(2).forEach { row ->
      Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { option -> Option(option, selected == CardImage.Svg(option.svg), { onSelect(CardImage.Svg(option.svg)) }, Modifier.weight(1f)) }
        if (row.size == 1) Box(Modifier.weight(1f))
      }
    }
  }
  Text(stringResource(R.string.picker_ai_note), style = FlashType.body(12f, lineHeight = 1.5f), color = c.muted, modifier = Modifier.padding(top = 12.dp))
}

/** One drawn option: the icon large, its style below; the chosen one has a double line. */
@Composable
private fun Option(option: IconDrawing, chosen: Boolean, onClick: () -> Unit, modifier: Modifier) {
  val c = Flash.colors
  val picture = rememberCardPicture(CardImage.Svg(option.svg))
  Column(
    modifier
      .height(150.dp)
      .border(if (chosen) 2.dp else 1.dp, if (chosen) c.ink else c.line)
      .selectable(chosen, role = Role.RadioButton, onClick = onClick)
      .semantics(mergeDescendants = true) { contentDescription = option.style.label },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
  ) {
    if (picture != null) CardPictureView(picture, 72.dp)
    Text(option.style.label, style = FlashType.mono(10f, 0.6f), color = c.muted)
  }
}

@Composable
private fun FileTab(selected: CardImage?, importPhoto: (() -> InputStream, (CardImage.Photo?) -> Unit) -> Unit, onSelect: (CardImage) -> Unit) {
  val c = Flash.colors
  val context = LocalContext.current
  val photos = LocalPhotoStore.current
  var name by rememberSaveable { mutableStateOf<String?>(null) }
  var failed by rememberSaveable { mutableStateOf(false) }

  fun import(uri: Uri, label: String?) {
    importPhoto({ context.contentResolver.openInputStream(uri) ?: error("Can't open $uri") }) { photo ->
      failed = photo == null
      if (photo != null) {
        name = label
        onSelect(photo)
      }
    }
  }

  val pickFile =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) import(uri, displayName(context, uri))
    }
  val cameraUri = remember(photos) { photos?.let { FileProvider.getUriForFile(context, "${context.packageName}.photos", it.cameraTarget()) } }
  val takePhoto =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
      if (ok && cameraUri != null) import(cameraUri, null)
    }

  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    FlashButton(
      stringResource(R.string.picker_files),
      { pickFile.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
      Modifier.weight(1f),
      style = FlashButtonStyle.Outline,
      icon = UiIcons.Folder,
      height = 56.dp,
    )
    FlashButton(
      stringResource(R.string.picker_camera),
      { cameraUri?.let(takePhoto::launch) },
      Modifier.weight(1f),
      style = FlashButtonStyle.Outline,
      icon = UiIcons.Camera,
      height = 56.dp,
      enabled = cameraUri != null,
    )
  }
  val picture = rememberCardPicture(selected as? CardImage.Photo)
  Column(
    Modifier.padding(top = 16.dp).fillMaxWidth().height(260.dp).dashedBorder(c.muted).padding(horizontal = 24.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
  ) {
    if (picture != null) {
      CardPictureView(picture, 160.dp, Modifier.border(1.dp, c.ink))
      Text(name ?: stringResource(R.string.picker_photo), style = FlashType.mono(12f), color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(stringResource(R.string.picker_file_saved), style = FlashType.body(12f, lineHeight = 1.5f), color = c.muted, textAlign = TextAlign.Center)
    } else {
      FlashIcon(UiIcons.Image, contentDescription = null, size = 40.dp, tint = c.muted)
      Text(stringResource(R.string.picker_no_file), style = FlashType.mono(12f), color = c.ink)
      Text(
        stringResource(if (failed) R.string.picker_file_failed else R.string.picker_file_hint),
        style = FlashType.body(12f, lineHeight = 1.5f),
        color = if (failed) c.again else c.muted,
        textAlign = TextAlign.Center,
      )
    }
  }
  Text(stringResource(R.string.picker_photo_note), style = FlashType.body(12f, lineHeight = 1.5f), color = c.muted, modifier = Modifier.padding(top = 12.dp))
}

private fun displayName(context: android.content.Context, uri: Uri): String? =
  runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
      }
    }
    .getOrNull()

@Composable
private fun Footer(selected: CardImage?, drawings: List<IconDrawing>, onUse: () -> Unit) {
  val c = Flash.colors
  val picture = rememberCardPicture(selected)
  Row(
    Modifier.fillMaxWidth().rules(c.line, top = true).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Box(
      Modifier.size(56.dp).then(if (picture != null) Modifier.border(1.dp, c.ink) else Modifier.dashedBorder(c.muted)),
      contentAlignment = Alignment.Center,
    ) {
      when (picture) {
        is CardPicture.Drawing -> CardPictureView(picture, 32.dp)
        is CardPicture.Photo -> CardPictureView(picture, 56.dp)
        null -> {}
      }
    }
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
      MonoLabel(stringResource(R.string.picker_selected), style = FlashType.mono(10f, 0.8f))
      Text(selectedName(selected, drawings), style = FlashType.body(15f, 600), color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    FlashButton(stringResource(R.string.picker_use), onUse, height = 52.dp, contentPadding = PaddingValues(horizontal = 18.dp))
  }
}

@Composable
private fun selectedName(image: CardImage?, drawings: List<IconDrawing>): String =
  when (image) {
    null -> stringResource(R.string.picker_nothing_selected)
    is CardImage.Library -> CardIcon.fromKey(image.key)?.key?.replaceFirstChar { it.uppercase() } ?: image.key
    is CardImage.Svg ->
      stringResource(R.string.picker_ai_drawing, drawings.firstOrNull { it.svg == image.svg }?.style?.label?.lowercase() ?: stringResource(R.string.picker_ai_drawing_saved))
    is CardImage.Photo -> stringResource(R.string.picker_photo)
  }

