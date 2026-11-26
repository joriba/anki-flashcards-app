package app.flashcards.ui.review

import app.flashcards.domain.srs.Grade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeTest {
  @Test
  fun directionsMapToTheDesignsGrades() {
    assertEquals(Grade.Know, Swipe.of(120f, 30f).grade)
    assertEquals(Grade.Again, Swipe.of(-120f, 30f).grade)
    assertEquals(Grade.Hard, Swipe.of(10f, -120f).grade)
    assertEquals(Grade.Easy, Swipe.of(-10f, 120f).grade)
    // A perfect diagonal counts as horizontal.
    assertEquals(Swipe.Right, Swipe.of(50f, 50f))
  }

  @Test
  fun gradesOnlyPastTheThreshold() {
    assertFalse(Swipe.commits(109f, -40f))
    assertTrue(Swipe.commits(0f, -110f))
    assertEquals(0.5f, Swipe.strength(-55f, 10f))
    assertEquals(1f, Swipe.strength(300f, 0f))
  }

  @Test
  fun everyGradeHasOneSwipe() {
    assertEquals(Grade.entries.toSet(), Grade.entries.map { Swipe.forGrade(it).grade }.toSet())
  }
}
