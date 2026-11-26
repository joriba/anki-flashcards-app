package app.flashcards.domain.study

import app.flashcards.domain.model.Card
import app.flashcards.domain.stats.DueRules
import java.time.Instant

/** The card to show next, and whether the learner is past today's due cards. */
data class NextCard(val card: Card, val ahead: Boolean)

/**
 * Picks the next card for a study session. Order while cards are due today:
 * 1. studied cards whose time has come (learning steps, reviews), most overdue first;
 * 2. new cards, oldest first;
 * 3. learning cards due later today (shown early rather than making the learner wait).
 * When nothing is due, the session continues ahead: studied cards by how soon they're due.
 *
 * The card just graded is skipped whenever another card is available, so an "Again"
 * never comes straight back.
 */
object StudyQueue {
  fun dueToday(cards: List<Card>, endOfToday: Instant): List<Card> =
    cards.filter { DueRules.classify(it.srs, endOfToday) != null }

  fun next(cards: List<Card>, now: Instant, endOfToday: Instant, lastId: Long? = null): NextCard? {
    val due = dueToday(cards, endOfToday)
    if (due.isNotEmpty()) {
      val (fresh, studied) = due.partition { it.srs.isNew }
      val (ready, later) = studied.partition { !it.srs.due.isAfter(now) }
      val ordered =
        ready.sortedBy { it.srs.due } +
          fresh.sortedWith(compareBy({ it.createdAt }, { it.id })) +
          later.sortedBy { it.srs.due }
      return NextCard(ordered.skipping(lastId), ahead = false)
    }
    val ahead = cards.filter { !it.srs.isNew }.sortedBy { it.srs.due }
    return if (ahead.isEmpty()) null else NextCard(ahead.skipping(lastId), ahead = true)
  }

  private fun List<Card>.skipping(id: Long?): Card = firstOrNull { it.id != id } ?: first()
}
