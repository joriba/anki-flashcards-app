package app.flashcards.ui.editor

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import app.flashcards.testing.FakeAi
import app.flashcards.data.ai.Tone
import app.flashcards.data.ai.AiStatus
import app.flashcards.data.ai.AiError
import app.flashcards.data.InMemoryApiKeyStore
import app.flashcards.AppContainer
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.domain.model.Example
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.Grade
import app.flashcards.testing.TestClock
import app.flashcards.testing.testContainer
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class CardEditorViewModelTest {
  @get:Rule val tmp = TemporaryFolder()
  private val clock = TestClock(java.time.Instant.EPOCH).apply { setLocal("2026-11-26T09:00") }
  private lateinit var app: AppContainer
  private var deckId = 0L
  private val ai = FakeAi()
  private val keys = InMemoryApiKeyStore("sk-ant-test")

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    app = testContainer(tmp.root, clock, ai = ai, keys = keys)
    deckId = kotlinx.coroutines.runBlocking { app.repository.createDeck(Language("de"), Language("en")).id }
  }

  @After
  fun tearDown() {
    app.db.close()
    Dispatchers.resetMain()
  }

  /** The view model's state is snapshot state written from Room callbacks; poll until it holds. */
  private suspend fun until(what: () -> Boolean) =
    withContext(Dispatchers.Default) { withTimeout(5_000) { while (!what()) delay(5) } }

  private fun editor(cardId: Long? = null) = CardEditorViewModel(app.repository, app.photos, deckId, cardId, app.assistant, app.aiGate)

  private suspend fun cards() = app.repository.observeCards(deckId).first()

  @Test
  fun newCardSavesOnceTheFrontHasText() = runTest {
    val vm = editor()
    until { vm.loaded }
    assertTrue(vm.isNew)
    assertEquals(deckId, vm.deck!!.id)
    assertFalse(vm.canSave)
    assertFalse(vm.hasChanges)

    vm.setFront("  ")
    assertFalse(vm.canSave) // blank doesn't count
    vm.setFront(" der Apfel ")
    vm.setBack("apple")
    vm.setNotes("noun · masc.")
    vm.setPronunciation("/ˈapfl̩/")
    vm.setImage(CardImage.Library("apple"))
    vm.addExample()
    vm.setExample(0, Example("Ich esse einen Apfel.", "I eat an apple."))
    vm.addExample() // left empty: dropped on save
    assertTrue(vm.canSave && vm.hasChanges)

    vm.save()
    until { vm.result == EditorResult.Saved }
    val card = cards().single()
    assertEquals("der Apfel", card.front)
    assertEquals("apple", card.back)
    assertEquals("noun · masc.", card.notes)
    assertEquals("/ˈapfl̩/", card.pronunciation)
    assertEquals(CardImage.Library("apple"), card.image)
    assertEquals(listOf(Example("Ich esse einen Apfel.", "I eat an apple.")), card.examples)
    assertFalse(vm.hasChanges)
  }

  @Test
  fun saveAndAddAnotherStartsAFreshCard() = runTest {
    val vm = editor()
    until { vm.loaded }
    vm.setFront("die Straße")
    vm.save(addAnother = true)
    until { vm.lastSaved == "die Straße" }
    assertNull(vm.result) // stays open
    assertEquals(CardDraft(), vm.draft)
    vm.setFront("der Apfel")
    assertNull(vm.lastSaved) // the confirmation goes away once typing starts
    vm.save(addAnother = true)
    until { vm.lastSaved == "der Apfel" }
    assertEquals(setOf("die Straße", "der Apfel"), cards().map { it.front }.toSet())
  }

  @Test
  fun editingKeepsTheScheduleAndSavesChanges() = runTest {
    val created = app.repository.addCard(deckId, CardContent("der Apfel", "apple"))
    app.repository.grade(created.id, Grade.Easy, 1_000)
    val before = app.repository.card(created.id)!!
    val vm = editor(created.id)
    until { vm.loaded }
    assertFalse(vm.isNew)
    assertEquals("der Apfel", vm.draft.front)
    assertTrue(vm.canSave)
    assertFalse(vm.hasChanges)

    vm.setBack("apple (fruit)")
    assertTrue(vm.hasChanges)
    vm.setBack("apple")
    assertFalse(vm.hasChanges) // back to how it was

    vm.setBack("apple, the fruit")
    vm.save()
    until { vm.result == EditorResult.Saved }
    val after = app.repository.card(created.id)!!
    assertEquals("apple, the fruit", after.back)
    assertEquals(before.srs, after.srs)
  }

  @Test
  fun deletingRemovesTheCard() = runTest {
    val created = app.repository.addCard(deckId, CardContent("der Apfel", "apple"))
    val vm = editor(created.id)
    until { vm.loaded }
    vm.delete()
    until { vm.result == EditorResult.Deleted }
    assertNull(app.repository.card(created.id))
  }

  @Test
  fun newCardsCantBeDeleted() = runTest {
    val vm = editor()
    until { vm.loaded }
    vm.delete()
    assertFalse(vm.busy)
    assertNull(vm.result)
  }

  @Test
  fun missingCardOrDeckClosesTheEditor() = runTest {
    val noCard = editor(cardId = 999)
    until { noCard.result == EditorResult.Missing }
    assertFalse(noCard.loaded)
    val noDeck = CardEditorViewModel(app.repository, app.photos, 999, null, app.assistant, app.aiGate)
    until { noDeck.result == EditorResult.Missing }
  }

  @Test
  fun editingDetailsRecordsWhoWroteThem() = runTest {
    val ai = app.repository.addCard(deckId, CardContent("der Apfel", "apple", details = "Origin: old", detailsOrigin = DetailsOrigin.Ai))
    val vm = editor(ai.id)
    until { vm.loaded }
    vm.setDetails("Origin: older")
    assertEquals(DetailsOrigin.AiEdited, vm.draft.detailsOrigin)

    val fresh = editor()
    until { fresh.loaded }
    fresh.setDetails("Memory hook: an apple a day")
    assertEquals(DetailsOrigin.User, fresh.draft.detailsOrigin)
    // Clearing them again saves no origin.
    fresh.setFront("der Apfel")
    fresh.setDetails("  ")
    assertEquals(DetailsOrigin.None, fresh.draft.toContent().detailsOrigin)
  }

  @Test
  fun photosAreImportedAndReplacedOnesDeleted() = runTest {
    val png = ByteArrayOutputStream().also { Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    val vm = editor()
    until { vm.loaded }
    var first: CardImage.Photo? = null
    vm.importPhoto({ png.inputStream() }) { first = it }
    until { first != null }
    assertTrue(app.photos.file(first!!.fileName).exists())

    var broken: CardImage.Photo? = CardImage.Photo("x")
    vm.importPhoto({ "not a picture".byteInputStream() }) { broken = it }
    until { broken == null }

    vm.setFront("das Foto")
    vm.setImage(first)
    vm.save()
    until { vm.result == EditorResult.Saved }
    val id = cards().single().id

    // Editing: a new photo replaces the old one, whose file goes away on save.
    val edit = editor(id)
    until { edit.loaded }
    var second: CardImage.Photo? = null
    edit.importPhoto({ png.inputStream() }) { second = it }
    until { second != null }
    edit.setImage(second)
    edit.save()
    until { edit.result == EditorResult.Saved }
    assertFalse(app.photos.file(first!!.fileName).exists())
    assertTrue(app.photos.file(second!!.fileName).exists())
    assertEquals(setOf(second!!.fileName), app.repository.photosInUse())
    assertNotNull(app.repository.card(id)!!.image)
  }

  // ---- AI ----

  private suspend fun readyEditor(cardId: Long? = null) = editor(cardId).also { vm -> until { vm.loaded && vm.ai == AiStatus.Ready } }

  @Test
  fun translateFillsTheBackFromTheFront() = runTest {
    ai.reply = { """{"translation":"butterfly","alternatives":["moth"],"note":"noun","pronunciation":"/ˈbʌtəflaɪ/"}""" }
    val vm = readyEditor()
    vm.setFront("der Schmetterling")
    vm.translate()
    until { vm.aiTask == null && vm.draft.back.isNotEmpty() }
    assertEquals("butterfly", vm.draft.back)
    assertEquals("noun", vm.draft.notes)
    // The IPA would be the English word's: left alone.
    assertEquals("", vm.draft.pronunciation)
    assertEquals(Side.Back, vm.aiFilled)
    assertEquals(listOf("moth"), vm.alternatives)
    assertTrue(ai.lastPrompt.contains("into English"))

    vm.pickAlternative("moth")
    assertEquals("moth", vm.draft.back)
    assertEquals(listOf("butterfly"), vm.alternatives)
    // Typing over it makes it the learner's own.
    vm.setBack("a butterfly")
    assertNull(vm.aiFilled)
    assertEquals(emptyList<String>(), vm.alternatives)
  }

  @Test
  fun translateFillsTheFrontWithItsPronunciation() = runTest {
    ai.reply = { """{"translation":"der Schmetterling","alternatives":[],"note":"noun · masc.","pronunciation":"/ˈʃmɛtɐlɪŋ/"}""" }
    val vm = readyEditor()
    vm.setBack("butterfly")
    vm.setNotes("my note")
    vm.translate()
    until { vm.aiTask == null && vm.draft.front.isNotEmpty() }
    assertEquals(CardDraft("der Schmetterling", "butterfly", "my note", "/ˈʃmɛtɐlɪŋ/"), vm.draft)
    assertEquals(Side.Front, vm.aiFilled)
    assertTrue(ai.lastPrompt.contains("into German"))
  }

  @Test
  fun aTranslationNeverOverwritesWhatWasTypedMeanwhile() = runTest {
    ai.reply = { """{"translation":"butterfly"}""" }
    ai.hold = CompletableDeferred()
    val vm = readyEditor()
    vm.setFront("der Schmetterling")
    vm.translate()
    assertEquals(AiTask.Translate, vm.aiTask)
    vm.translate() // one job at a time
    vm.setBack("my own")
    ai.hold!!.complete(Unit)
    until { vm.aiTask == null }
    assertEquals("my own", vm.draft.back)
    assertNull(vm.aiFilled)
    assertEquals(1, ai.requests.size)
  }

  @Test
  fun failuresAreShownForTheirTask() = runTest {
    ai.error = AiError.RateLimited
    val vm = readyEditor()
    vm.setFront("der Apfel")
    vm.translate()
    until { vm.aiFailure != null }
    assertEquals(AiFailure(AiTask.Translate, AiError.RateLimited), vm.aiFailure)
    assertEquals("", vm.draft.back)

    ai.error = null
    ai.reply = { "Origin: …" }
    vm.generateDetails()
    assertNull(vm.aiFailure) // cleared by the next request
    until { vm.aiTask == null }
  }

  @Test
  fun examplesReplaceTheListWithTheChosenToneAndCount() = runTest {
    ai.reply = { """{"examples":[{"text":"Ich esse einen Apfel.","translation":"I eat an apple."}]}""" }
    val vm = readyEditor()
    vm.setFront("der Apfel")
    vm.addExample()
    vm.chooseTone(Tone.Simple)
    vm.changeExampleCount(9)
    assertEquals(MAX_EXAMPLES, vm.exampleCount)
    vm.changeExampleCount(1)
    vm.generateExamples()
    until { vm.aiTask == null && vm.draft.examples.first().text.isNotEmpty() }
    assertEquals(listOf(Example("Ich esse einen Apfel.", "I eat an apple.")), vm.draft.examples)
    assertTrue(ai.lastPrompt.contains("Write 1 natural"))
    assertTrue(ai.lastPrompt.contains("Tone: simple"))
  }

  @Test
  fun generatedDetailsAreMarkedAsAi() = runTest {
    ai.reply = { "Origin: Old High German." }
    val vm = readyEditor()
    vm.setFront("der Apfel")
    vm.setBack("apple")
    vm.generateDetails()
    until { vm.aiTask == null && vm.draft.details.isNotEmpty() }
    assertEquals("Origin: Old High German.", vm.draft.details)
    assertEquals(DetailsOrigin.Ai, vm.draft.detailsOrigin)
  }

  @Test
  fun nothingIsSentWhileAiIsOff() = runTest {
    keys.set(null)
    val vm = editor()
    until { vm.loaded }
    assertEquals(AiStatus.NoKey, vm.ai)
    vm.setFront("der Apfel")
    vm.translate()
    vm.generateExamples()
    vm.generateDetails()
    assertNull(vm.aiTask)
    assertEquals(0, ai.requests.size)

    keys.set("sk-ant-again")
    until { vm.ai == AiStatus.Ready }
    app.prefs.setOfflineOnly(true)
    until { vm.ai == AiStatus.OfflineOnly }
  }
}
