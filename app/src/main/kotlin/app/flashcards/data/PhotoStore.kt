package app.flashcards.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Card photos, kept on the device only (the design: "never sent to the AI"). Each import is
 * turned upright, scaled so its longer side is at most [MAX_SIDE] px, and saved as JPEG under a
 * random name; cards refer to it by that name ([app.flashcards.domain.model.CardImage.Photo]).
 */
class PhotoStore(private val dir: File, private val cacheDir: File) {
  fun file(name: String): File = File(dir, name)

  /**
   * Imports a photo. [open] is called twice (once for the size and orientation, once to decode),
   * as streams from content providers can't be rewound. Returns the stored file name.
   */
  fun import(open: () -> InputStream): String {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Not an image")
    val rotation = runCatching { open().use { ExifInterface(it).rotationDegrees } }.getOrDefault(0)

    // Decode at a power-of-two reduction near the target, then scale exactly.
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
    val decoded =
      open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        ?: throw IOException("Could not decode image")
    val scale = MAX_SIDE.toFloat() / max(decoded.width, decoded.height)
    val matrix = Matrix().apply {
      if (scale < 1f) postScale(scale, scale)
      if (rotation != 0) postRotate(rotation.toFloat())
    }
    val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)

    dir.mkdirs()
    val name = "${UUID.randomUUID()}.jpg"
    File(dir, name).outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    return name
  }

  fun delete(name: String) {
    File(dir, name).delete()
  }

  /** Removes photos no card refers to (picked but never saved, or replaced). */
  fun sweep(inUse: Set<String>) {
    dir.listFiles()?.filter { it.name !in inUse }?.forEach { it.delete() }
  }

  /** A fresh file for the camera app to write into; import it with [import] afterwards. */
  fun cameraTarget(): File = File(cacheDir, "camera").apply { mkdirs() }.let { File(it, "shot.jpg") }

  companion object {
    const val MAX_SIDE = 512

    /** Pixel size [import] produces for a [w]×[h] image (before any rotation). */
    fun scaledSize(w: Int, h: Int): Pair<Int, Int> {
      val s = MAX_SIDE.toFloat() / max(w, h)
      return if (s >= 1f) w to h else (w * s).roundToInt() to (h * s).roundToInt()
    }
  }
}
