package app.flashcards.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class TranslateDirectionTest {
  @Test
  fun fillsTheEmptySide() {
    assertEquals(TranslateDirection.ToBack, TranslateDirection.of(CardDraft(front = "der Apfel")))
    assertEquals(TranslateDirection.ToFront, TranslateDirection.of(CardDraft(back = "apple")))
    assertEquals(TranslateDirection.ToFront, TranslateDirection.of(CardDraft(front = "  ", back = "apple")))
    assertEquals(TranslateDirection.None, TranslateDirection.of(CardDraft()))
    assertEquals(TranslateDirection.None, TranslateDirection.of(CardDraft(front = "der Apfel", back = "apple")))
  }
}
