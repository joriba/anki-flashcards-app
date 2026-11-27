package app.flashcards.ui.editor

import androidx.compose.runtime.Composable
import app.flashcards.data.ai.AiStatus
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.model.CardImage
import app.flashcards.ui.details.DetailsActions
import app.flashcards.ui.details.DetailsFixtures
import app.flashcards.ui.details.DetailsScreen
import app.flashcards.ui.review.ReviewFixtures
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Create.html, IconPicker.html and Details.html frames at 390×844. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class EditorScreenshotTest {
  @get:Rule val rule = createComposeRule()

  private fun shot(name: String, mode: ThemeMode = ThemeMode.Light, content: @Composable () -> Unit) {
    rule.setContent { FlashTheme(mode) { content() } }
    rule.onRoot().captureRoboImage("screenshots/$name.png")
  }

  private fun picker(tab: PickerTab, current: CardImage? = CardImage.Library("butterfly"), ai: PickerAi = PickerAi()) =
    @Composable {
      ImagePicker("der Schmetterling", "butterfly", ReviewFixtures.deck, current, { _, _ -> }, {}, {}, ai = ai, initialTab = tab)
    }

  @Test fun newEmpty() = shot("editor_new_empty") { CardEditorScreen(FakeEditor(), {}) }

  @Test fun newFrontOnly() = shot("editor_new_front_only") { CardEditorScreen(FakeEditor(start = EditorFixtures.frontOnly), {}) }

  @Test fun newTyped() = shot("editor_new_typed") { CardEditorScreen(FakeEditor(start = EditorFixtures.typed), {}) }

  @Test fun edit() = shot("editor_edit") { CardEditorScreen(FakeEditor(isNew = false, start = EditorFixtures.schmetterling), {}) }

  @Test fun editDark() = shot("editor_edit_dark", ThemeMode.Dark) { CardEditorScreen(FakeEditor(isNew = false, start = EditorFixtures.schmetterling), {}) }

  /** The design's CreateResult frame: the front translated by Claude, with alternatives. */
  @Test fun aiResult() = shot("editor_ai_result") {
    CardEditorScreen(
      FakeEditor(start = EditorFixtures.typed.copy(pronunciation = "/ˈʃmɛtɐlɪŋ/")).apply {
        ai = AiStatus.Ready
        aiFilled = Side.Front
        alternatives = listOf("der Falter", "der Sommervogel")
      },
      {},
    )
  }

  @Test fun aiTranslating() = shot("editor_ai_translating", ThemeMode.Dark) {
    CardEditorScreen(FakeEditor(start = EditorFixtures.frontOnly).apply { ai = AiStatus.Ready; running = setOf(AiTask.Translate, AiTask.Examples, AiTask.Details); translating = Side.Back }, {})
  }

  @Test fun pickerLibrary() = shot("picker_library", content = picker(PickerTab.Library))

  @Test fun pickerAi() = shot("picker_ai", content = picker(PickerTab.Ai))

  @Test fun pickerAiDrawn() =
    shot(
      "picker_ai_drawn",
      content =
        picker(PickerTab.Ai, current = CardImage.Svg(EditorFixtures.drawings[1].svg), ai = PickerAi(AiStatus.Ready, EditorFixtures.drawings)),
    )

  @Test fun pickerAiDrawing() =
    shot("picker_ai_drawing", ThemeMode.Dark, picker(PickerTab.Ai, current = null, ai = PickerAi(AiStatus.Ready, drawing = true)))

  @Test fun editorDrawingAnIcon() = shot("editor_drawing_icon") {
    CardEditorScreen(FakeEditor(start = EditorFixtures.typed).apply { ai = AiStatus.Ready; running = setOf(AiTask.Image) }, {})
  }

  @Test fun pickerFile() = shot("picker_file", content = picker(PickerTab.File, current = null))

  @Test fun details() = shot("details") { DetailsScreen(DetailsFixtures.ready(), DetailsActions()) }

  @Test fun detailsDark() = shot("details_dark", ThemeMode.Dark) { DetailsScreen(DetailsFixtures.ready(), DetailsActions()) }
}
