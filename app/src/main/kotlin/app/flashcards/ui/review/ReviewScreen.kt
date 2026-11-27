package app.flashcards.ui.review

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.flashcards.R
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Direction
import app.flashcards.domain.model.FrontParts
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.Grade
import app.flashcards.ui.components.FlashIcon
import app.flashcards.ui.components.CardPictureView
import app.flashcards.ui.components.rememberCardPicture
import app.flashcards.ui.components.FlashTopBar
import app.flashcards.ui.components.MonoLabel
import app.flashcards.ui.components.ProgressLine
import app.flashcards.ui.components.ShadowIconButton
import app.flashcards.ui.components.Tag
import app.flashcards.ui.components.rules
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashType
import kotlinx.coroutines.launch

data class ReviewActions(
  val onBack: () -> Unit = {},
  val onFlip: () -> Unit = {},
  val onGrade: (Grade) -> Unit = {},
  val onEdit: (cardId: Long) -> Unit = {},
  val onDetails: (cardId: Long) -> Unit = {},
  val onAskAi: (cardId: Long) -> Unit = {},
  val onNewCard: () -> Unit = {},
  val onSettings: () -> Unit = {},
)

/** How long the card takes to turn over. */
private const val FLIP_MILLIS = 320

/** The design's card size; smaller screens shrink it. */
private val CardWidth = 316.dp
private val CardHeight = 456.dp

@Composable
fun ReviewScreen(
  state: ReviewUiState,
  actions: ReviewActions,
  modifier: Modifier = Modifier,
  /** Screenshot/test hook: shows the card held mid-swipe, as in the design's swipe frames. */
  previewDrag: Swipe? = null,
) {
  val c = Flash.colors
  Column(modifier.fillMaxSize().background(c.bg)) {
    when (state) {
      ReviewUiState.Loading -> FlashTopBar(onBack = actions.onBack, backDescription = stringResource(R.string.back)) {}
      is ReviewUiState.Nothing -> NothingToStudy(state, actions)
      is ReviewUiState.Studying -> {
        ReviewHeader(state, actions.onBack)
        ProgressLine(state.progress, color = if (state.ahead) c.muted else c.ink)
        CardArea(state, actions, previewDrag, Modifier.weight(1f))
        BottomPanel(state, actions)
      }
    }
  }
}

@Composable
private fun ReviewHeader(s: ReviewUiState.Studying, onBack: () -> Unit) {
  val c = Flash.colors
  FlashTopBar(onBack = onBack, backDescription = stringResource(R.string.back)) {
    Column(Modifier.weight(1f)) {
      Text(
        s.deck.name,
        style = FlashType.display(16f, 600, -0.2f),
        color = c.ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
      )
      MonoLabel(
        stringResource(if (s.ahead) R.string.review_studying_ahead else R.string.review_studying_due),
        style = FlashType.mono(10f, 0.6f),
      )
    }
    Box(Modifier.defaultMinSize(minHeight = 44.dp), contentAlignment = Alignment.Center) {
      Text(
        if (s.ahead) stringResource(R.string.review_ahead) else stringResource(R.string.review_left, s.left),
        style = FlashType.mono(12f, weight = 500),
        color = c.ink,
      )
    }
  }
}

@Composable
private fun CardArea(s: ReviewUiState.Studying, actions: ReviewActions, previewDrag: Swipe?, modifier: Modifier) {
  val c = Flash.colors
  val density = LocalDensity.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  BoxWithConstraints(modifier.fillMaxWidth().clipToBounds()) {
    val cardW = min(CardWidth, maxWidth - 74.dp)
    val cardH = min(CardHeight, maxHeight - 72.dp)
    val widthPx = with(density) { maxWidth.toPx() }
    val heightPx = with(density) { maxHeight.toPx() }

    // Card offset in px: follows the finger, then animates home or off screen.
    var pos by remember(s.card.id) { mutableStateOf(Offset.Zero) }
    var leaving by remember(s.card.id) { mutableStateOf(false) }
    var armed by remember(s.card.id) { mutableStateOf(false) }
    LaunchedEffect(previewDrag) {
      val d = with(density) { 124.dp.toPx() }
      when (previewDrag) {
        Swipe.Right -> pos = Offset(d, 0f)
        Swipe.Left -> pos = Offset(-d, 0f)
        Swipe.Up -> pos = Offset(0f, -d)
        Swipe.Down -> pos = Offset(0f, d)
        null -> {}
      }
    }

    fun animateTo(target: Offset, then: () -> Unit = {}) {
      scope.launch {
        Animatable(pos, Offset.VectorConverter).animateTo(target, tween(240)) { pos = value }
        then()
      }
    }

    val dxDp = with(density) { pos.x.toDp().value }
    val dyDp = with(density) { pos.y.toDp().value }
    val dir = Swipe.of(dxDp, dyDp)
    val strength = Swipe.strength(dxDp, dyDp)

    fun commit(swipe: Swipe) {
      if (leaving) return
      leaving = true
      val drop = with(density) { 20.dp.toPx() }
      val target =
        when (swipe) {
          Swipe.Right -> Offset(widthPx, drop)
          Swipe.Left -> Offset(-widthPx, drop)
          Swipe.Up -> Offset(0f, -heightPx)
          Swipe.Down -> Offset(0f, heightPx)
        }
      animateTo(target) { actions.onGrade(swipe.grade) }
    }

    // Swipe hints around the card, coloured once a drag leans their way.
    val hintAlpha = if (s.flipped) 1f else 0f
    fun hint(d: Swipe) = if (strength > 0.25f && dir == d) d.color(c) else c.muted
    val hintStyle = FlashType.mono(11f, 1.2f)
    Box(Modifier.fillMaxSize().alpha(hintAlpha).clearAndSetSemantics {}) {
      Text(stringResource(R.string.review_hard), style = hintStyle, color = hint(Swipe.Up), modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp))
      Text(stringResource(R.string.review_easy), style = hintStyle, color = hint(Swipe.Down), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
      Text(stringResource(R.string.review_again), style = hintStyle, color = hint(Swipe.Left), modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp).vertical(-90f))
      Text(stringResource(R.string.review_know), style = hintStyle, color = hint(Swipe.Right), modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).vertical(90f))
    }

    // The stack behind the card.
    for (shift in listOf(12.dp, 6.dp)) {
      Box(
        Modifier.align(Alignment.Center).offset(shift, shift).size(cardW, cardH).background(c.bg).border(1.dp, c.line)
      )
    }

    // Flip: the card turns about its vertical axis; past 90° the back face shows. Keyed on the
    // card, so a new card starts face up without turning back.
    val flip = remember(s.card.id) { Animatable(if (s.flipped) 180f else 0f) }
    LaunchedEffect(s.card.id, s.flipped) { flip.animateTo(if (s.flipped) 180f else 0f, tween(FLIP_MILLIS)) }
    val showingBack = flip.value > 90f

    val showAnswer = stringResource(R.string.review_show_answer)
    val gradeLabels =
      listOf(
        Grade.Know to stringResource(R.string.review_grade_know),
        Grade.Again to stringResource(R.string.review_grade_again),
        Grade.Hard to stringResource(R.string.review_grade_hard),
        Grade.Easy to stringResource(R.string.review_grade_easy),
      )
    val description =
      if (s.flipped) stringResource(R.string.review_answer, CardFaces.spoken(s.card, s.direction, back = true))
      else stringResource(R.string.review_question, CardFaces.spoken(s.card, s.direction, back = false))

    Box(
      Modifier
        .align(Alignment.Center)
        .size(cardW, cardH)
        // Gestures sit outside the card's transforms, so drags are measured in screen space
        // (inside the turned-over layer they would arrive mirrored).
        .then(
          if (s.flipped) {
            Modifier.pointerInput(s.card.id) {
              detectDragGestures(
                onDragEnd = {
                  val x = pos.x.toDp().value
                  val y = pos.y.toDp().value
                  armed = false
                  if (Swipe.commits(x, y)) commit(Swipe.of(x, y)) else animateTo(Offset.Zero)
                },
                onDragCancel = {
                  armed = false
                  animateTo(Offset.Zero)
                },
              ) { change, amount ->
                if (leaving) return@detectDragGestures
                change.consume()
                pos += amount
                val over = Swipe.commits(pos.x.toDp().value, pos.y.toDp().value)
                if (over != armed) {
                  armed = over
                  if (over) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                }
              }
            }
          } else {
            Modifier.clickable(onClickLabel = showAnswer, onClick = actions.onFlip)
          }
        )
        .semantics(mergeDescendants = true) {
          contentDescription = description
          if (s.flipped) {
            customActions = gradeLabels.map { (g, label) -> CustomAccessibilityAction(label) { commit(Swipe.forGrade(g)); true } }
          } else {
            role = Role.Button
            onClick(showAnswer) { actions.onFlip(); true }
          }
        }
        .graphicsLayer {
          translationX = pos.x
          translationY = pos.y
          rotationZ = dxDp / 30f
        }
    ) {
      Box(
        Modifier
          .fillMaxSize()
          .graphicsLayer {
            rotationY = flip.value
            cameraDistance = 12f * this.density
          }
          .background(c.bg)
          .border(1.dp, c.ink)
          .clipToBounds()
      ) {
        // The back face is drawn turned around, so it reads normally once the card has flipped.
        Box(Modifier.fillMaxSize().graphicsLayer { rotationY = if (showingBack) 180f else 0f }) {
          CardFace(s.card, s.deck, s.direction, back = showingBack)
          CardHeaderRow(s, Modifier.align(Alignment.TopCenter))
        }
      }
      if (strength > 0.08f) SwipeOverlay(dir, strength)
    }
  }
}

/** Lays the text out rotated by ±90°, swapping width and height (CSS `writing-mode: vertical-rl`). */
private fun Modifier.vertical(degrees: Float) =
  layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth))
    layout(p.height, p.width) { p.placeWithLayer((p.height - p.width) / 2, (p.width - p.height) / 2) { rotationZ = degrees } }
  }

@Composable
private fun CardHeaderRow(s: ReviewUiState.Studying, modifier: Modifier) {
  val c = Flash.colors
  val style = FlashType.mono(11f, 0.8f)
  Row(
    modifier.fillMaxWidth().height(44.dp).background(c.bg).rules(c.line, bottom = true).padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    // The language of the question side, and the progress of this direction.
    Tag(if (s.direction == Direction.Reverse) s.deck.back.tag else s.deck.front.tag, style = style)
    Text((s.card.srs(s.direction) ?: s.card.srs).phase.label, style = style, color = c.muted)
  }
}

/**
 * One side of the card. Both sides share the same layout so the eye stays put when it turns:
 * the picture, then a small line ("der" / the whole front), the big word (the front word /
 * its translation) and a line below (pronunciation / word class). The back adds the examples.
 */
@Composable
private fun CardFace(card: Card, deck: Deck, direction: Direction, back: Boolean) {
  val c = Flash.colors
  val face = remember(card, deck.front, direction, back) { CardFaces.of(card, deck.front, direction, back) }
  val art = rememberCardPicture(card.image)
  val kicker = face.kicker ?: stringResource(R.string.review_reverse_ask, deck.front.endonym.uppercase())
  val title = face.title
  val sub = face.sub
  Column(Modifier.fillMaxSize().padding(top = 44.dp)) {
    Column(Modifier.padding(horizontal = 20.dp)) {
      if (art != null) CardPictureView(art, 64.dp, Modifier.padding(top = 44.dp))
      Text(
        kicker,
        style = FlashType.mono(13f),
        color = c.muted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = if (art != null) 20.dp else 92.dp).defaultMinSize(minHeight = 18.dp),
      )
      Text(title, style = FlashType.display(42f, 500, -1.5f, lineHeight = 1.05f), color = c.ink, modifier = Modifier.padding(top = 4.dp))
      if (sub.isNotEmpty()) Text(sub, style = FlashType.mono(13f), color = c.muted, modifier = Modifier.padding(top = 14.dp))
    }
    if (back) {
      Examples(card, Modifier.weight(1f))
    } else {
      Spacer(Modifier.weight(1f))
      Row(
        Modifier.fillMaxWidth().height(44.dp).rules(c.line, top = true).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        val style = FlashType.mono(11f, 0.8f)
        Text(stringResource(R.string.review_tap_to_flip), style = style, color = c.muted)
        Text(face.footerNote, style = style, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))
      }
    }
  }
}

/** Example sentences under the answer. Whatever doesn't fit fades out (Details has it all). */
@Composable
private fun Examples(card: Card, modifier: Modifier) {
  if (card.examples.isEmpty()) return
  val c = Flash.colors
  // Not user-scrollable (drags grade the card); the state only tells whether it overflows.
  val scroll = rememberScrollState()
  Box(modifier.fillMaxWidth().padding(top = 18.dp)) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll, enabled = false).padding(horizontal = 20.dp).rules(c.line, top = true)) {
      for (ex in card.examples) {
        Column(Modifier.fillMaxWidth().rules(c.line, bottom = true).padding(vertical = 12.dp)) {
          if (ex.text.isNotEmpty()) Text(ex.text, style = FlashType.body(15f, 500, lineHeight = 1.35f), color = c.ink)
          if (ex.translation.isNotEmpty()) {
            Text(ex.translation, style = FlashType.body(13f, lineHeight = 1.35f), color = c.muted, modifier = Modifier.padding(top = 3.dp))
          }
        }
      }
    }
    if (scroll.maxValue > 0) {
      Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(36.dp)
          .background(Brush.verticalGradient(listOf(c.bg.copy(alpha = 0f), c.bg)))
      )
    }
  }
}

@Composable
private fun SwipeOverlay(dir: Swipe, strength: Float) {
  val c = Flash.colors
  val color = dir.color(c)
  val label =
    stringResource(
      when (dir) {
        Swipe.Right -> R.string.review_label_know
        Swipe.Left -> R.string.review_label_again
        Swipe.Up -> R.string.review_label_hard
        Swipe.Down -> R.string.review_label_easy
      }
    )
  Box(
    Modifier.fillMaxSize().alpha(strength).background(color.copy(alpha = 0.14f)).border(3.dp, color).clearAndSetSemantics {},
    contentAlignment = Alignment.Center,
  ) {
    Row(
      Modifier.background(c.bg).border(2.dp, color).padding(horizontal = 18.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val style = FlashType.display(30f, 600, 2f)
      Text(dir.glyph, style = style, color = color)
      Text(label, style = style, color = color)
    }
  }
}

@Composable
private fun BottomPanel(s: ReviewUiState.Studying, actions: ReviewActions) {
  val c = Flash.colors
  Column(Modifier.fillMaxWidth().rules(c.line, top = true)) {
    // The action row's space is kept while the question shows, so the card area (and the
    // card in it) doesn't move when it flips; the actions fade in with the answer.
    val alpha by animateFloatAsState(if (s.flipped) 1f else 0f, tween(FLIP_MILLIS), label = "actions")
    Row(Modifier.fillMaxWidth().height(56.dp).alpha(alpha).rules(c.line, bottom = true)) {
      if (s.flipped) {
        val id = s.card.id
        ActionCell(UiIcons.Edit, stringResource(R.string.review_edit), { actions.onEdit(id) }, Modifier.weight(1f))
        ActionCell(UiIcons.Details, stringResource(R.string.review_details), { actions.onDetails(id) }, Modifier.weight(1f).rules(c.line, start = true))
        ActionCell(UiIcons.Chat, stringResource(R.string.review_ask_ai), { actions.onAskAi(id) }, Modifier.weight(1f).rules(c.line, start = true))
      }
    }
    Row(
      Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ShadowIconButton(UiIcons.Plus, stringResource(R.string.new_card), actions.onNewCard)
      Text(
        stringResource(if (s.flipped) R.string.review_hint_back else R.string.review_hint_front),
        style = FlashType.mono(10f, 0.8f),
        color = c.muted,
        textAlign = TextAlign.Center,
        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
      )
      ShadowIconButton(UiIcons.Settings, stringResource(R.string.settings), actions.onSettings)
    }
  }
}

@Composable
private fun ActionCell(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
  Row(
    modifier.fillMaxHeight().clickable(role = Role.Button, onClick = onClick),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    FlashIcon(icon, contentDescription = null, size = 18.dp, tint = Flash.colors.ink)
    Text(label, style = FlashType.mono(12f, 0.6f), color = Flash.colors.ink)
  }
}

@Composable
private fun ColumnScope.NothingToStudy(s: ReviewUiState.Nothing, actions: ReviewActions) {
  val c = Flash.colors
  FlashTopBar(onBack = actions.onBack, backDescription = stringResource(R.string.back)) {
    Text(
      s.deck?.name.orEmpty(),
      style = FlashType.display(16f, 600, -0.2f),
      color = c.ink,
      modifier = Modifier.weight(1f).semantics { heading() },
      maxLines = 1,
    )
  }
  Column(Modifier.padding(20.dp)) {
    Text(stringResource(R.string.review_nothing_title), style = FlashType.display(32f, 500, -1f), color = c.ink)
    Text(
      stringResource(if (s.deck == null) R.string.review_deck_gone else R.string.review_nothing_body),
      style = FlashType.body(14f, lineHeight = 1.5f),
      color = c.muted,
      modifier = Modifier.padding(top = 10.dp),
    )
  }
  Spacer(Modifier.weight(1f))
  if (s.deck != null) {
    Row(Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
      ShadowIconButton(UiIcons.Plus, stringResource(R.string.new_card), actions.onNewCard)
    }
  }
}
