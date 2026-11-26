package app.flashcards.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.isHeading
import androidx.compose.material3.Text
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.ui.icons.UiIcons
import app.flashcards.ui.theme.DarkFlashColors
import app.flashcards.ui.theme.Flash
import app.flashcards.ui.theme.FlashColors
import app.flashcards.ui.theme.FlashTheme
import app.flashcards.ui.theme.LightFlashColors
import app.flashcards.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComponentsTest {
  @get:Rule val rule = createComposeRule()

  private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

  @Test
  fun buttonInvokesOnClick() {
    var clicks = 0
    rule.setContent { FlashTheme(ThemeMode.Light) { FlashButton("SAVE CARD", { clicks++ }) } }
    rule.onNodeWithText("SAVE CARD").assertHasClickAction().assert(hasRole(Role.Button)).performClick()
    assertEquals(1, clicks)
  }

  @Test
  fun disabledButtonIgnoresClicks() {
    var clicks = 0
    rule.setContent { FlashTheme(ThemeMode.Light) { FlashButton("SAVE CARD", { clicks++ }, enabled = false) } }
    rule.onNodeWithText("SAVE CARD").assertIsNotEnabled().performClick()
    assertEquals(0, clicks)
  }

  @Test
  fun loadingButtonIgnoresClicksButStaysVisible() {
    var clicks = 0
    rule.setContent { FlashTheme(ThemeMode.Light) { FlashButton("TRANSLATING…", { clicks++ }, loading = true) } }
    rule.onNodeWithText("TRANSLATING…").assertIsDisplayed().performClick()
    assertEquals(0, clicks)
  }

  @Test
  fun iconButtonsExposeTheirLabelToAccessibility() {
    var newCard = 0
    var back = 0
    rule.setContent {
      FlashTheme(ThemeMode.Light) {
        Column {
          ShadowIconButton(UiIcons.Plus, "New card", { newCard++ })
          BareIconButton(UiIcons.Back, "Back to home", { back++ })
        }
      }
    }
    rule.onNodeWithContentDescription("New card").performClick()
    rule.onNodeWithContentDescription("Back to home").performClick()
    assertEquals(1 to 1, newCard to back)
  }

  @Test
  fun segmentedControlSelectsOneOption() {
    rule.setContent {
      FlashTheme(ThemeMode.Light) {
        var sel by remember { mutableIntStateOf(0) }
        SegmentedControl(listOf("ALL", "DUE", "NEW", "MATURE"), sel, { sel = it })
      }
    }
    rule.onNodeWithText("ALL").assertIsSelected()
    rule.onNodeWithText("NEW").assertIsNotSelected().performClick()
    rule.onNodeWithText("NEW").assertIsSelected()
    rule.onNodeWithText("ALL").assertIsNotSelected()
  }

  @Test
  fun underlineTabsSwitchSelection() {
    rule.setContent {
      FlashTheme(ThemeMode.Light) {
        var sel by remember { mutableIntStateOf(0) }
        UnderlineTabs(listOf("LIBRARY", "DRAW WITH AI", "FILE"), sel, { sel = it })
      }
    }
    rule.onNodeWithText("FILE").performClick().assertIsSelected()
    rule.onNodeWithText("LIBRARY").assertIsNotSelected()
  }

  @Test
  fun switchTogglesAndReportsState() {
    rule.setContent {
      FlashTheme(ThemeMode.Light) {
        var on by remember { mutableStateOf(false) }
        FlashSwitch(on, { on = it }, "Offline only")
      }
    }
    rule.onNodeWithContentDescription("Offline only").assert(hasRole(Role.Switch)).assertIsOff().performClick()
    rule.onNodeWithContentDescription("Offline only").assertIsOn()
  }

  @Test
  fun stepperCallsBothDirections() {
    rule.setContent {
      FlashTheme(ThemeMode.Light) {
        var n by remember { mutableIntStateOf(2) }
        Stepper(n, { n-- }, { n++ }, decrementLabel = "Fewer examples", incrementLabel = "More examples")
      }
    }
    rule.onNodeWithContentDescription("More examples").performClick().performClick()
    rule.onNodeWithText("4").assertIsDisplayed()
    rule.onNodeWithContentDescription("Fewer examples").performClick()
    rule.onNodeWithText("3").assertIsDisplayed()
  }

  @Test
  fun textFieldShowsPlaceholderUntilTyping() {
    rule.setContent {
      FlashTheme(ThemeMode.Light) {
        var q by remember { mutableStateOf("") }
        FlashTextField(q, { q = it }, placeholder = "Search front, back or notes")
      }
    }
    rule.onNodeWithText("Search front, back or notes").assertIsDisplayed()
    rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("apfel")
    rule.onNode(androidx.compose.ui.test.hasSetTextAction()).assertTextEquals("apfel")
    rule.onNodeWithText("Search front, back or notes").assertDoesNotExist()
  }

  @Test
  fun topBarTitleIsAHeadingAndBackWorks() {
    var back = 0
    rule.setContent { FlashTheme(ThemeMode.Light) { FlashTopBar(onBack = { back++ }) { TopBarTitle("Settings") } } }
    rule.onNode(isHeading()).assertTextEquals("Settings")
    rule.onNodeWithContentDescription("Back").assertIsEnabled().performClick()
    assertEquals(1, back)
  }

  @Test
  fun themeModeSelectsMatchingColours() {
    val seen = mutableListOf<FlashColors>()
    rule.setContent {
      Column {
        FlashTheme(ThemeMode.Light) { seen += Flash.colors; Text("l") }
        FlashTheme(ThemeMode.Dark) { seen += Flash.colors; Text("d") }
      }
    }
    rule.waitForIdle()
    assertEquals(LightFlashColors, seen.first { !it.isDark })
    assertEquals(DarkFlashColors, seen.first { it.isDark })
  }
}
