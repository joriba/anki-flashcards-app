package app.flashcards.ui.stats

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.ui.deck.DeckActions
import app.flashcards.ui.deck.DeckFixtures
import app.flashcards.ui.deck.DeckScreen
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Deck.html and Day.html frames at 390×844. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class StatsScreenshotTest {
  @get:Rule val rule = createComposeRule()

  private fun shot(name: String, mode: ThemeMode = ThemeMode.Light, content: @Composable () -> Unit) {
    rule.setContent { FlashTheme(mode) { content() } }
    rule.onRoot().captureRoboImage("screenshots/$name.png")
  }

  @Test fun deck() = shot("deck_light") { DeckScreen(DeckFixtures.ready(), DeckActions()) }

  @Test fun deckDark() = shot("deck_dark", ThemeMode.Dark) { DeckScreen(DeckFixtures.ready(), DeckActions()) }

  @Test fun statsPast() = shot("stats_past") { StatsScreen(StatsFixtures.studied(), StatsActions()) }

  @Test fun statsFuture() = shot("stats_future") { StatsScreen(StatsFixtures.upcoming(), StatsActions()) }

  @Test fun statsDark() = shot("stats_dark", ThemeMode.Dark) { StatsScreen(StatsFixtures.studied(StatsFixtures.today), StatsActions()) }
}
