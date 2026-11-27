package app.flashcards.ui.review

import app.flashcards.debug.SampleDeck
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Direction
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.SrsState
import java.time.Instant

/** The design's Review frames: "der Schmetterling", learning, 5 due. */
object ReviewFixtures {
  private val t = Instant.parse("2026-11-26T08:00:00Z")
  val deck = Deck(1, "Deutsch ⇄ English", Language("de"), Language("en"), t)

  fun card(index: Int = 0, srs: SrsState = SrsState(step = 1, stability = 2.0, difficulty = 5.0, due = t, lastReview = t)): Card {
    val c = SampleDeck.cards[index]
    return Card(
      id = index + 1L, deckId = 1, front = c.front, back = c.back, notes = c.notes, pronunciation = c.pronunciation,
      examples = c.examples, details = c.details, detailsOrigin = c.detailsOrigin, image = c.image,
      srs = srs, createdAt = t, updatedAt = t,
    )
  }

  fun studying(flipped: Boolean = false, ahead: Boolean = false, index: Int = 0, direction: Direction = Direction.Forward) =
    ReviewUiState.Studying(
      deck.copy(studyReverse = direction == Direction.Reverse),
      card(index).let { if (direction == Direction.Reverse) it.copy(reverse = SrsState(due = t)) else it },
      flipped = flipped, ahead = ahead, left = if (ahead) 0 else 5, done = if (ahead) 5 else 0,
      direction = direction,
    )
}
