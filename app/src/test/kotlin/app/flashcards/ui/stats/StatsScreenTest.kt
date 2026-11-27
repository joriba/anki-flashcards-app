package app.flashcards.ui.stats

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.stats.DayStats
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StatsScreenTest {
  @get:Rule val rule = createComposeRule()
  private val picked = mutableListOf<LocalDate>()
  private var backs = 0

  private fun show(state: StatsUiState) =
    rule.setContent { FlashTheme(ThemeMode.Light) { StatsScreen(state, StatsActions(onBack = { backs++ }, onSelect = { picked += it })) } }

  @Test
  fun aPastDay() {
    show(StatsFixtures.studied())
    rule.onNodeWithText("Statistics").assertIsDisplayed()
    rule.onNodeWithText("DEUTSCH ⇄ ENGLISH").assertIsDisplayed()
    rule.onNodeWithText("Tuesday 24 Nov").assertIsDisplayed()
    rule.onNodeWithText("31 CARDS · 14 MIN").assertIsDisplayed()
    rule.onNode(hasText("84%") and hasText("RECALLED")).assertIsDisplayed()
    rule.onNode(hasText("Know") and hasText("20")).assertExists()
    rule.onNode(hasText("Again") and hasText("5")).assertExists()
    rule.onNode(hasText("REVIEW") and hasText(" 19")).assertExists()
    rule.onNodeWithContentDescription("Tuesday 24 Nov").assertIsSelected()
  }

  @Test
  fun todayNamesTheDateInTheSubtitle() {
    show(StatsFixtures.studied(StatsFixtures.today))
    rule.onNodeWithText("Today").assertIsDisplayed()
    rule.onNodeWithText("THURSDAY 26 NOV · 31 CARDS · 14 MIN").assertIsDisplayed()
  }

  @Test
  fun anEmptyDayHasNoRecallRate() {
    val empty = DayStats(StatsFixtures.today, 0, 0, null, emptyMap(), 0, 0, 0)
    show(StatsFixtures.studied(StatsFixtures.today, empty))
    rule.onNode(hasText("—") and hasText("RECALLED")).assertIsDisplayed()
  }

  @Test
  fun upcomingDays() {
    show(StatsFixtures.upcoming())
    rule.onNodeWithText("Tomorrow").assertIsDisplayed()
    rule.onNodeWithText("FRIDAY 27 NOV").assertIsDisplayed()
    rule.onNode(hasText("9") and hasText("CARDS COME BACK ON THIS DAY")).assertIsDisplayed()
  }

  @Test
  fun laterDaysAreUpcoming() {
    show(StatsFixtures.upcoming(StatsFixtures.today.plusDays(2), 14))
    rule.onNodeWithText("Saturday 28 Nov").assertIsDisplayed()
    rule.onNodeWithText("UPCOMING").assertIsDisplayed()
  }

  @Test
  fun pickingDaysAndBack() {
    show(StatsFixtures.studied())
    rule.onNodeWithContentDescription("Monday 23 Nov").performClick()
    rule.onNodeWithContentDescription("Sunday 29 Nov").performClick()
    rule.onNodeWithContentDescription("Back").performClick()
    assertEquals(listOf(LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 29)), picked)
    assertEquals(1, backs)
  }
}
