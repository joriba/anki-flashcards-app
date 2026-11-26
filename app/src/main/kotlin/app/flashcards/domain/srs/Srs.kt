package app.flashcards.domain.srs

import io.github.openspacedrepetition.Card as FsrsCard
import io.github.openspacedrepetition.Rating
import io.github.openspacedrepetition.Scheduler
import io.github.openspacedrepetition.State
import java.time.Duration
import java.time.Instant

/** The four swipe grades. "Know" is FSRS's GOOD. */
enum class Grade(internal val rating: Rating) {
  Again(Rating.AGAIN),
  Hard(Rating.HARD),
  Know(Rating.GOOD),
  Easy(Rating.EASY),
}

/** FSRS's own learning state (stored as-is). */
enum class FsrsState {
  Learning,
  Review,
  Relearning,
}

/** What the UI calls a card's state: NEW / LEARNING / REVIEW / MATURE. */
enum class CardPhase {
  New,
  Learning,
  Review,
  Mature;

  val label: String get() = name.uppercase()
}

/** Scheduling memory of one card. A fresh card is FSRS Learning, step 0, due immediately. */
data class SrsState(
  val fsrsState: FsrsState = FsrsState.Learning,
  val step: Int? = 0,
  val stability: Double? = null,
  val difficulty: Double? = null,
  val due: Instant,
  val lastReview: Instant? = null,
) {
  val isNew: Boolean get() = lastReview == null

  /** Scheduled interval in whole days (0 while new or in learning steps). */
  val intervalDays: Long
    get() = if (lastReview == null || fsrsState != FsrsState.Review) 0 else Duration.between(lastReview, due).toDays()

  val phase: CardPhase
    get() =
      when {
        isNew -> CardPhase.New
        fsrsState != FsrsState.Review -> CardPhase.Learning
        intervalDays >= MATURE_INTERVAL_DAYS -> CardPhase.Mature
        else -> CardPhase.Review
      }

  companion object {
    /** Anki's definition of a mature card. */
    const val MATURE_INTERVAL_DAYS = 21L

    fun newCard(now: Instant) = SrsState(due = now)
  }
}

data class SrsSettings(
  val desiredRetention: Double = 0.9,
  val learningSteps: List<Duration> = listOf(Duration.ofMinutes(1), Duration.ofMinutes(10)),
  val relearningSteps: List<Duration> = listOf(Duration.ofMinutes(10)),
  val maximumIntervalDays: Int = 36500,
  /** Spreads reviews by a few percent so cards added together don't stay clumped. */
  val fuzz: Boolean = true,
  val randomSeed: Int = 42,
)

/**
 * Thin adapter over java-fsrs (the Open Spaced Repetition reference port, FSRS-6 default
 * parameters). Keeps the library's types out of the rest of the app.
 */
class Srs(settings: SrsSettings = SrsSettings()) {
  private val scheduler: Scheduler =
    Scheduler.builder()
      .desiredRetention(settings.desiredRetention)
      .learningSteps(settings.learningSteps.toTypedArray())
      .relearningSteps(settings.relearningSteps.toTypedArray())
      .maximumInterval(settings.maximumIntervalDays)
      .enableFuzzing(settings.fuzz)
      .randomSeedNumber(settings.randomSeed)
      .build()

  /** Applies [grade] at [at] and returns the card's next state. */
  fun review(state: SrsState, grade: Grade, at: Instant): SrsState {
    // The scheduler's fuzz RNG is shared mutable state.
    val next = synchronized(scheduler) { scheduler.reviewCard(state.toFsrs(), grade.rating, at).card() }
    return next.toSrs()
  }

  /** Probability (0–1) that the card is remembered at [at]; null for new cards. */
  fun retrievability(state: SrsState, at: Instant): Double? =
    if (state.isNew) null else scheduler.getCardRetrievability(state.toFsrs(), at)

  private fun SrsState.toFsrs(): FsrsCard =
    FsrsCard.builder()
      // The id only labels review logs inside the library; a fixed value also avoids its
      // clock-based default (which sleeps 1 ms per card).
      .cardId(0)
      .state(
        when (fsrsState) {
          FsrsState.Learning -> State.LEARNING
          FsrsState.Review -> State.REVIEW
          FsrsState.Relearning -> State.RELEARNING
        }
      )
      .step(step)
      .stability(stability)
      .difficulty(difficulty)
      .due(due)
      .lastReview(lastReview)
      .build()

  private fun FsrsCard.toSrs() =
    SrsState(
      fsrsState =
        when (state!!) {
          State.LEARNING -> FsrsState.Learning
          State.REVIEW -> FsrsState.Review
          State.RELEARNING -> FsrsState.Relearning
        },
      step = step,
      stability = stability,
      difficulty = difficulty,
      due = due,
      lastReview = lastReview,
    )
}
