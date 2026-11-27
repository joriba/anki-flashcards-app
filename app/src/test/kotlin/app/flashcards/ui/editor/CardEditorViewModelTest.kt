package app.flashcards.ui.editor

import app.flashcards.data.ai.IconStyle
import kotlinx.serialization.json.JsonPrimitive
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

  private fun editor(cardId: Long? = null) = CardEditorViewModel(app.repository, app.photos, deckId, cardId, app.assistant, app.aiGate, app.prefs)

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
    val noDeck = CardEditorViewModel(app.repository, app.photos, 999, null, app.assistant, app.aiGate, app.prefs)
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

  /** Answers like Claude would for each kind of prompt. */
  private fun replies(translation: String = """{"translation":"butterfly","alternatives":["moth"],"note":"noun","pronunciation":"/ˈbʌtəflaɪ/"}""") {
    ai.reply = { r ->
      val prompt = r.messages.last().text
      when {
        prompt.contains("translator") -> translation
        prompt.contains("SVG icon") -> {
          val showing = Regex("showing: (.+?)\\.\n").find(prompt)!!.groupValues[1]
          // The description goes in a comment, so tests can see what each icon was drawn for.
          val svg = JsonPrimitive("<svg viewBox=\"0 0 24 24\"><!-- $showing --><path d=\"M4 4h16v16H4z\" stroke=\"currentColor\" fill=\"none\"/></svg>")
          """{"svg":$svg}"""
        }
        prompt.contains("example sentences") -> {
          val word = Regex("use \"(.+?)\"").find(prompt)!!.groupValues[1]
          """{"examples":[{"text":"Ein Satz mit $word.","translation":"A sentence."}]}"""
        }
        else -> "Origin: about " + Regex("word \"(.+?)\"").find(prompt)!!.groupValues[1]
      }
    }
  }

  private suspend fun readyEditor(cardId: Long? = null, auto: Boolean = false, draw: Boolean = false): CardEditorViewModel {
    app.prefs.setAiAutoGenerate(auto)
    app.prefs.setAiAutoDraw(draw)
    return editor(cardId).also { vm -> until { vm.loaded && vm.ai == AiStatus.Ready && vm.autoGenerate == auto && vm.autoDraw == draw } }
  }

  private fun drawnFor(image: CardImage?) = (image as CardImage.Svg).svg.substringAfter("<!-- ").substringBefore(" -->")

  private suspend fun idle(vm: CardEditorViewModel) = until { vm.running.isEmpty() }

  @Test
  fun translatingTheFrontFillsTheBack() = runTest {
    replies()
    val vm = readyEditor()
    vm.setFront("der Schmetterling")
    vm.translate(Side.Back)
    idle(vm)
    assertEquals("butterfly", vm.draft.back)
    assertEquals("noun", vm.draft.notes)
    // The IPA would be the English word's: left alone.
    assertEquals("", vm.draft.pronunciation)
    assertEquals(Side.Back, vm.aiFilled)
    assertNull(vm.undoSide) // nothing was replaced
    assertEquals(listOf("moth"), vm.alternatives)
    assertTrue(ai.lastPrompt.contains("into English"))
    assertEquals(1, ai.requests.size) // auto-generate off

    vm.pickAlternative("moth")
    assertEquals("moth", vm.draft.back)
    assertEquals(listOf("butterfly"), vm.alternatives)
    // Typing over it makes it the learner's own.
    vm.setBack("a butterfly")
    assertNull(vm.aiFilled)
    assertEquals(emptyList<String>(), vm.alternatives)
  }

  @Test
  fun translatingTheBackFillsTheFrontWithItsPronunciation() = runTest {
    replies("""{"translation":"der Schmetterling","alternatives":[],"note":"noun · masc.","pronunciation":"/ˈʃmɛtɐlɪŋ/"}""")
    val vm = readyEditor()
    vm.setBack("butterfly")
    vm.setNotes("my note")
    vm.translate(Side.Front)
    idle(vm)
    assertEquals(CardDraft("der Schmetterling", "butterfly", "my note", "/ˈʃmɛtɐlɪŋ/"), vm.draft)
    assertEquals(Side.Front, vm.aiFilled)
    assertTrue(ai.lastPrompt.contains("into German"))
  }

  @Test
  fun romajiCanGoToEnglishAndBackIntoJapaneseScriptWithUndo() = runTest {
    val vm = readyEditor()
    vm.setFront("konnichiwa")
    replies("""{"translation":"hello","alternatives":[],"note":"interjection","pronunciation":""}""")
    vm.translate(Side.Back)
    idle(vm)
    assertEquals("hello", vm.draft.back)

    replies("""{"translation":"こんにちは","alternatives":["今日は"],"note":"greeting","pronunciation":"koɴnitɕiwa"}""")
    vm.translate(Side.Front)
    idle(vm)
    // The romaji is replaced; notes were the AI's, so they follow; the IPA was empty.
    assertEquals(CardDraft("こんにちは", "hello", "greeting", "koɴnitɕiwa"), vm.draft)
    assertEquals(Side.Front, vm.undoSide)

    vm.undoTranslate()
    assertEquals(CardDraft("konnichiwa", "hello", "interjection", ""), vm.draft)
    assertNull(vm.undoSide)
    assertNull(vm.aiFilled)
  }

  @Test
  fun typingInAReplacedFieldDropsTheUndo() = runTest {
    replies()
    val vm = readyEditor()
    vm.setFront("der Schmetterling")
    vm.setBack("buterfly")
    vm.translate(Side.Back)
    idle(vm)
    assertEquals(Side.Back, vm.undoSide)
    vm.setBack("butterfly!")
    assertNull(vm.undoSide)
  }

  @Test
  fun notesAndIpaTypedByTheLearnerAreKept() = runTest {
    replies("""{"translation":"der Falter","alternatives":[],"note":"noun · masc.","pronunciation":"/ˈfaltɐ/"}""")
    val vm = readyEditor()
    vm.setFront("Schmetterling")
    vm.setBack("butterfly")
    vm.setNotes("mine")
    vm.setPronunciation("/mine/")
    vm.translate(Side.Front)
    idle(vm)
    assertEquals(CardDraft("der Falter", "butterfly", "mine", "/mine/"), vm.draft)
  }

  @Test
  fun aTranslationNeverOverwritesWhatWasTypedMeanwhile() = runTest {
    replies()
    ai.hold = CompletableDeferred()
    val vm = readyEditor()
    vm.setFront("der Schmetterling")
    vm.translate(Side.Back)
    assertEquals(setOf(AiTask.Translate), vm.running)
    assertEquals(Side.Back, vm.translating)
    vm.translate(Side.Back) // one translation at a time
    vm.setBack("my own")
    ai.hold!!.complete(Unit)
    idle(vm)
    assertEquals("my own", vm.draft.back)
    assertNull(vm.aiFilled)
    assertNull(vm.translating)
    assertEquals(1, ai.requests.size)
  }

  @Test
  fun examplesAndDetailsFollowTheTranslationWithItsMeaning() = runTest {
    replies("""{"translation":"scarf","alternatives":["shawl"],"note":"noun","pronunciation":""}""")
    val vm = readyEditor(auto = true)
    vm.setFront("der Schal")
    vm.translate(Side.Back)
    idle(vm)
    // Translation first, then examples and details for that meaning.
    assertEquals(3, ai.requests.size)
    assertTrue(ai.requests[0].messages.last().text.contains("translator"))
    assertTrue(ai.requests.drop(1).all { it.messages.last().text.contains("\"scarf\"") })
    assertEquals("scarf", vm.draft.back)
    assertEquals(listOf(Example("Ein Satz mit der Schal.", "A sentence.")), vm.draft.examples)
    assertEquals("Origin: about der Schal", vm.draft.details)
    assertEquals(DetailsOrigin.Ai, vm.draft.detailsOrigin)
    // Simple and one example by default.
    assertTrue(ai.requests.any { it.messages.last().text.contains("Write 1 natural") && it.messages.last().text.contains("Tone: simple") })

    // Another meaning on the back: written again for it.
    vm.pickAlternative("shawl")
    idle(vm)
    assertEquals(5, ai.requests.size)
    assertTrue(ai.requests.drop(3).all { it.messages.last().text.contains("\"shawl\"") })
  }

  @Test
  fun intoTheFrontExamplesAndDetailsFollowTheTranslation() = runTest {
    replies("""{"translation":"der Apfel","alternatives":["der Holzapfel"],"note":"noun · masc.","pronunciation":"/ˈapfl̩/"}""")
    val vm = readyEditor(auto = true)
    vm.setBack("apple")
    vm.translate(Side.Front)
    idle(vm)
    assertEquals(3, ai.requests.size)
    assertEquals("Ein Satz mit der Apfel.", vm.draft.examples.single().text)
    assertEquals("Origin: about der Apfel", vm.draft.details)

    // Another word for the front: the untouched AI text is written again for it.
    vm.pickAlternative("der Holzapfel")
    idle(vm)
    assertEquals(5, ai.requests.size)
    assertEquals("Ein Satz mit der Holzapfel.", vm.draft.examples.single().text)
    assertEquals("Origin: about der Holzapfel", vm.draft.details)

    // Edited by the learner: kept from now on.
    vm.setExample(0, Example("Mein Satz.", "My sentence."))
    vm.setDetails("My note.")
    vm.pickAlternative("der Apfel")
    idle(vm)
    assertEquals(5, ai.requests.size)
    assertEquals("Mein Satz.", vm.draft.examples.single().text)
    assertEquals("My note.", vm.draft.details)
  }

  @Test
  fun anIconIsDrawnForTheMeaningUntilTheLearnerChoosesOne() = runTest {
    replies("""{"translation":"scarf","alternatives":["shawl"],"note":"noun","pronunciation":""}""")
    val vm = readyEditor(draw = true)
    vm.setFront("der Schal")
    vm.translate(Side.Back)
    idle(vm)
    assertEquals(2, ai.requests.size) // translation, then one icon
    assertEquals("scarf", drawnFor(vm.draft.image))
    assertTrue(ai.lastPrompt.contains("Style: line + tint"))

    vm.pickAlternative("shawl")
    idle(vm)
    assertEquals("shawl", drawnFor(vm.draft.image))

    // Chosen by the learner: kept from now on.
    vm.setImage(CardImage.Library("bug"))
    vm.pickAlternative("scarf")
    idle(vm)
    assertEquals(CardImage.Library("bug"), vm.draft.image)
    assertEquals(3, ai.requests.size)
  }

  @Test
  fun aNewWordGetsANewIconEvenOverAChosenImage() = runTest {
    replies("""{"translation":"scarf","alternatives":[],"note":"noun","pronunciation":""}""")
    val vm = readyEditor(draw = true)
    vm.setFront("der Schal")
    vm.setImage(CardImage.Library("bug"))
    vm.translate(Side.Back)
    idle(vm)
    // Same word: the chosen image stays.
    assertEquals(CardImage.Library("bug"), vm.draft.image)

    vm.setFront("die Mütze")
    vm.translate(Side.Back)
    idle(vm)
    assertEquals("scarf", drawnFor(vm.draft.image))
  }

  @Test
  fun thePickersOptionsStayWhileTheEditorIsOpen() = runTest {
    replies()
    val vm = readyEditor()
    vm.setFront("der Schmetterling")
    vm.drawIcons("a butterfly on a flower")
    idle(vm)
    assertEquals(IconStyle.entries, vm.drawings.map { it.style })
    assertEquals("a butterfly on a flower", drawnFor(CardImage.Svg(vm.drawings.first().svg)))
    // Drawing doesn't change the card until an option is used.
    assertNull(vm.draft.image)
  }

  @Test
  fun examplesForAnOlderFrontAreDropped() = runTest {
    replies()
    ai.hold = CompletableDeferred()
    val vm = readyEditor()
    vm.setFront("der Apfel")
    vm.generateExamples()
    vm.setFront("die Birne")
    ai.hold!!.complete(Unit)
    idle(vm)
    assertEquals(emptyList<Example>(), vm.draft.examples)
  }

  @Test
  fun failuresAreShownForTheirTask() = runTest {
    ai.error = AiError.RateLimited
    val vm = readyEditor()
    vm.setFront("der Apfel")
    vm.translate(Side.Back)
    until { vm.aiFailures.isNotEmpty() }
    assertEquals(mapOf(AiTask.Translate to AiError.RateLimited), vm.aiFailures)
    assertEquals("", vm.draft.back)

    ai.error = null
    replies()
    vm.generateDetails()
    idle(vm)
    // Another job's failure stays until that job runs again.
    assertEquals(mapOf(AiTask.Translate to AiError.RateLimited), vm.aiFailures)
    vm.translate(Side.Back)
    idle(vm)
    assertEquals(emptyMap<AiTask, AiError>(), vm.aiFailures)
  }

  @Test
  fun examplesReplaceTheListWithTheChosenToneAndCount() = runTest {
    replies()
    val vm = readyEditor()
    assertEquals(Tone.Simple, vm.tone)
    assertEquals(1, vm.exampleCount)
    vm.setFront("der Apfel")
    vm.addExample()
    vm.chooseTone(Tone.Formal)
    vm.changeExampleCount(9)
    assertEquals(MAX_EXAMPLES, vm.exampleCount)
    vm.changeExampleCount(2)
    vm.generateExamples()
    idle(vm)
    assertEquals(listOf(Example("Ein Satz mit der Apfel.", "A sentence.")), vm.draft.examples)
    assertTrue(ai.lastPrompt.contains("Write 2 natural"))
    assertTrue(ai.lastPrompt.contains("Tone: formal"))
  }

  @Test
  fun generatedDetailsAreMarkedAsAi() = runTest {
    replies()
    val vm = readyEditor()
    vm.setFront("der Apfel")
    vm.setBack("apple")
    vm.generateDetails()
    idle(vm)
    assertEquals("Origin: about der Apfel", vm.draft.details)
    assertEquals(DetailsOrigin.Ai, vm.draft.detailsOrigin)
  }

  @Test
  fun saveAndAddAnotherStopsRunningJobs() = runTest {
    replies()
    val vm = readyEditor(auto = true)
    vm.setFront("der Apfel")
    ai.hold = CompletableDeferred()
    vm.translate(Side.Back)
    vm.save(addAnother = true)
    until { vm.lastSaved != null }
    ai.hold!!.complete(Unit)
    idle(vm)
    assertEquals(CardDraft(), vm.draft)
  }

  @Test
  fun nothingIsSentWhileAiIsOff() = runTest {
    keys.set(null)
    val vm = editor()
    until { vm.loaded }
    assertEquals(AiStatus.NoKey, vm.ai)
    vm.setFront("der Apfel")
    vm.translate(Side.Back)
    vm.generateExamples()
    vm.generateDetails()
    assertEquals(emptySet<AiTask>(), vm.running)
    assertNull(vm.translating)
    assertEquals(0, ai.requests.size)

    keys.set("sk-ant-again")
    until { vm.ai == AiStatus.Ready }
    app.prefs.setOfflineOnly(true)
    until { vm.ai == AiStatus.OfflineOnly }
  }
}
