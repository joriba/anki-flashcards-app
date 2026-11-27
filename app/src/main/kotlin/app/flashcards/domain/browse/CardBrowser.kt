package app.flashcards.domain.browse

import app.flashcards.domain.model.Card
import app.flashcards.domain.srs.CardPhase
import app.flashcards.domain.srs.SrsState
import app.flashcards.domain.srs.StudyCalendar
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** The deck list's filter tabs. */
enum class CardFilter {
  All,
  /** Studied cards due today (new cards have their own tab). */
  Due,
  New,
  Mature,
}

/** When a card comes back, as the deck list words it. */
sealed interface DueLabel {
  data object New : DueLabel

  data object Today : DueLabel

  data object Tomorrow : DueLabel

  data class InDays(val days: Int) : DueLabel

  data class InWeeks(val weeks: Int) : DueLabel
}

object CardBrowser {
  /**
   * Cards matching [query] (front, back or notes, ignoring case and surrounding space) and
   * [filter], in study order: due today first (soonest first), then new cards (oldest first),
   * then the rest by when they come back.
   */
  fun filter(cards: List<Card>, query: String, filter: CardFilter, calendar: StudyCalendar, today: LocalDate): List<Card> {
    val q = query.trim()
    return cards
      .filter { q.isEmpty() || it.front.contains(q, true) || it.back.contains(q, true) || it.notes.contains(q, true) }
      .filter { c ->
        when (filter) {
          CardFilter.All -> true
          CardFilter.Due -> !c.srs.isNew && dueLabel(c.srs, calendar, today) == DueLabel.Today
          CardFilter.New -> c.srs.isNew
          CardFilter.Mature -> c.phase == CardPhase.Mature
        }
      }
      .sortedWith(
        compareBy<Card>(
          { c ->
            when {
              c.srs.isNew -> 1
              dueLabel(c.srs, calendar, today) == DueLabel.Today -> 0
              else -> 2
            }
          },
          { if (it.srs.isNew) it.createdAt else it.srs.due },
          { it.id },
        )
      )
  }

  /** Overdue cards count as today; up to two weeks out in days, after that in weeks. */
  fun dueLabel(srs: SrsState, calendar: StudyCalendar, today: LocalDate): DueLabel {
    if (srs.isNew) return DueLabel.New
    val days = ChronoUnit.DAYS.between(today, calendar.dayOf(srs.due))
    return when {
      days <= 0 -> DueLabel.Today
      days == 1L -> DueLabel.Tomorrow
      days < 14 -> DueLabel.InDays(days.toInt())
      else -> DueLabel.InWeeks((days / 7.0).roundToInt())
    }
  }

  /** How far along to maturity the card is, for the little bar in each row (0…1). */
  fun maturity(srs: SrsState): Float = (srs.intervalDays.toFloat() / SrsState.MATURE_INTERVAL_DAYS).coerceIn(0f, 1f)
}
