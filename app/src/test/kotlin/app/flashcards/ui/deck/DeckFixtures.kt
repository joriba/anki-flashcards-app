package app.flashcards.ui.deck

import app.flashcards.debug.SampleDeck
import app.flashcards.domain.browse.CardFilter
import app.flashcards.domain.browse.DueLabel
import app.flashcards.domain.model.Card
import app.flashcards.domain.srs.FsrsState
import app.flashcards.domain.srs.SrsState
import java.time.Duration
import java.time.Instant

/** The design's card list (Deck.html): the 14 German cards with its states, intervals and due labels. */
object DeckFixtures {
  private val now = Instant.parse("2026-11-26T08:00:00Z")
  private val deck = app.flashcards.ui.review.ReviewFixtures.deck

  private enum class S { New, Learning, Review }

  // front → state, interval days, due label
  private val design =
    listOf(
      Triple("der Schmetterling", S.Learning, 1) to DueLabel.Today,
      Triple("die Heimat", S.New, 0) to DueLabel.New,
      Triple("vergessen", S.Review, 8) to DueLabel.Today,
      Triple("die Nachhaltigkeit", S.Review, 12) to DueLabel.Today,
      Triple("gemütlich", S.Learning, 2) to DueLabel.Today,
      Triple("bezahlen", S.Learning, 1) to DueLabel.Tomorrow,
      Triple("sich erinnern", S.Review, 9) to DueLabel.InDays(2),
      Triple("lernen", S.Review, 17) to DueLabel.InDays(6),
      Triple("die Straße", S.Review, 21) to DueLabel.InDays(9),
      Triple("der Apfel", S.Review, 34) to DueLabel.InWeeks(3),
      Triple("der Flughafen", S.Review, 45) to DueLabel.InWeeks(3),
      Triple("das Fenster", S.Review, 60) to DueLabel.InWeeks(5),
      Triple("die Entscheidung", S.New, 0) to DueLabel.New,
      Triple("die Verspätung", S.New, 0) to DueLabel.New,
    )

  val rows: List<CardRow> =
    design.mapIndexed { i, (spec, due) ->
      val (front, s, interval) = spec
      val content = SampleDeck.cards.first { it.front == front }
      val srs =
        when (s) {
          S.New -> SrsState.newCard(now)
          S.Learning -> SrsState(FsrsState.Learning, 1, 1.0, 5.0, due = now, lastReview = now.minus(Duration.ofHours(interval * 24L)))
          S.Review -> SrsState(FsrsState.Review, null, interval.toDouble(), 5.0, due = now.plus(Duration.ofDays(interval.toLong())), lastReview = now)
        }
      val card =
        Card(i + 1L, deck.id, content.front, content.back, content.notes, content.pronunciation, content.examples,
          image = content.image, srs = srs, createdAt = now, updatedAt = now)
      CardRow(card, due, (srs.intervalDays / 21f).coerceIn(0f, 1f))
    }

  fun ready(filter: CardFilter = CardFilter.All, query: String = "", rows: List<CardRow> = DeckFixtures.rows) =
    DeckUiState.Ready(deck, totalCards = 14, query = query, filter = filter, rows = rows)
}
