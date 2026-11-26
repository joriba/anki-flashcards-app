package app.flashcards.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The design's colour tokens. Every colour in the design is a `light-dark(light, dark)` pair;
 * these are those pairs, named by role.
 */
@Immutable
data class FlashColors(
  /** Page background. */
  val bg: Color,
  /** Primary text, strong borders, filled buttons. */
  val ink: Color,
  /** Secondary text and labels. */
  val muted: Color,
  /** Hairlines and quiet borders. */
  val line: Color,
  /** Grade colours, also used for status (KNOW doubles as "online"/"mature"). */
  val know: Color,
  val again: Color,
  val hard: Color,
  val easy: Color,
  val isDark: Boolean,
) {
  /** Translucent page colour behind menus (rgba(bg, .86) in the design). */
  val scrim: Color get() = bg.copy(alpha = 0.86f)
}

val LightFlashColors =
  FlashColors(
    bg = Color(0xFFFAFAF8),
    ink = Color(0xFF0B0B0A),
    muted = Color(0xFF5E5E58),
    line = Color(0xFFD6D6D0),
    know = Color(0xFF16794A),
    again = Color(0xFFC8321A),
    hard = Color(0xFF8F5F00),
    easy = Color(0xFF1F5ED1),
    isDark = false,
  )

val DarkFlashColors =
  FlashColors(
    bg = Color(0xFF0A0A0B),
    ink = Color(0xFFF4F4F1),
    muted = Color(0xFF9C9C96),
    line = Color(0xFF2A2A2C),
    know = Color(0xFF4FD08E),
    again = Color(0xFFFF7A5C),
    hard = Color(0xFFF0B53F),
    easy = Color(0xFF7DB0FF),
    isDark = true,
  )
