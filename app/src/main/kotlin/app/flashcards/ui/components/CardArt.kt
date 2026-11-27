package app.flashcards.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import app.flashcards.domain.model.CardImage
import app.flashcards.ui.icons.CardIcon
import app.flashcards.ui.icons.svgToImageVector

/** A card's picture as a tintable line drawing, or null (none, unreadable SVG, or a photo). */
@Composable
fun rememberCardArt(image: CardImage?): ImageVector? =
  remember(image) {
    when (image) {
      is CardImage.Library -> CardIcon.fromKey(image.key)?.vector
      is CardImage.Svg -> runCatching { svgToImageVector("custom", image.svg) }.getOrNull()
      // Photos arrive with the image picker.
      is CardImage.Photo, null -> null
    }
  }
