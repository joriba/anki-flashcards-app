package app.flashcards.ui.editor

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.data.ai.Tone
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.AiError
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.Example
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import app.flashcards.domain.model.Language
import app.flashcards.ui.review.ReviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class CardEditorScreenTest {
  @get:Rule val rule = createComposeRule()
  private var closed = 0

  private fun show(model: FakeEditor) =
    model.also { rule.setContent { FlashTheme(ThemeMode.Light) { CardEditorScreen(it, onClose = { closed++ }) } } }

  @Test
  fun newCardSavesOnceTheFrontIsFilledIn() {
    val m = show(FakeEditor())
    rule.onNodeWithText("New card").assertIsDisplayed()
    rule.onNodeWithText("DE ⇄ EN").assertIsDisplayed()
    rule.onNodeWithText("SAVE CARD").assertIsNotEnabled()
    rule.onNodeWithText("SAVE & ADD ANOTHER").assertIsNotEnabled()

    rule.onNodeWithContentDescription("DEUTSCH · FRONT").performTextInput("der Apfel")
    rule.onNodeWithContentDescription("ENGLISH · BACK").performTextInput("apple")
    rule.onNodeWithContentDescription("NOTES").performTextInput("noun")
    rule.onNodeWithContentDescription("IPA").performTextInput("/ˈapfl̩/")
    assertEquals(CardDraft("der Apfel", "apple", "noun", "/ˈapfl̩/"), m.draft)

    rule.onNodeWithText("SAVE & ADD ANOTHER").assertIsEnabled().performClick()
    rule.onNodeWithText("SAVE CARD").performClick()
    assertEquals(listOf("saveAnother", "save"), m.calls)
  }

  @Test
  fun confirmsTheCardJustSavedWhenAddingAnother() {
    val m = show(FakeEditor())
    m.lastSaved = "die Straße"
    rule.onNodeWithText("SAVED “die Straße” · ADD THE NEXT ONE").assertIsDisplayed()
  }

  @Test
  fun eachSideTranslatesIntoTheOtherOnceItHasText() {
    val m = show(FakeEditor().apply { ai = AiStatus.Ready })
    rule.onNodeWithText("Word or phrase in Deutsch").assertIsDisplayed()
    rule.onNodeWithText("Meaning in English").assertIsDisplayed()
    rule.onNodeWithContentDescription("Translate into English").assertIsNotEnabled()
    rule.onNodeWithContentDescription("Translate into Deutsch").assertIsNotEnabled()

    rule.onNodeWithContentDescription("DEUTSCH · FRONT").performTextInput("konnichiwa")
    rule.onNodeWithContentDescription("Translate into English").assertIsEnabled().performClick()
    rule.onNodeWithContentDescription("ENGLISH · BACK").performTextInput("hello")
    // Both filled: either way still works (it replaces the other side).
    rule.onNodeWithContentDescription("Translate into Deutsch").assertIsEnabled().performClick()
    assertEquals(listOf("translate into Back", "translate into Front"), m.calls)
  }

  @Test
  fun japaneseCardsHaveAKanaReadingInsteadOfIpa() {
    show(FakeEditor(deck = ReviewFixtures.deck.copy(front = Language("ja"))))
    rule.onNodeWithText("READING").assertIsDisplayed()
    rule.onNodeWithText("In kana, e.g. がっこう").assertIsDisplayed()
    rule.onNodeWithText("IPA").assertDoesNotExist()
  }

  @Test
  fun aReplacedSideOffersUndo() {
    val m = show(FakeEditor(start = EditorFixtures.typed).apply { ai = AiStatus.Ready; undoSide = Side.Front })
    rule.onNodeWithText("REPLACED").assertIsDisplayed()
    rule.onNodeWithText("UNDO").performClick()
    assertEquals(listOf("undo"), m.calls)
  }

  @Test
  fun aiIsShownButOffUntilAKeyIsSet() {
    show(FakeEditor(start = EditorFixtures.typed.copy(back = "")))
    rule.onNodeWithContentDescription("Translate into English").assertIsNotEnabled()
    rule.onNodeWithText("AI OFF · ADD A KEY IN SETTINGS").assertIsDisplayed()
    // Examples and details each offer it.
    rule.onAllNodesWithText("GENERATE WITH AI").assertCountEquals(2).assertAll(isNotEnabled())
  }

  @Test
  fun writingExamplesByHand() {
    val m = show(FakeEditor(start = EditorFixtures.typed))
    rule.onNodeWithText("No examples yet. Generate them with AI, or write your own.").performScrollTo()
    rule.onNodeWithText("WRITE MY OWN").performScrollTo().performClick()
    rule.onNodeWithContentDescription("Example sentence in Deutsch").performTextInput("Ein Schmetterling!")
    rule.onNodeWithContentDescription("Example translation in English").performTextInput("A butterfly!")
    assertEquals(listOf(Example("Ein Schmetterling!", "A butterfly!")), m.draft.examples)

    rule.onNodeWithText("+ ADD EXAMPLE").performScrollTo().performClick()
    assertEquals(2, m.draft.examples.size)
    rule.onAllRemoveButtons()[0].performScrollTo().performClick()
    assertEquals(listOf(Example("", "")), m.draft.examples)
  }

  private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllRemoveButtons() =
    onAllNodes(androidx.compose.ui.test.hasContentDescription("Remove example"))

  @Test
  fun editingShowsTheCardAndDeletesAfterConfirming() {
    val m = show(FakeEditor(isNew = false, start = EditorFixtures.schmetterling))
    rule.onNodeWithText("Edit card").assertIsDisplayed()
    rule.onNodeWithContentDescription("DEUTSCH · FRONT").assertTextContains("der Schmetterling")
    rule.onNodeWithText("Shown on the front of the card.").performScrollTo().assertIsDisplayed()
    rule.onNodeWithText("CHANGE").performScrollTo().assertIsDisplayed()
    rule.onNodeWithText("Ein Schmetterling landete auf meiner Hand.").performScrollTo()
    rule.onNodeWithText("Origin: From", substring = true).performScrollTo()

    rule.onNodeWithText("DELETE CARD").performClick()
    rule.onNodeWithText("Delete this card?").assertIsDisplayed()
    rule.onNodeWithText("CANCEL").performClick()
    assertEquals(emptyList<String>(), m.calls)
    rule.onNodeWithText("DELETE CARD").performClick()
    rule.onNodeWithText("DELETE").performClick()
    assertEquals(listOf("delete"), m.calls)
  }

  @Test
  fun closingWithoutChangesJustCloses() {
    show(FakeEditor(isNew = false, start = EditorFixtures.schmetterling))
    rule.onNodeWithContentDescription("Close").performClick()
    assertEquals(1, closed)
  }

  @Test
  fun closingWithChangesAsksFirst() {
    show(FakeEditor(isNew = false, start = EditorFixtures.schmetterling))
    rule.onNodeWithContentDescription("ENGLISH · BACK").performTextClearance()
    rule.onNodeWithContentDescription("Close").performClick()
    rule.onNodeWithText("Discard changes?").assertIsDisplayed()
    rule.onNodeWithText("KEEP EDITING").performClick()
    assertEquals(0, closed)
    rule.onNodeWithContentDescription("Close").performClick()
    rule.onNodeWithText("DISCARD").performClick()
    assertEquals(1, closed)
  }

  @Test
  fun removingTheImage() {
    val m = show(FakeEditor(isNew = false, start = EditorFixtures.schmetterling))
    rule.onNodeWithText("REMOVE").performScrollTo().performClick()
    assertNull(m.draft.image)
    rule.onNodeWithText("CHOOSE IMAGE").performScrollTo().assertIsDisplayed()
    rule.onNodeWithText("Add an icon or photo to help you remember the word.").assertIsDisplayed()
  }

  @Test
  fun choosingALibraryIconForTheCard() {
    val m = show(FakeEditor(start = EditorFixtures.typed))
    rule.onNodeWithText("CHOOSE IMAGE").performScrollTo().performClick()

    rule.onNodeWithText("Choose image").assertIsDisplayed()
    rule.onNodeWithText("LIBRARY").assertIsSelected()
    rule.onNodeWithText("1 MATCH FOR “BUTTERFLY”").assertIsDisplayed()
    rule.onNodeWithText("RELATED").assertIsDisplayed()
    rule.onNodeWithContentDescription("BUTTERFLY").performClick()
    rule.onNodeWithContentDescription("BUTTERFLY").assertIsSelected()
    rule.onNodeWithText("Butterfly").assertIsDisplayed() // the "selected" footer
    // Nothing changes on the card until the image is used.
    assertNull(m.draft.image)
    rule.onNodeWithText("USE IMAGE →").performClick()

    assertEquals(CardImage.Library("butterfly"), m.draft.image)
    rule.onNodeWithText("New card").assertIsDisplayed()
  }

  @Test
  fun drawingOptionsWithAiAndChoosingOne() {
    val m = show(FakeEditor(start = EditorFixtures.typed).apply { ai = AiStatus.Ready })
    rule.onNodeWithText("CHOOSE IMAGE").performScrollTo().performClick()
    rule.onNodeWithText("DRAW WITH AI").performClick()
    rule.onNodeWithContentDescription("DESCRIBE THE PICTURE").performTextClearance()
    rule.onNodeWithContentDescription("DESCRIBE THE PICTURE").performTextInput("a butterfly on a flower")
    rule.onNodeWithText("DRAW 4 OPTIONS").performClick()
    assertEquals(listOf("draw a butterfly on a flower"), m.calls)

    m.drawings = EditorFixtures.drawings
    rule.onNodeWithText("4 OPTIONS · TAP TO CHOOSE").assertIsDisplayed()
    rule.onNodeWithText("DRAW AGAIN").assertIsDisplayed()
    rule.onNodeWithContentDescription("GEOMETRIC").performScrollTo().performClick()
    rule.onNodeWithContentDescription("GEOMETRIC").assertIsSelected()
    rule.onNodeWithText("AI · geometric").assertIsDisplayed()
    rule.onNodeWithText("USE IMAGE →").performClick()
    assertEquals(CardImage.Svg(EditorFixtures.drawings[1].svg), m.draft.image)
  }

  @Test
  fun aWordTheLibraryLacksStillStartsTheDescription() {
    show(FakeEditor(start = CardDraft(front = "die Zahnbürste", back = "toothbrush")).apply { ai = AiStatus.Ready })
    rule.onNodeWithText("CHOOSE IMAGE").performScrollTo().performClick()
    rule.onNodeWithText("DRAW WITH AI").performClick()
    rule.onNodeWithContentDescription("DESCRIBE THE PICTURE").assert(hasText("toothbrush"))
  }

  @Test
  fun drawingNeedsAi() {
    show(FakeEditor(start = EditorFixtures.typed))
    rule.onNodeWithText("CHOOSE IMAGE").performScrollTo().performClick()
    rule.onNodeWithText("DRAW WITH AI").performClick()
    rule.onNodeWithText("DRAW 4 OPTIONS").assertIsNotEnabled()
    rule.onNodeWithText("Drawing needs Claude. Add your API key in Settings to turn AI on.").assertExists()
  }

  @Test
  fun anIconBeingDrawnForTheCard() {
    show(FakeEditor(start = EditorFixtures.typed).apply { ai = AiStatus.Ready; running = setOf(AiTask.Image) })
    rule.onNodeWithText("DRAWING AN ICON…").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun closingThePickerKeepsTheImage() {
    val m = show(FakeEditor(isNew = false, start = EditorFixtures.schmetterling))
    rule.onNodeWithText("CHANGE").performScrollTo().performClick()
    rule.onNodeWithContentDescription("BUG").performClick()
    rule.onNodeWithContentDescription("Close").performClick()
    assertEquals(CardImage.Library("butterfly"), m.draft.image)
    rule.onNodeWithText("Edit card").assertIsDisplayed()
  }

  @Test
  fun noImageFromThePicker() {
    val m = show(FakeEditor(isNew = false, start = EditorFixtures.schmetterling))
    rule.onNodeWithText("CHANGE").performScrollTo().performClick()
    rule.onNodeWithText("NO IMAGE").performClick()
    assertNull(m.draft.image)
  }

  @Test
  fun searchingTheLibrary() {
    show(FakeEditor(start = EditorFixtures.typed))
    rule.onNodeWithText("CHOOSE IMAGE").performScrollTo().performClick()
    rule.onNodeWithContentDescription("Search icons").performTextClearance()
    rule.onNodeWithContentDescription("Search icons").performTextInput("vogel")
    rule.onNodeWithText("1 MATCH FOR “VOGEL”").assertIsDisplayed()
    rule.onNodeWithContentDescription("BIRD").assertIsDisplayed()

    rule.onNodeWithContentDescription("Search icons").performTextClearance()
    rule.onNodeWithContentDescription("Search icons").performTextInput("zebra")
    rule.onNodeWithText("Nothing in the library for “zebra”. Let Claude draw it, or pick a photo from your files.").assertIsDisplayed()
    rule.onNodeWithText("DRAW WITH AI →").performClick()
    rule.onNodeWithText("DRAW WITH AI").assertIsSelected()
    rule.onNodeWithText("DRAW 4 OPTIONS").assertIsNotEnabled()
    rule.onNodeWithText("Drawing needs Claude. Add your API key in Settings to turn AI on.").assertIsDisplayed()
  }

  @Test
  fun fileTabExplainsPhotosStayOnTheDevice() {
    show(FakeEditor(start = EditorFixtures.typed))
    rule.onNodeWithText("CHOOSE IMAGE").performScrollTo().performClick()
    rule.onNodeWithText("FILE").performClick()
    rule.onNodeWithText("No file chosen").assertIsDisplayed()
    rule.onNodeWithText("FILES").assertIsEnabled()
    rule.onNodeWithText("Photos are saved on this device and scaled down to 512 px. They are never sent to the AI.").assertIsDisplayed()
  }

  // ---- AI ----

  @Test
  fun aiButtonsWaitForAKey() {
    show(FakeEditor(start = EditorFixtures.frontOnly))
    rule.onNodeWithText("AI OFF · ADD A KEY IN SETTINGS").assertIsDisplayed()
    rule.onNodeWithContentDescription("Translate into English").assertIsNotEnabled()
    rule.onAllNodesWithText("GENERATE WITH AI")[0].performScrollTo().assertIsNotEnabled()
  }

  @Test
  fun withAiTheButtonsWork() {
    val m = show(FakeEditor(start = EditorFixtures.frontOnly).apply { ai = AiStatus.Ready })
    rule.onNodeWithText("ONLINE · CLAUDE").assertIsDisplayed()
    rule.onNodeWithContentDescription("Translate into English").assertIsEnabled().performClick()
    rule.onAllNodesWithText("GENERATE WITH AI")[0].performScrollTo().performClick()
    rule.onAllNodesWithText("GENERATE WITH AI")[1].performScrollTo().performClick()
    assertEquals(listOf("translate into Back", "examples", "details"), m.calls)
  }

  @Test
  fun generatingNeedsAFront() {
    show(FakeEditor().apply { ai = AiStatus.Ready })
    rule.onNodeWithContentDescription("Translate into English").assertIsNotEnabled()
    rule.onAllNodesWithText("GENERATE WITH AI")[0].performScrollTo().assertIsNotEnabled()
  }

  @Test
  fun translationExamplesAndDetailsCanRunTogether() {
    show(
      FakeEditor(start = EditorFixtures.frontOnly).apply {
        ai = AiStatus.Ready
        running = setOf(AiTask.Translate, AiTask.Examples, AiTask.Details)
        translating = Side.Back
      }
    )
    // Busy translating: neither translate button can start another.
    rule.onNodeWithContentDescription("Translate into English").assertIsNotEnabled()
    rule.onNodeWithText("WRITING 1 EXAMPLE…").performScrollTo().assertIsDisplayed()
    rule.onNodeWithText("WRITING DETAILS…").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun anAiFilledSideIsTaggedWithItsAlternatives() {
    val m = show(
      FakeEditor(start = EditorFixtures.typed).apply {
        ai = AiStatus.Ready
        aiFilled = Side.Front
        alternatives = listOf("der Falter", "der Sommervogel")
      }
    )
    rule.onNodeWithText("AI · EDITABLE").assertIsDisplayed()
    rule.onNodeWithText("ALSO").assertIsDisplayed()
    rule.onNodeWithText("der Falter").performClick()
    assertEquals(listOf("pick der Falter"), m.calls)
  }

  @Test
  fun failuresAreExplainedWhereTheyHappened() {
    show(FakeEditor(start = EditorFixtures.frontOnly).apply { ai = AiStatus.Ready; aiFailures = mapOf(AiTask.Examples to AiError.BadKey) })
    rule.onNodeWithText("Claude rejected the API key. Check it in Settings.").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun toneAndCountForExamples() {
    val m = show(FakeEditor(start = EditorFixtures.frontOnly).apply { ai = AiStatus.Ready })
    rule.onNodeWithText("FORMAL").performScrollTo().performClick()
    assertEquals(Tone.Formal, m.tone)
    rule.onNodeWithContentDescription("More examples").performClick()
    rule.onNodeWithContentDescription("More examples").performClick()
    rule.onNodeWithContentDescription("More examples").performClick()
    assertEquals(4, m.exampleCount)
    m.running = setOf(AiTask.Examples)
    rule.onNodeWithText("WRITING 4 EXAMPLES…").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun offlineOnlyIsShown() {
    show(FakeEditor(start = EditorFixtures.frontOnly).apply { ai = AiStatus.OfflineOnly })
    rule.onNodeWithText("OFFLINE ONLY · AI OFF").assertIsDisplayed()
  }
}
