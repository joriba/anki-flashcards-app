package app.flashcards.ui.details

import app.flashcards.domain.details.DetailSections
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.ui.review.ReviewFixtures

/** Details.html: "der Schmetterling", written by AI and edited. */
object DetailsFixtures {
  fun ready(origin: DetailsOrigin = DetailsOrigin.AiEdited, details: String? = null): DetailsUiState.Ready {
    val base = ReviewFixtures.card(0)
    val card = base.copy(details = details ?: base.details, detailsOrigin = origin)
    return DetailsUiState.Ready(ReviewFixtures.deck, card, DetailSections.parse(card.details))
  }
}
