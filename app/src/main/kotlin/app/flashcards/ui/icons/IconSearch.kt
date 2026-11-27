package app.flashcards.ui.icons

/** The picker's library search: matching icons, then related ones from the same groups. */
data class IconResults(val query: String, val matches: List<CardIcon>, val related: List<CardIcon>)

object IconSearch {
  fun search(query: String): IconResults {
    val q = query.trim()
    val matches = CardIcon.entries.filter { it.matches(q) }
    val groups = matches.map { it.group }.toSet()
    val related = if (q.isEmpty()) emptyList() else CardIcon.entries.filter { it !in matches && it.group in groups }
    return IconResults(q, matches, related)
  }

  /**
   * What to search for when the picker opens: the first of the card's words (whole back, then
   * single words of back and front, longest first) that finds something; empty if none does.
   */
  fun suggestQuery(front: String, back: String): String {
    val words = (back.split(WORD_BREAK) + front.split(WORD_BREAK)).filter { it.length >= 3 }.sortedByDescending { it.length }
    return (listOf(back.trim()) + words).firstOrNull { it.isNotBlank() && CardIcon.entries.any { icon -> icon.matches(it) } }.orEmpty()
  }

  private val WORD_BREAK = Regex("[^\\p{L}]+")
}
