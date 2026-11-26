package app.flashcards.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.flashcards.R

/** The three bundled variable fonts, instantiated at the weights the design uses. */
@OptIn(ExperimentalTextApi::class)
object FlashFonts {
  private fun variable(res: Int, vararg weights: Int): FontFamily =
    FontFamily(
      weights.map { w ->
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
      }
    )

  /** Space Grotesk: headings, words on cards, big numbers. */
  val Display: FontFamily = variable(R.font.space_grotesk, 400, 500, 600)

  /** Inter: body copy. */
  val Body: FontFamily = variable(R.font.inter, 400, 500, 600)

  /** JetBrains Mono: labels, buttons, metadata. */
  val Mono: FontFamily = variable(R.font.jetbrains_mono, 400, 500)
}

/**
 * Text styles. The design uses many one-off sizes, so styles are built from three helpers
 * (sizes and tracking in the design's px, which map 1:1 to sp), plus named styles for the
 * recurring roles.
 */
object FlashType {
  fun display(size: Float, weight: Int = 500, tracking: Float = 0f, lineHeight: Float? = null) =
    TextStyle(
      fontFamily = FlashFonts.Display,
      fontWeight = FontWeight(weight),
      fontSize = size.sp,
      letterSpacing = tracking.sp,
      lineHeight = lineHeight?.let { (size * it).sp } ?: TextUnit.Unspecified,
    )

  fun mono(size: Float, tracking: Float = 0f, weight: Int = 400) =
    TextStyle(
      fontFamily = FlashFonts.Mono,
      fontWeight = FontWeight(weight),
      fontSize = size.sp,
      letterSpacing = tracking.sp,
    )

  fun body(size: Float, weight: Int = 400, lineHeight: Float? = null) =
    TextStyle(
      fontFamily = FlashFonts.Body,
      fontWeight = FontWeight(weight),
      fontSize = size.sp,
      lineHeight = lineHeight?.let { (size * it).sp } ?: TextUnit.Unspecified,
    )

  /** Screen titles ("Statistics", "Settings", …). */
  val ScreenTitle = display(22f, 600, -0.5f)

  /** Section labels ("DUE TODAY", "API KEY", …). */
  val Label = mono(11f, 0.8f)

  /** Small metadata ("14 OF 14 CARDS", tags). */
  val Micro = mono(10f, 0.6f)

  /** Text inside buttons. */
  val Button = mono(12f, 0.6f)

  /** Default reading text. */
  val Body = body(15f)

  /** Secondary explanatory text. */
  val Caption = body(13f, lineHeight = 1.45f)
}
