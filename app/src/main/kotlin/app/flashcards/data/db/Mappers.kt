package app.flashcards.data.db

import app.flashcards.domain.model.Card
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Example
import app.flashcards.domain.model.Language
import app.flashcards.domain.model.ReviewEntry
import app.flashcards.domain.srs.SrsState
import java.time.Instant

private fun Long.toInstant(): Instant = Instant.ofEpochMilli(this)

fun DeckEntity.toDomain() = Deck(id, name, Language(frontLang), Language(backLang), createdAt.toInstant(), studyReverse)

fun ScheduleRow.toSrs() =
  SrsState(fsrsState = fsrsState, step = step, due = due.toInstant(), lastReview = lastReview?.toInstant())

fun CardEntity.srs() =
  SrsState(fsrsState, step, stability, difficulty, due.toInstant(), lastReview?.toInstant())

fun ReverseScheduleEntity.srs() =
  SrsState(fsrsState, step, stability, difficulty, due.toInstant(), lastReview?.toInstant())

fun SrsState.toReverseEntity(cardId: Long) =
  ReverseScheduleEntity(cardId, fsrsState, step, stability, difficulty, due.toEpochMilli(), lastReview?.toEpochMilli())

fun CardEntity.withSrs(s: SrsState, updatedAt: Instant) =
  copy(
    fsrsState = s.fsrsState,
    step = s.step,
    stability = s.stability,
    difficulty = s.difficulty,
    due = s.due.toEpochMilli(),
    lastReview = s.lastReview?.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
  )

fun CardEntity.image(): CardImage? {
  val ref = imageRef ?: return null
  return when (imageKind) {
    ImageKind.Library -> CardImage.Library(ref)
    ImageKind.Svg -> CardImage.Svg(ref)
    ImageKind.Photo -> CardImage.Photo(ref)
    null -> null
  }
}

private fun CardImage?.kindAndRef(): Pair<ImageKind?, String?> =
  when (this) {
    is CardImage.Library -> ImageKind.Library to key
    is CardImage.Svg -> ImageKind.Svg to svg
    is CardImage.Photo -> ImageKind.Photo to fileName
    null -> null to null
  }

fun CardWithExamples.toDomain() =
  Card(
    id = card.id,
    deckId = card.deckId,
    front = card.front,
    back = card.back,
    notes = card.notes,
    pronunciation = card.pronunciation,
    examples = examples.sortedBy { it.position }.map { Example(it.text, it.translation) },
    details = card.details,
    detailsOrigin = card.detailsOrigin,
    image = card.image(),
    srs = card.srs(),
    reverse = reverse?.srs(),
    createdAt = card.createdAt.toInstant(),
    updatedAt = card.updatedAt.toInstant(),
  )

/** Applies editable content to an entity (new or existing), leaving scheduling untouched. */
fun CardEntity.withContent(c: CardContent, updatedAt: Instant): CardEntity {
  val (kind, ref) = c.image.kindAndRef()
  return copy(
    front = c.front,
    back = c.back,
    notes = c.notes,
    pronunciation = c.pronunciation,
    details = c.details,
    detailsOrigin = c.detailsOrigin,
    imageKind = kind,
    imageRef = ref,
    updatedAt = updatedAt.toEpochMilli(),
  )
}

fun newCardEntity(deckId: Long, srs: SrsState, now: Instant) =
  CardEntity(
    deckId = deckId,
    front = "",
    back = "",
    notes = "",
    pronunciation = "",
    details = "",
    detailsOrigin = app.flashcards.domain.model.DetailsOrigin.None,
    imageKind = null,
    imageRef = null,
    fsrsState = srs.fsrsState,
    step = srs.step,
    stability = srs.stability,
    difficulty = srs.difficulty,
    due = srs.due.toEpochMilli(),
    lastReview = srs.lastReview?.toEpochMilli(),
    createdAt = now.toEpochMilli(),
    updatedAt = now.toEpochMilli(),
  )

fun List<Example>.toEntities(cardId: Long) =
  mapIndexed { i, e -> ExampleEntity(cardId = cardId, position = i, text = e.text, translation = e.translation) }

fun ReviewEntity.toDomain() =
  ReviewEntry(cardId, deckId, grade, phaseBefore, reviewedAt.toInstant(), durationMillis, ahead, direction)
