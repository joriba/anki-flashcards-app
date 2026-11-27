package app.flashcards.domain.prompts

import app.flashcards.domain.model.FrontParts
import app.flashcards.domain.model.Language
import app.flashcards.domain.model.Pronunciation
import java.util.Locale

/** What a prompt is for; each language has one of each. */
enum class PromptKind(
  /** Placeholders the prompt can use, filled in when it runs. */
  val variables: List<String>,
  /** The app parses the reply as JSON, so the prompt has to keep asking for it. */
  val repliesJson: Boolean,
) {
  Translate(listOf("word", "source_language"), repliesJson = true),
  Examples(listOf("word", "back", "count", "level", "tone", "source_language"), repliesJson = true),
  Details(listOf("word", "level", "front", "back"), repliesJson = false),
  Chat(listOf("front", "back", "details", "level"), repliesJson = false),
  Icon(listOf("word", "description", "style"), repliesJson = true),
}

/** A prompt as the editor shows it: the text in use and whether the user changed it. */
data class Prompt(val language: Language, val kind: PromptKind, val text: String, val custom: Boolean)

/**
 * The built-in prompts. They are written per language: "into German" for translations, German
 * articles where German has them. `{{name}}` marks a variable (see [PromptKind.variables]).
 */
object PromptDefaults {
  fun text(language: Language, kind: PromptKind): String {
    val name = englishName(language)
    val articles = FrontParts.articlesOf(language)
    return when (kind) {
      PromptKind.Translate ->
        buildString {
          append("You are a precise translator. Translate the text into $name.\n")
          if (articles.isNotEmpty()) append("- Nouns: include the definite article (${articles.joinToString(" / ")}).\n")
          append("- Verbs: use the infinitive.\n")
          append("- Prefer everyday usage over literary wording.\n")
          // The note fills a one-line field ("noun · masculine"); longer notes also slow the reply.
          append("- \"note\": only the part of speech")
          if (articles.isNotEmpty()) append(" and gender")
          append(", a few words like \"${if (articles.isNotEmpty()) "noun · masculine" else "noun"}\". No explanations.\n")
          append(
            when (language.pronunciation) {
              Pronunciation.Ipa -> "- \"pronunciation\": the translation's IPA.\n"
              Pronunciation.Kana -> "- \"pronunciation\": the translation's reading in hiragana, e.g. \"がっこう\" for 学校.\n"
            }
          )
          append("Return JSON: {\"translation\": string, \"alternatives\": string[], \"note\": string, \"pronunciation\": string}\n\n")
          append("Text: {{word}}\nFrom: {{source_language}}")
        }
      PromptKind.Examples ->
        "Write {{count}} natural $name example sentences that use \"{{word}}\" exactly as written,\n" +
          "in the meaning \"{{back}}\".\n" +
          "Level: {{level}}. Tone: {{tone}}.\n" +
          "After each sentence add a translation into {{source_language}}.\n" +
          "Return JSON: {\"examples\": [{\"text\": string, \"translation\": string}]}"
      PromptKind.Details ->
        "Write a short study note about the $name word \"{{word}}\" (meaning \"{{back}}\") for a {{level}} learner.\n" +
          "Sections, each starting with its label and a colon: Origin, Forms" +
          (if (articles.isNotEmpty()) " (article, plural)" else "") +
          ", Usage (register, near-synonyms), Memory hook.\n" +
          "Max 120 words. Plain text, no markdown."
      PromptKind.Chat ->
        "You are a patient $name tutor. The learner is studying this card.\n" +
          "Front: {{front}}\nBack: {{back}}\nNotes: {{details}}\n" +
          "Only discuss this word and closely related ones. Keep replies under 80 words, " +
          "give $name examples with translations, and offer a short quiz when asked. Plain text, no markdown."
      PromptKind.Icon ->
        "Draw a simple SVG icon for the $name word \"{{word}}\", showing: {{description}}.\n" +
          "Style: {{style}}.\n" +
          "viewBox 0 0 24 24, currentColor only, stroke-width 1.5 and fill none unless the style says otherwise, " +
          "square caps, no text. Simple, recognisable shapes.\n" +
          "Return JSON: {\"svg\": string}"
    }
  }

  /** "German" for de: prompts are written in English, whatever the languages studied. */
  fun englishName(language: Language): String =
    Locale.forLanguageTag(language.code).getDisplayLanguage(Locale.ENGLISH).ifBlank { language.code }

  fun variable(name: String) = "{{$name}}"

  /** Fills `{{name}}` placeholders; unknown ones stay as they are. */
  fun fill(template: String, values: Map<String, String>): String =
    PLACEHOLDER.replace(template) { m -> values[m.groupValues[1]] ?: m.value }

  // Every brace escaped: Android's regex engine (ICU) rejects a bare "}" that plain Java accepts.
  private val PLACEHOLDER = Regex("""\{\{(\w+)\}\}""")

  /** The learner level the prompts assume (there's no setting for it yet). */
  const val LEVEL = "B1 (intermediate)"
}
