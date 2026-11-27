package app.flashcards.domain.study

import app.flashcards.domain.model.Card
import app.flashcards.domain.model.Direction
import app.flashcards.domain.srs.SrsState
import app.flashcards.domain.stats.DueRules
import java.time.Instant

/** One thing to study: a card, asked one way round. */
data class StudyItem(val card: Card, val direction: Direction) {
  val srs: SrsState get() = card.srs(direction) ?: error("Card ${card.id} has no $direction schedule")

  companion object {
    /**
     * What a deck studies: every card forward, and with [studyReverse] also back → front.
     * A card's reverse side waits until its front has been studied once, so a word is
     * recognised before it has to be produced (and switching reverse on doesn't flood the
     * day with new cards).
     */
    fun of(cards: List<Card>, studyReverse: Boolean): List<StudyItem> =
      cards.map { StudyItem(it, Direction.Forward) } +
        if (!studyReverse) emptyList()
        else cards.filter { it.reverse != null && !it.srs.isNew }.map { StudyItem(it, Direction.Reverse) }
  }
}

/** The item to show next, and whether the learner is past today's due items. */
data class NextCard(val item: StudyItem, val ahead: Boolean) {
  val card: Card get() = item.card
}

/**
 * Picks the next item for a study session. Order while items are due today:
 * 1. studied items whose time has come (learning steps, reviews), most overdue first;
 * 2. new items, oldest card first (forward before reverse);
 * 3. learning items due later today (shown early rather than making the learner wait).
 * When nothing is due, the session continues ahead: studied items by how soon they're due.
 *
 * Items of the card just graded (either direction) are skipped whenever something else is
 * available, so an "Again" never comes straight back and a reverse never follows its front.
 */
object StudyQueue {
  fun dueToday(items: List<StudyItem>, endOfToday: Instant): List<StudyItem> =
    items.filter { DueRules.classify(it.srs, endOfToday) != null }

  fun next(items: List<StudyItem>, now: Instant, endOfToday: Instant, lastCardId: Long? = null): NextCard? {
    val due = dueToday(items, endOfToday)
    if (due.isNotEmpty()) {
      val (fresh, studied) = due.partition { it.srs.isNew }
      val (ready, later) = studied.partition { !it.srs.due.isAfter(now) }
      val ordered =
        ready.sortedBy { it.srs.due } +
          fresh.sortedWith(compareBy({ it.card.createdAt }, { it.card.id }, { it.direction })) +
          later.sortedBy { it.srs.due }
      return NextCard(ordered.skipping(lastCardId), ahead = false)
    }
    val ahead = items.filter { !it.srs.isNew }.sortedBy { it.srs.due }
    return if (ahead.isEmpty()) null else NextCard(ahead.skipping(lastCardId), ahead = true)
  }

  private fun List<StudyItem>.skipping(cardId: Long?): StudyItem = firstOrNull { it.card.id != cardId } ?: first()
}
