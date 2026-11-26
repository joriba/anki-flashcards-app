package app.flashcards.ui.components

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Renders the component gallery at the design's 390dp phone width.
 * `./gradlew recordRoborazziDebug` writes PNGs to app/screenshots/;
 * `./gradlew verifyRoborazziDebug` fails if rendering drifts from them.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h1400dp-xxhdpi")
class GalleryScreenshotTest {
  @get:Rule val rule = createComposeRule()

  @Test
  fun galleryLight() {
    rule.setContent { FlashTheme(ThemeMode.Light) { ComponentGallery() } }
    rule.onRoot().captureRoboImage("screenshots/gallery_light.png")
  }

  @Test
  fun galleryDark() {
    rule.setContent { FlashTheme(ThemeMode.Dark) { ComponentGallery() } }
    rule.onRoot().captureRoboImage("screenshots/gallery_dark.png")
  }
}
