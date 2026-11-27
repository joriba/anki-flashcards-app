package app.flashcards.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import app.flashcards.data.PhotoStore
import app.flashcards.domain.model.CardImage
import app.flashcards.ui.icons.CardIcon
import app.flashcards.ui.icons.svgToImageVector
import app.flashcards.ui.theme.Flash
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where card photos live; provided by the app (absent in previews and most tests). */
val LocalPhotoStore = staticCompositionLocalOf<PhotoStore?> { null }

/** A card's picture, resolved for drawing. */
sealed interface CardPicture {
  /** Line drawing (library icon or AI SVG), tinted with the text colour. */
  data class Drawing(val vector: ImageVector) : CardPicture

  data class Photo(val file: File) : CardPicture
}

/** Null when there's nothing to draw (no image, unknown icon, unreadable SVG, no photo store). */
@Composable
fun rememberCardPicture(image: CardImage?): CardPicture? {
  val photos = LocalPhotoStore.current
  return remember(image, photos) {
    when (image) {
      is CardImage.Library -> CardIcon.fromKey(image.key)?.vector?.let(CardPicture::Drawing)
      is CardImage.Svg -> runCatching { svgToImageVector("custom", image.svg) }.getOrNull()?.let(CardPicture::Drawing)
      is CardImage.Photo -> photos?.file(image.fileName)?.let(CardPicture::Photo)
      null -> null
    }
  }
}

/** Draws [picture] in a [size] square: drawings tinted, photos cropped to fill. */
@Composable
fun CardPictureView(picture: CardPicture, size: Dp, modifier: Modifier = Modifier, tint: Color = Flash.colors.ink) {
  when (picture) {
    is CardPicture.Drawing -> FlashIcon(picture.vector, contentDescription = null, modifier = modifier, size = size, tint = tint)
    is CardPicture.Photo -> {
      val bitmap by
        produceState<ImageBitmap?>(null, picture.file) {
          value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(picture.file.path)?.asImageBitmap() }
        }
      bitmap?.let { Image(it, contentDescription = null, modifier = modifier.size(size), contentScale = ContentScale.Crop) }
    }
  }
}
