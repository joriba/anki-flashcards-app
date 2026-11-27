package app.flashcards.domain.model

/**
 * A card front split for display: the design sets a noun's article small above the word
 * ("der" over "Schmetterling"). Fronts without a known article have an empty [article].
 */
data class FrontParts(val article: String, val word: String) {
  companion object {
    private val articles: Map<String, List<String>> =
      mapOf(
        "de" to listOf("der", "die", "das"),
        "nl" to listOf("de", "het"),
        "es" to listOf("el", "la", "los", "las"),
        "pt" to listOf("o", "a", "os", "as"),
        "it" to listOf("il", "lo", "la", "i", "gli", "le"),
        "fr" to listOf("le", "la", "les"),
        "sv" to listOf("en", "ett"),
      )

    /** Elided articles written without a space ("l'arbre", "l’amore"). */
    private val elided = mapOf("fr" to "l", "it" to "l")

    /** Definite articles written before nouns in [language] (empty if none are known). */
    fun articlesOf(language: Language): List<String> = articles[language.code].orEmpty()

    fun of(front: String, language: Language): FrontParts {
      val text = front.trim()
      val space = text.indexOf(' ')
      if (space > 0) {
        val first = text.substring(0, space)
        val rest = text.substring(space + 1).trim()
        if (rest.isNotEmpty() && articles[language.code].orEmpty().any { it.equals(first, ignoreCase = true) }) {
          return FrontParts(first, rest)
        }
      }
      elided[language.code]?.let { l ->
        for (apostrophe in listOf("'", "’")) {
          val prefix = l + apostrophe
          if (text.length > prefix.length && text.startsWith(prefix, ignoreCase = true)) {
            return FrontParts(text.substring(0, prefix.length), text.substring(prefix.length))
          }
        }
      }
      return FrontParts("", text)
    }
  }
}
