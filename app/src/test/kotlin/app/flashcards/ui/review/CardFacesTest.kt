package app.flashcards.ui.review

import app.flashcards.domain.model.Direction
import org.junit.Assert.assertEquals
import org.junit.Test

class CardFacesTest {
  private val card = ReviewFixtures.card() // der Schmetterling / butterfly
  private val de = ReviewFixtures.deck.front

  @Test
  fun forwardQuestionIsTheWordUnderItsArticleWithoutPronunciation() {
    assertEquals(FaceText("der", "Schmetterling", "", card.notes), CardFaces.of(card, de, Direction.Forward, back = false))
  }

  @Test
  fun forwardAnswerRepeatsTheFrontWithItsPronunciation() {
    assertEquals(
      FaceText("der Schmetterling  /ˈʃmɛtɐlɪŋ/", "butterfly", card.notes, ""),
      CardFaces.of(card, de, Direction.Forward, back = true),
    )
  }

  @Test
  fun reverseQuestionGivesNothingAway() {
    // No kicker of its own (the screen asks "IN DEUTSCH?"), and no notes: they hold the gender.
    assertEquals(FaceText(null, "butterfly", "", ""), CardFaces.of(card, de, Direction.Reverse, back = false))
  }

  @Test
  fun reverseAnswerIsTheWholeFrontWithPronunciationAndNotes() {
    assertEquals(
      FaceText("butterfly", "der Schmetterling", "/ˈʃmɛtɐlɪŋ/  ·  ${card.notes}", ""),
      CardFaces.of(card, de, Direction.Reverse, back = true),
    )
    val plain = card.copy(pronunciation = "", notes = "")
    assertEquals("", CardFaces.of(plain, de, Direction.Reverse, back = true).sub)
    assertEquals("der Schmetterling", CardFaces.of(plain, de, Direction.Forward, back = true).kicker)
  }

  @Test
  fun screenReadersHearTheQuestionOrTheAnswer() {
    assertEquals("der Schmetterling", CardFaces.spoken(card, Direction.Forward, back = false))
    assertEquals("butterfly", CardFaces.spoken(card, Direction.Forward, back = true))
    assertEquals("butterfly", CardFaces.spoken(card, Direction.Reverse, back = false))
    assertEquals("der Schmetterling", CardFaces.spoken(card, Direction.Reverse, back = true))
  }
}
