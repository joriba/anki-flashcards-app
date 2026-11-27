package app.flashcards.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptDefaults
import app.flashcards.domain.prompts.PromptKind
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserPrefsTest {
  @get:Rule val tmp = TemporaryFolder()
  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val prefs by lazy { UserPrefs(PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "p.preferences_pb") }) }
  private val de = Language("de")
  private val ja = Language("ja")

  @After fun tearDown() = scope.cancel()

  @Test
  fun switchesStartOff() = runTest {
    assertFalse(prefs.offlineOnly.first())
    assertFalse(prefs.aiWifiOnly.first())
    prefs.setOfflineOnly(true)
    prefs.setAiWifiOnly(true)
    assertTrue(prefs.offlineOnly.first())
    assertTrue(prefs.aiWifiOnly.first())
  }

  @Test
  fun promptsAreTheDefaultsUntilChanged() = runTest {
    val p = prefs.prompt(de, PromptKind.Translate).first()
    assertEquals(PromptDefaults.text(de, PromptKind.Translate), p.text)
    assertFalse(p.custom)
    assertEquals(emptyMap<String, Int>(), prefs.customPromptCounts.first())
  }

  @Test
  fun customPromptsArePerLanguageAndKind() = runTest {
    prefs.setPrompt(de, PromptKind.Translate, "Mine")
    prefs.setPrompt(de, PromptKind.Chat, "Chat")
    prefs.setPrompt(ja, PromptKind.Icon, "Icon")
    assertEquals(prefs.prompt(de, PromptKind.Translate).first().text, "Mine")
    assertTrue(prefs.prompt(de, PromptKind.Translate).first().custom)
    assertFalse(prefs.prompt(ja, PromptKind.Translate).first().custom)
    assertEquals(mapOf("de" to 2, "ja" to 1), prefs.customPromptCounts.first())
  }

  @Test
  fun savingTheDefaultTextOrNullResets() = runTest {
    prefs.setPrompt(de, PromptKind.Details, "Mine")
    prefs.setPrompt(de, PromptKind.Details, PromptDefaults.text(de, PromptKind.Details))
    assertFalse(prefs.prompt(de, PromptKind.Details).first().custom)
    prefs.setPrompt(de, PromptKind.Details, "Mine")
    prefs.setPrompt(de, PromptKind.Details, null)
    assertFalse(prefs.prompt(de, PromptKind.Details).first().custom)
  }
}
