package app.flashcards.data.ai

import app.flashcards.data.UserPrefs
import app.flashcards.domain.model.Example
import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Deck
import app.flashcards.domain.model.Language
import app.flashcards.domain.prompts.PromptDefaults
import app.flashcards.domain.prompts.PromptKind
import app.flashcards.ui.icons.SvgParser
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Tone of generated example sentences (the editor's SIMPLE / NATURAL / FORMAL). */
enum class Tone {
  Simple,
  Natural,
  Formal,
}

data class Translation(val text: String, val alternatives: List<String>, val note: String, val pronunciation: String)

/** A prompt's test result, as the prompt editor shows it: a headline and the rest. */
data class PromptPreview(val head: String, val body: String)

/** The looks Claude can draw an icon in; the picker offers all four. */
enum class IconStyle(val label: String, val prompt: String) {
  LineTint("LINE + TINT", "line + tint (outlines, with the main shape also filled at fill-opacity 0.15)"),
  Geometric("GEOMETRIC", "geometric (built from circles, rectangles and straight lines)"),
  Bold("BOLD", "bold (stroke-width 2.5, few details)"),
  Minimal("MINIMAL", "minimal (as few strokes as possible)"),
}

/** An icon Claude drew: SVG markup the app's reader understands. */
data class IconDrawing(val style: IconStyle, val svg: String)

/**
 * The AI tasks of the app. Each fills the user's prompt (or the default) for the language and
 * parses the reply; failures are [AiException]s.
 */
class Assistant(private val ai: AiClient, private val prefs: UserPrefs) {
  /** Translates [text] from [from] into [to], with [to]'s Translate prompt. */
  suspend fun translate(text: String, from: Language, to: Language): Translation =
    translate(template(to, PromptKind.Translate), text, from)

  /** [count] sentences in [front] using [word] in the sense [meaning], each translated into [back]. */
  suspend fun examples(word: String, meaning: String, front: Language, back: Language, count: Int, tone: Tone): List<Example> =
    examples(template(front, PromptKind.Examples), word, meaning, back, count, tone)

  /**
   * Claude's next reply in a chat about [card]: the deck's Chat prompt, filled with the card,
   * is the system prompt; [history] alternates the learner's and Claude's messages.
   */
  suspend fun chat(card: Card, deck: Deck, history: List<AiMessage>): String {
    val notes = listOf(card.notes, card.details).filter { it.isNotBlank() }.joinToString("\n")
    val system =
      PromptDefaults.fill(
        template(deck.front, PromptKind.Chat),
        mapOf("front" to card.front, "back" to card.back, "details" to notes, "level" to PromptDefaults.LEVEL),
      )
    // Low effort: short replies, and the learner is waiting for each one.
    return ai.send(AiRequest(history, system = system)).ifEmpty { throw AiException(AiError.BadReply, "Empty reply") }
  }

  /**
   * Icons for [word] (a [language] word) showing [description], one per style in [styles], in
   * style order. Each style is its own request, all at once, so the wait is that of one icon.
   * Icons that fail or aren't a readable SVG are left out; if none is left, the first error is thrown.
   */
  suspend fun drawIcons(
    word: String,
    description: String,
    language: Language,
    styles: List<IconStyle> = IconStyle.entries,
    effort: AiEffort = AiEffort.Low,
  ): List<IconDrawing> {
    val template = template(language, PromptKind.Icon)
    val results = coroutineScope { styles.map { style -> async { runCatching { drawIcon(template, word, description, style, effort) } } }.awaitAll() }
    val drawings = results.mapNotNull { it.getOrNull() }
    if (drawings.isNotEmpty()) return drawings
    val failure = results.firstNotNullOf { it.exceptionOrNull() }
    // Cancelling (leaving the editor) must not turn into an error message.
    results.firstNotNullOfOrNull { it.exceptionOrNull() as? CancellationException }?.let { throw it }
    throw failure as? AiException ?: AiException(AiError.Other, failure.message)
  }

  /** A study note about [front] (meaning [back]) in [language]. */
  suspend fun details(front: String, back: String, language: Language): String =
    details(template(language, PromptKind.Details), front, back)

  /** A tiny request that only checks the key works. */
  suspend fun checkKey() {
    ai.send(AiRequest(listOf(AiMessage(true, "Reply with the single word OK."))))
  }

  /**
   * Runs [template] (being edited, maybe unsaved) of [kind] for [language] on [sample], so the
   * user sees what it does. [other] is the deck's other language.
   */
  suspend fun preview(language: Language, other: Language, kind: PromptKind, template: String, sample: String): PromptPreview =
    when (kind) {
      PromptKind.Translate -> {
        val t = translate(template, sample, other)
        PromptPreview(t.text, listOfNotNull(
          t.alternatives.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Alternatives: "),
          t.note.takeIf { it.isNotBlank() }?.let { "Note: $it" },
          t.pronunciation.takeIf { it.isNotBlank() },
        ).joinToString(" · "))
      }
      PromptKind.Examples -> {
        val list = examples(template, sample, "", other, 2, Tone.Natural)
        PromptPreview(list.first().text, (listOf(list.first().translation) + list.drop(1).map { it.text }).joinToString(" · "))
      }
      PromptKind.Details -> details(template, sample, "").let { PromptPreview(it.lineSequence().first(), it.lines().drop(1).joinToString("\n").trim()) }
      PromptKind.Chat -> {
        val system = PromptDefaults.fill(template, mapOf("front" to sample, "back" to "", "details" to "", "level" to PromptDefaults.LEVEL))
        val reply = ai.send(AiRequest(listOf(AiMessage(true, "Give me a mnemonic for this word.")), system = system))
        PromptPreview("", reply)
      }
      PromptKind.Icon -> {
        val icon = drawIcon(template, sample, sample, IconStyle.LineTint, AiEffort.Low)
        PromptPreview("SVG · ${icon.style.label.lowercase()}", icon.svg)
      }
    }

  private suspend fun template(language: Language, kind: PromptKind) = prefs.prompt(language, kind).first().text

  private suspend fun translate(template: String, text: String, from: Language): Translation {
    val prompt = PromptDefaults.fill(template, mapOf("word" to text.trim(), "source_language" to PromptDefaults.englishName(from)))
    val r = parse<TranslationJson>(ai.send(AiRequest(prompt, TRANSLATION_SCHEMA)))
    val main = r.translation.trim()
    if (main.isEmpty()) throw AiException(AiError.BadReply, "Empty translation")
    return Translation(
      main,
      r.alternatives.map { it.trim() }.filter { it.isNotEmpty() && !it.equals(main, ignoreCase = true) }.distinct().take(3),
      r.note.trim(),
      r.pronunciation.trim(),
    )
  }

  private suspend fun examples(template: String, word: String, meaning: String, back: Language, count: Int, tone: Tone): List<Example> {
    val prompt =
      PromptDefaults.fill(
        template,
        mapOf(
          "word" to word.trim(),
          "back" to meaning(meaning),
          "count" to count.toString(),
          "level" to PromptDefaults.LEVEL,
          "tone" to tone.name.lowercase(),
          "source_language" to PromptDefaults.englishName(back),
        ),
      )
    val list = parse<ExamplesJson>(ai.send(AiRequest(prompt, EXAMPLES_SCHEMA))).examples
      .map { Example(it.text.trim(), it.translation.trim()) }
      .filter { it.text.isNotEmpty() }
    if (list.isEmpty()) throw AiException(AiError.BadReply, "No examples")
    return list.take(count)
  }

  private suspend fun details(template: String, front: String, back: String): String {
    val prompt = PromptDefaults.fill(template, mapOf("word" to front.trim(), "front" to front.trim(), "back" to meaning(back), "level" to PromptDefaults.LEVEL))
    return ai.send(AiRequest(prompt)).trim().ifEmpty { throw AiException(AiError.BadReply, "Empty details") }
  }

  private suspend fun drawIcon(template: String, word: String, description: String, style: IconStyle, effort: AiEffort): IconDrawing {
    val prompt =
      PromptDefaults.fill(
        template,
        mapOf("word" to word.trim(), "description" to description.trim().ifEmpty { word.trim() }, "style" to style.prompt),
      )
    // Low effort by default: measured as fast and as good as medium for icons.
    val svg = parse<IconJson>(ai.send(AiRequest(listOf(AiMessage(true, prompt)), jsonSchema = ICON_SCHEMA, effort = effort))).svg.trim()
    val ok = svg.length <= SvgParser.MAX_LENGTH && runCatching { SvgParser.parse(svg).shapes.isNotEmpty() }.getOrDefault(false)
    if (!ok) throw AiException(AiError.BadReply, "No drawable icon")
    return IconDrawing(style, svg)
  }

  /** The card's back as the sense to use; without one, the model picks a common sense. */
  private fun meaning(back: String) = back.trim().ifEmpty { "any common meaning" }

  private inline fun <reified T> parse(reply: String): T =
    try {
      json.decodeFromString<T>(reply)
    } catch (e: SerializationException) {
      throw AiException(AiError.BadReply, "Unexpected reply", e)
    } catch (e: IllegalArgumentException) {
      throw AiException(AiError.BadReply, "Unexpected reply", e)
    }

  @Serializable
  private data class TranslationJson(
    val translation: String = "",
    val alternatives: List<String> = emptyList(),
    val note: String = "",
    val pronunciation: String = "",
  )

  @Serializable private data class ExampleJson(val text: String = "", val translation: String = "")

  @Serializable private data class ExamplesJson(val examples: List<ExampleJson> = emptyList())

  @Serializable private data class IconJson(val svg: String = "")

  private companion object {
    val json = Json { ignoreUnknownKeys = true }

    private fun obj(vararg props: Pair<String, Any>) =
      mapOf("type" to "object", "properties" to mapOf(*props), "required" to props.map { it.first }, "additionalProperties" to false)

    private val str = mapOf("type" to "string")

    val TRANSLATION_SCHEMA =
      obj("translation" to str, "alternatives" to mapOf("type" to "array", "items" to str), "note" to str, "pronunciation" to str)

    val EXAMPLES_SCHEMA = obj("examples" to mapOf("type" to "array", "items" to obj("text" to str, "translation" to str)))

    val ICON_SCHEMA = obj("svg" to str)
  }
}
