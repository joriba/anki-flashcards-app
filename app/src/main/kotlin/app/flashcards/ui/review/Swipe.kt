package app.flashcards.ui.review

import androidx.compose.ui.graphics.Color
import app.flashcards.domain.srs.Grade
import app.flashcards.ui.theme.FlashColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The four grading swipes: right Know, left Again, up Hard, down Easy (as in the design). */
enum class Swipe(val grade: Grade, val glyph: String) {
  Right(Grade.Know, "→"),
  Left(Grade.Again, "←"),
  Up(Grade.Hard, "↑"),
  Down(Grade.Easy, "↓");

  fun color(c: FlashColors): Color =
    when (this) {
      Right -> c.know
      Left -> c.again
      Up -> c.hard
      Down -> c.easy
    }

  companion object {
    /** Distance (dp) at which a release grades the card. */
    const val THRESHOLD_DP = 110f

    /** The dominant direction of a drag; ties go horizontal, like the design. */
    fun of(dx: Float, dy: Float): Swipe =
      if (abs(dx) >= abs(dy)) (if (dx >= 0) Right else Left) else (if (dy >= 0) Down else Up)

    /** 0…1, how far along to grading the drag is (drives the overlay and hint colours). */
    fun strength(dx: Float, dy: Float): Float = min(1f, max(abs(dx), abs(dy)) / THRESHOLD_DP)

    fun commits(dx: Float, dy: Float): Boolean = max(abs(dx), abs(dy)) >= THRESHOLD_DP

    fun forGrade(grade: Grade): Swipe = entries.first { it.grade == grade }
  }
}
