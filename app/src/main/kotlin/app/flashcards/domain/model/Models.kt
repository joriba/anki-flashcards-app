package app.flashcards.domain.model

import app.flashcards.domain.srs.CardPhase
import app.flashcards.domain.srs.Grade
import app.flashcards.domain.srs.SrsState
import java.time.Instant
import java.util.Locale

/** How a card's pronunciation is written. */
enum class Pronunciation {
  /** The International Phonetic Alphabet, e.g. /ˈapfl̩/. */
  Ipa,
  /** The reading in hiragana, e.g. がっこう for 学校 (Japanese). */
  Kana,
}

/** A language identified by its ISO 639 code, named in its own language ("Deutsch", "日本語"). */
@JvmInline
value class Language(val code: String) {
  init {
    require(code.matches(Regex("[a-z]{2,3}"))) { "Expected an ISO 639 code, got '$code'" }
  }

  val endonym: String
    get() {
      val locale = Locale.forLanguageTag(code)
      val name = locale.getDisplayLanguage(locale).ifBlank { code }
      return name.replaceFirstChar { it.titlecase(locale) }
    }

  /** What the card's pronunciation field holds for words in this language. */
  val pronunciation: Pronunciation
    get() = if (code == "ja") Pronunciation.Kana else Pronunciation.Ipa

  /** Upper-case code, as on the design's tags ("DE"). */
  val tag: String get() = code.uppercase()
}

data class Deck(
  val id: Long,
  val name: String,
  /** Language on the front of the cards (the one being learned). */
  val front: Language,
  /** Language on the back (the learner's own). */
  val back: Language,
  val createdAt: Instant,
  /** Also study each card the other way round (back → front), with its own schedule. */
  val studyReverse: Boolean = false,
) {
  /** "DE·EN" */
  val pairTag: String get() = "${front.tag}·${back.tag}"

  companion object {
    /** "Deutsch ⇄ English" */
    fun defaultName(front: Language, back: Language) = "${front.endonym} ⇄ ${back.endonym}"
  }
}

data class Example(val text: String, val translation: String)

/** Who wrote a card's long-form details (drives the "WRITTEN BY AI · EDITED BY YOU" line). */
enum class DetailsOrigin {
  None,
  User,
  Ai,
  AiEdited,
}

/** A card's picture: a built-in line icon, an SVG drawn by AI, or a photo stored on the device. */
sealed interface CardImage {
  data class Library(val key: String) : CardImage

  data class Svg(val svg: String) : CardImage

  data class Photo(val fileName: String) : CardImage
}

data class Card(
  val id: Long,
  val deckId: Long,
  /** Front text in the deck's front language, including any article ("der Schmetterling"). */
  val front: String,
  val back: String,
  /** Short notes, e.g. "noun · masculine". */
  val notes: String = "",
  /** IPA or other pronunciation hint, e.g. "/ˈʃmɛtɐlɪŋ/". */
  val pronunciation: String = "",
  val examples: List<Example> = emptyList(),
  val details: String = "",
  val detailsOrigin: DetailsOrigin = DetailsOrigin.None,
  val image: CardImage? = null,
  /** Schedule for studying front → back. */
  val srs: SrsState,
  /** Schedule for studying back → front (kept even while the deck doesn't study reverse). */
  val reverse: SrsState? = null,
  val createdAt: Instant,
  val updatedAt: Instant,
) {
  val phase: CardPhase get() = srs.phase

  fun srs(direction: Direction): SrsState? = if (direction == Direction.Forward) srs else reverse
}

/** Which way a card is studied: shown its front ([Forward]) or its back ([Reverse]). */
enum class Direction {
  Forward,
  Reverse,
}

/** Editable content of a card (everything except identity and scheduling). */
data class CardContent(
  val front: String,
  val back: String,
  val notes: String = "",
  val pronunciation: String = "",
  val examples: List<Example> = emptyList(),
  val details: String = "",
  val detailsOrigin: DetailsOrigin = DetailsOrigin.None,
  val image: CardImage? = null,
) {
  init {
    require(front.isNotBlank()) { "A card needs a front" }
  }
}

/** One graded review, kept for statistics even after its card is deleted. */
data class ReviewEntry(
  val cardId: Long?,
  val deckId: Long,
  val grade: Grade,
  /** The card's phase just before this review (feeds the NEW / LEARN / REVIEW mix). */
  val phaseBefore: CardPhase,
  val reviewedAt: Instant,
  val durationMillis: Long,
  /** Studied before it was due ("study ahead"). */
  val ahead: Boolean,
  val direction: Direction = Direction.Forward,
)
