package app.flashcards.ui.review

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.srs.Grade
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReviewScreenTest {
  @get:Rule val rule = createComposeRule()

  private val grades = mutableListOf<Grade>()
  private val calls = mutableListOf<String>()

  /** Screen with just enough state handling to flip, like the real view model. */
  private fun show(initial: ReviewUiState) {
    var state by mutableStateOf(initial)
    rule.setContent {
      FlashTheme(ThemeMode.Light) {
        ReviewScreen(
          state,
          ReviewActions(
            onBack = { calls += "back" },
            onFlip = { (state as? ReviewUiState.Studying)?.let { state = it.copy(flipped = true) }; calls += "flip" },
            onGrade = { grades += it },
            onEdit = { calls += "edit $it" },
            onDetails = { calls += "details $it" },
            onAskAi = { calls += "ai $it" },
            onNewCard = { calls += "newCard" },
            onSettings = { calls += "settings" },
          ),
        )
      }
    }
  }

  private val question get() = rule.onNodeWithContentDescription("Question: der Schmetterling")
  private val answer get() = rule.onNodeWithContentDescription("Answer: butterfly")

  @Test
  fun frontShowsTheWordSplitFromItsArticle() {
    show(ReviewFixtures.studying())
    rule.onNodeWithText("Deutsch ⇄ English").assertIsDisplayed()
    rule.onNodeWithText("STUDYING DUE CARDS").assertIsDisplayed()
    rule.onNodeWithText("5 LEFT").assertIsDisplayed()
    question.assertIsDisplayed()
    rule.onNode(hasText("der") and hasText("Schmetterling") and hasText("/ˈʃmɛtɐlɪŋ/") and hasText("LEARNING")).assertIsDisplayed()
    rule.onNodeWithText("TAP THE CARD TO FLIP").assertIsDisplayed()
    rule.onNodeWithText("EDIT").assertDoesNotExist()
  }

  @Test
  fun tappingFlipsToTheAnswerAndActions() {
    show(ReviewFixtures.studying())
    question.performClick()
    assertEquals(listOf("flip"), calls)
    answer.assertIsDisplayed()
    rule.onNode(hasText("butterfly") and hasText("Ein Schmetterling landete auf meiner Hand.") and hasText("A butterfly landed on my hand.")).assertExists()
    rule.onNodeWithText("SWIPE TO GRADE").assertIsDisplayed()

    rule.onNodeWithText("EDIT").performClick()
    rule.onNodeWithText("DETAILS").performClick()
    rule.onNodeWithText("ASK AI").performClick()
    assertEquals(listOf("flip", "edit 1", "details 1", "ai 1"), calls)
  }

  @Test
  fun theFrontCannotBeSwipedAway() {
    show(ReviewFixtures.studying())
    question.performTouchInput { swipeRight() }
    assertEquals(emptyList<Grade>(), grades)
  }

  @Test fun swipeRightIsKnow() = swipeGives(Grade.Know) { swipeRight() }

  @Test fun swipeLeftIsAgain() = swipeGives(Grade.Again) { swipeLeft() }

  @Test fun swipeUpIsHard() = swipeGives(Grade.Hard) { swipeUp() }

  @Test fun swipeDownIsEasy() = swipeGives(Grade.Easy) { swipeDown() }

  private fun swipeGives(grade: Grade, gesture: TouchInjectionScope.() -> Unit) {
    show(ReviewFixtures.studying(flipped = true))
    answer.performTouchInput(gesture)
    rule.waitForIdle()
    assertEquals(listOf(grade), grades)
  }

  @Test
  fun aShortDragSnapsBack() {
    show(ReviewFixtures.studying(flipped = true))
    answer.performTouchInput { swipe(center, center + Offset(60.dp.toPx(), 0f), durationMillis = 300) }
    rule.waitForIdle()
    assertEquals(emptyList<Grade>(), grades)
    answer.assertIsDisplayed()
  }

  @Test
  @OptIn(ExperimentalTestApi::class)
  fun screenReadersGradeWithActions() {
    show(ReviewFixtures.studying(flipped = true))
    answer.performCustomAccessibilityActionWithLabel("Hard")
    rule.waitForIdle()
    assertEquals(listOf(Grade.Hard), grades)
  }

  @Test
  fun aheadModeIsLabelled() {
    show(ReviewFixtures.studying(ahead = true))
    rule.onNodeWithText("DUE DONE · STUDYING AHEAD").assertIsDisplayed()
    rule.onNodeWithText("AHEAD").assertIsDisplayed()
  }

  @Test
  fun cardsWithoutArticleOrPicture() {
    show(ReviewFixtures.studying(index = 1)) // "vergessen"
    rule.onNodeWithContentDescription("Question: vergessen").assertIsDisplayed()
  }

  @Test
  fun backAndBottomButtons() {
    show(ReviewFixtures.studying())
    rule.onNodeWithContentDescription("Back").performClick()
    rule.onNodeWithContentDescription("New card").performClick()
    rule.onNodeWithContentDescription("Settings").performClick()
    assertEquals(listOf("back", "newCard", "settings"), calls)
  }

  @Test
  fun emptyDeck() {
    show(ReviewUiState.Nothing(ReviewFixtures.deck))
    rule.onNodeWithText("Nothing to study").assertIsDisplayed()
    rule.onNodeWithContentDescription("New card").performClick()
    assertEquals(listOf("newCard"), calls)
  }
}
