package app.flashcards.ui.review

import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Direction
import app.flashcards.domain.model.FrontParts
import app.flashcards.domain.model.Language

/**
 * The words on one face of the card, top to bottom: a small line, the big word, a line below,
 * and the note in the footer of the question side.
 * [kicker] null means "say which language to answer in" (reverse questions).
 */
data class FaceText(val kicker: String?, val title: String, val sub: String, val footerNote: String)

object CardFaces {
  fun of(card: Card, frontLanguage: Language, direction: Direction, back: Boolean): FaceText =
    when (direction) {
      Direction.Forward ->
        if (!back) {
          val parts = FrontParts.of(card.front, frontLanguage)
          FaceText(parts.article, parts.word, "", card.notes)
        } else {
          // Pronunciation only after flipping: reading the word itself (and its script) is the exercise.
          FaceText(join("  ", card.front, card.pronunciation), card.back, card.notes, "")
        }
      Direction.Reverse ->
        if (!back) {
          // Notes like "noun · masc." would give the gender away: only on the answer.
          FaceText(null, card.back, "", "")
        } else {
          // The answer is the whole front, article included, where the question word was.
          FaceText(card.back, card.front, join("  ·  ", card.pronunciation, card.notes), "")
        }
    }

  /** What a screen reader says for the face: the question or the answer text. */
  fun spoken(card: Card, direction: Direction, back: Boolean): String =
    if ((direction == Direction.Forward) != back) card.front else card.back

  private fun join(sep: String, vararg parts: String) = parts.filter { it.isNotBlank() }.joinToString(sep)
}
