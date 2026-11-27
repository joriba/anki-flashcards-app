package app.flashcards.ui.review

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.model.Direction
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The design's Review frames (Review, ReviewBack, ReviewRight/Left/Up/Down, ReviewDark) at 390×844. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ReviewScreenshotTest {
  @get:Rule val rule = createComposeRule()

  private fun shot(name: String, mode: ThemeMode = ThemeMode.Light, content: @Composable () -> Unit) {
    rule.setContent { FlashTheme(mode) { content() } }
    rule.onRoot().captureRoboImage("screenshots/$name.png")
  }

  @Test fun front() = shot("review_front") { ReviewScreen(ReviewFixtures.studying(), ReviewActions()) }

  @Test fun back() = shot("review_back") { ReviewScreen(ReviewFixtures.studying(flipped = true), ReviewActions()) }

  @Test fun dark() = shot("review_dark", ThemeMode.Dark) { ReviewScreen(ReviewFixtures.studying(), ReviewActions()) }

  @Test fun swipeRight() = shot("review_right") { ReviewScreen(ReviewFixtures.studying(flipped = true), ReviewActions(), previewDrag = Swipe.Right) }

  @Test fun swipeLeft() = shot("review_left") { ReviewScreen(ReviewFixtures.studying(flipped = true), ReviewActions(), previewDrag = Swipe.Left) }

  @Test fun swipeUp() = shot("review_up") { ReviewScreen(ReviewFixtures.studying(flipped = true), ReviewActions(), previewDrag = Swipe.Up) }

  @Test fun swipeDown() = shot("review_down", ThemeMode.Dark) { ReviewScreen(ReviewFixtures.studying(flipped = true), ReviewActions(), previewDrag = Swipe.Down) }

  @Test fun ahead() = shot("review_ahead") { ReviewScreen(ReviewFixtures.studying(ahead = true, index = 1), ReviewActions()) }

  @Test fun reverseFront() = shot("review_reverse_front") { ReviewScreen(ReviewFixtures.studying(direction = Direction.Reverse), ReviewActions()) }

  @Test fun reverseBack() = shot("review_reverse_back") { ReviewScreen(ReviewFixtures.studying(flipped = true, direction = Direction.Reverse), ReviewActions()) }
}
