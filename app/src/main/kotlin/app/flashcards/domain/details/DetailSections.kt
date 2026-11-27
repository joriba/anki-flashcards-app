package app.flashcards.domain.details

/** One part of a card's long-form details, e.g. "Origin" and its text. */
data class DetailSection(val label: String?, val text: String)

object DetailSections {
  private const val MAX_LABEL = 24

  /**
   * Splits details into paragraphs (blank-line separated). A paragraph starting with a short
   * "Label: " (no sentence end in it) becomes a labelled section; anything else is kept as text without a label.
   */
  fun parse(details: String): List<DetailSection> =
    details
      .replace("\r\n", "\n")
      .split(Regex("\n\\s*\n"))
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .map { para ->
        // "Label: text" needs a space after the colon, so times like 10:30 aren't labels.
        val colon = Regex(":(\\s|$)").find(para)?.range?.first ?: -1
        val label = if (colon > 0) para.substring(0, colon).trim() else ""
        val isLabel = label.isNotEmpty() && label.length <= MAX_LABEL && '\n' !in label && label.none { it in ".!?" }
        if (isLabel) DetailSection(label, para.substring(colon + 1).trim()) else DetailSection(null, para)
      }
}
