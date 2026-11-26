package app.flashcards.ui.newdeck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.flashcards.R
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Language
import app.flashcards.ui.components.FlashButton
import app.flashcards.ui.components.FlashTextField
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.Tag
import app.flashcards.ui.components.TopBarTitle
import app.flashcards.ui.components.rules
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType
import java.util.Locale

/** Languages offered for new decks. */
val DeckLanguages: List<Language> =
  listOf("de", "en", "es", "fr", "it", "pt", "nl", "sv", "pl", "ru", "tr", "ja", "zh", "ko").map(::Language)

/** The device language if we offer it, else English. */
fun defaultOwnLanguage(locale: Locale = Locale.getDefault()): Language =
  DeckLanguages.firstOrNull { it.code == locale.language } ?: Language("en")

@Composable
fun NewDeckScreen(
  onBack: () -> Unit,
  onCreate: (front: Language, back: Language, name: String) -> Unit,
  modifier: Modifier = Modifier,
  ownLanguage: Language = defaultOwnLanguage(),
) {
  val c = Flash.colors
  var frontCode by rememberSaveable { mutableStateOf<String?>(null) }
  var backCode by rememberSaveable { mutableStateOf(ownLanguage.code) }
  var typedName by rememberSaveable { mutableStateOf<String?>(null) }

  val front = frontCode?.let(::Language)
  val back = Language(backCode)
  val same = front == back
  // The name follows the language choice until the user types their own.
  val name = typedName ?: front?.let { Deck.defaultName(it, back) }.orEmpty()
  val canCreate = front != null && !same && name.isNotBlank()

  Column(modifier.fillMaxSize().background(c.bg)) {
    FlashTopBar(onBack = onBack, backDescription = stringResource(R.string.back)) {
      TopBarTitle(stringResource(R.string.new_deck_title))
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
      Text(stringResource(R.string.new_deck_hint), style = FlashType.body(14f, lineHeight = 1.5f), color = c.muted)

      MonoLabel(stringResource(R.string.new_deck_learning), Modifier.padding(top = 20.dp, bottom = 8.dp))
      LanguageGrid(selected = front, onPick = { frontCode = it.code })

      MonoLabel(stringResource(R.string.new_deck_mine), Modifier.padding(top = 20.dp, bottom = 8.dp))
      LanguageGrid(selected = back, onPick = { backCode = it.code })
      if (same) {
        Text(
          stringResource(R.string.new_deck_same_language),
          style = FlashType.body(13f),
          color = c.again,
          modifier = Modifier.padding(top = 8.dp),
        )
      }

      Column(Modifier.padding(top = 20.dp).fillMaxWidth().border(1.dp, c.line).padding(horizontal = 14.dp, vertical = 12.dp)) {
        val label = stringResource(R.string.new_deck_name)
        MonoLabel(label)
        FlashTextField(
          value = name,
          onValueChange = { typedName = it },
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp).semantics { contentDescription = label },
          textStyle = FlashType.display(22f, 500, -0.6f),
        )
      }
    }
    Row(Modifier.fillMaxWidth().rules(c.line, top = true).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp)) {
      FlashButton(
        stringResource(R.string.new_deck_create),
        onClick = { if (front != null) onCreate(front, back, name.trim()) },
        enabled = canCreate,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun LanguageGrid(selected: Language?, onPick: (Language) -> Unit) {
  val c = Flash.colors
  Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (row in DeckLanguages.chunked(2)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (lang in row) {
          val on = lang == selected
          Row(
            Modifier
              .weight(1f)
              .height(48.dp)
              .background(if (on) c.ink else Color.Transparent)
              .border(1.dp, if (on) c.ink else c.line)
              .selectable(selected = on, role = Role.RadioButton) { onPick(lang) }
              .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Tag(lang.tag, borderColor = if (on) c.bg else c.ink, textColor = if (on) c.bg else c.ink)
            Text(lang.endonym, style = FlashType.body(15f, 500), color = if (on) c.bg else c.ink, maxLines = 1)
          }
        }
        if (row.size == 1) Spacer(Modifier.weight(1f))
      }
    }
  }
}
