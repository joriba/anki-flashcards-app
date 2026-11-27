package app.flashcards.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoStoreTest {
  @get:Rule val tmp = TemporaryFolder()
  private val store by lazy { PhotoStore(tmp.newFolder("photos"), tmp.newFolder("cache")) }

  private fun png(w: Int, h: Int): ByteArray {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
    return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
  }

  private fun size(name: String) =
    BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(store.file(name).path, it) }.let { it.outWidth to it.outHeight }

  @Test
  fun largePhotosAreScaledTo512OnTheLongerSide() {
    val bytes = png(2000, 1500)
    val name = store.import { bytes.inputStream() }
    assertTrue(name.endsWith(".jpg"))
    assertEquals(512 to 384, size(name))
  }

  @Test
  fun smallPhotosKeepTheirSize() {
    val bytes = png(300, 200)
    assertEquals(300 to 200, size(store.import { bytes.inputStream() }))
  }

  @Test
  fun eachImportGetsItsOwnName() {
    val bytes = png(10, 10)
    assertNotEquals(store.import { bytes.inputStream() }, store.import { bytes.inputStream() })
  }

  @Test(expected = IOException::class)
  fun notAnImageFails() {
    store.import { "hello".byteInputStream() }
  }

  @Test
  fun sweepRemovesPhotosNoCardUses() {
    val bytes = png(10, 10)
    val keep = store.import { bytes.inputStream() }
    val drop = store.import { bytes.inputStream() }
    store.sweep(setOf(keep))
    assertTrue(store.file(keep).exists())
    assertFalse(store.file(drop).exists())
  }

  @Test
  fun scaledSize() {
    assertEquals(512 to 256, PhotoStore.scaledSize(1024, 512))
    assertEquals(384 to 512, PhotoStore.scaledSize(1500, 2000))
    assertEquals(100 to 50, PhotoStore.scaledSize(100, 50))
  }
}
