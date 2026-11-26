package app.flashcards.ui.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.model.Language
import app.flashcards.ui.newdeck.NewDeckScreen
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Home at the design's 390×844 frame, with the design's numbers, for side-by-side review. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class HomeScreenshotTest {
  @get:Rule val rule = createComposeRule()

  private fun shot(name: String, mode: ThemeMode = ThemeMode.Light, content: @androidx.compose.runtime.Composable () -> Unit) {
    rule.setContent { FlashTheme(mode) { content() } }
    rule.onRoot().captureRoboImage("screenshots/$name.png")
  }

  @Test fun homeLight() = shot("home_light") { HomeScreen(HomeFixtures.ready(), HomeActions()) }

  @Test fun homeDark() = shot("home_dark", ThemeMode.Dark) { HomeScreen(HomeFixtures.ready(), HomeActions()) }

  @Test fun homeMenu() = shot("home_menu") { HomeScreen(HomeFixtures.ready(), HomeActions(), initialMenuOpen = true) }

  @Test fun homeNoDecks() = shot("home_no_decks") { HomeScreen(HomeUiState.NoDecks, HomeActions()) }

  @Test fun newDeck() = shot("new_deck") { NewDeckScreen({}, { _, _, _ -> }, ownLanguage = Language("en")) }
}
