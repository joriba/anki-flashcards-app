package app.flashcards.debug

import app.flashcards.data.FlashRepository
import app.flashcards.data.db.FlashDatabase
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.domain.model.Example
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.Grade
import app.flashcards.domain.srs.Srs
import app.flashcards.domain.srs.StudyCalendar
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.flow.first

/**
 * The design's "Deutsch ⇄ English" deck, for debug builds and screenshot tests.
 *
 * Seeding replays three weeks of evening study sessions through the real scheduler, so card
 * states, the streak and the statistics are all genuine rather than hand-written numbers.
 */
object SampleDeck {
  private val schmetterlingDetails =
    """
    Origin: From East Central German “Schmetten” (cream). Folk belief held that butterflies, or witches in butterfly form, stole milk and cream.

    Forms: der Schmetterling, plural die Schmetterlinge. Compound: der Schmetterlingseffekt (the butterfly effect).

    Usage: The everyday word. “Falter” is the more technical term and also covers moths; “Sommervogel” sounds old-fashioned.

    Memory hook: Picture colour being scattered over a meadow: SCHMETTER-ling.
    """.trimIndent()

  private fun card(
    front: String, back: String, notes: String, ipa: String, icon: String?, vararg ex: Pair<String, String>,
  ) = CardContent(
    front = front, back = back, notes = notes, pronunciation = ipa,
    examples = ex.map { Example(it.first, it.second) },
    image = icon?.let { CardImage.Library(it) },
  )

  /** Cards in the order they're added: studied ones first, the three NEW ones last. */
  val cards: List<CardContent> =
    listOf(
      card("der Schmetterling", "butterfly", "noun · masc.", "/ˈʃmɛtɐlɪŋ/", "butterfly",
        "Ein Schmetterling landete auf meiner Hand." to "A butterfly landed on my hand.",
        "Im Sommer sieht man viele Schmetterlinge." to "In summer you see lots of butterflies.")
        .copy(details = schmetterlingDetails, detailsOrigin = DetailsOrigin.AiEdited),
      card("vergessen", "to forget", "verb · irregular", "/fɛɐ̯ˈɡɛsn̩/", null,
        "Ich habe den Schlüssel vergessen." to "I forgot the key.",
        "Vergiss nicht anzurufen!" to "Don’t forget to call!"),
      card("die Nachhaltigkeit", "sustainability", "noun · fem.", "/ˈnaːxhaltɪçkaɪt/", "leaf",
        "Nachhaltigkeit ist uns wichtig." to "Sustainability matters to us.",
        "Wir setzen auf Nachhaltigkeit." to "We are focusing on sustainability."),
      card("gemütlich", "cozy, comfortable", "adjective", "/ɡəˈmyːtlɪç/", null,
        "Das Café ist sehr gemütlich." to "The café is very cozy.",
        "Mach es dir gemütlich!" to "Make yourself at home!"),
      card("der Apfel", "apple", "noun · masc.", "/ˈapfl̩/", "apple",
        "Ein Apfel am Tag hält den Arzt fern." to "An apple a day keeps the doctor away.",
        "Ich esse gern Äpfel." to "I like eating apples."),
      card("der Flughafen", "airport", "noun · masc.", "/ˈfluːkˌhaːfn̩/", null,
        "Wir fahren mit dem Zug zum Flughafen." to "We’re taking the train to the airport.",
        "Der Flughafen liegt außerhalb der Stadt." to "The airport is outside the city."),
      card("das Fenster", "window", "noun · neut.", "/ˈfɛnstɐ/", "window",
        "Mach bitte das Fenster zu." to "Please close the window.",
        "Das Fenster geht zum Garten." to "The window faces the garden."),
      card("die Straße", "street", "noun · fem.", "/ˈʃtʁaːsə/", "road",
        "Die Straße ist gesperrt." to "The street is closed.",
        "Wir wohnen in einer ruhigen Straße." to "We live on a quiet street."),
      card("lernen", "to learn", "verb · regular", "/ˈlɛʁnən/", null,
        "Ich lerne jeden Tag zehn Minuten Deutsch." to "I learn German for ten minutes every day.",
        "Aus Fehlern lernt man." to "You learn from mistakes."),
      card("sich erinnern", "to remember", "verb · reflexive", "/zɪç ɛɐ̯ˈʔɪnɐn/", null,
        "Ich erinnere mich an den Urlaub." to "I remember the holiday.",
        "Erinnerst du dich an ihn?" to "Do you remember him?"),
      card("bezahlen", "to pay", "verb · regular", "/bəˈtsaːlən/", null,
        "Kann ich mit Karte bezahlen?" to "Can I pay by card?",
        "Wir bezahlen getrennt." to "We’re paying separately."),
      // New, never studied:
      card("die Heimat", "home, homeland", "noun · fem.", "/ˈhaɪmat/", "house",
        "Ich vermisse meine Heimat." to "I miss my homeland.",
        "Heimat ist mehr als ein Ort." to "Home is more than a place."),
      card("die Entscheidung", "decision", "noun · fem.", "/ɛntˈʃaɪ̯dʊŋ/", null,
        "Das war eine schwierige Entscheidung." to "That was a difficult decision.",
        "Wir müssen eine Entscheidung treffen." to "We have to make a decision."),
      card("die Verspätung", "delay", "noun · fem.", "/fɛɐ̯ˈʃpɛːtʊŋ/", null,
        "Der Zug hat zehn Minuten Verspätung." to "The train is ten minutes late.",
        "Entschuldigen Sie die Verspätung." to "Sorry for the delay."),
    )

  /** How many of [cards] are left unstudied (the last ones). */
  const val NEW_CARDS = 3

  /** Days of history to simulate, ending yesterday (today is left for the user). */
  const val HISTORY_DAYS = 20L

  /** Returns true if it seeded; does nothing when any deck exists. */
  suspend fun seedIfEmpty(db: FlashDatabase, calendar: StudyCalendar, now: Instant, srs: Srs = Srs()): Boolean {
    if (db.decks().observeAll().first().isNotEmpty()) return false

    val clock = ManualClock(calendar.zone)
    val repo = FlashRepository(db, srs, clock, calendar)
    val today = calendar.dayOf(now)
    val rng = Random(26)

    clock.now = calendar.startOf(today.minusDays(HISTORY_DAYS)).plus(Duration.ofHours(14))
    val deck = repo.createDeck(Language("de"), Language("en"))

    // Introduce the studied cards in three batches; the new ones arrive yesterday.
    val studied = cards.dropLast(NEW_CARDS)
    val batches = mapOf(HISTORY_DAYS to studied.take(6), 12L to studied.drop(6).take(3), 5L to studied.drop(9))

    for (daysAgo in HISTORY_DAYS downTo 1) {
      // Evening session at 19:00 local (study days start at 04:00, so +15h).
      clock.now = calendar.startOf(today.minusDays(daysAgo)).plus(Duration.ofHours(15))
      batches[daysAgo]?.forEach { repo.addCard(deck.id, it) }
      if (daysAgo == 1L) cards.takeLast(NEW_CARDS).forEach { repo.addCard(deck.id, it) }
      session(repo, deck.id, clock, rng, skipNew = daysAgo == 1L)
    }
    return true
  }

  /**
   * Reviews whatever is due, waiting out learning steps up to 20 minutes, like a real sitting.
   * On days with nothing due the learner studies two cards ahead, so the streak stays unbroken.
   */
  private suspend fun session(repo: FlashRepository, deckId: Long, clock: ManualClock, rng: Random, skipNew: Boolean) {
    val end = clock.now.plus(Duration.ofMinutes(45))
    var reviewed = 0
    while (clock.now.isBefore(end)) {
      val cards = repo.observeCards(deckId).first().filter { !(skipNew && it.srs.isNew) }
      val next = cards.minByOrNull { it.srs.due } ?: return
      val wait = Duration.between(clock.now, next.srs.due)
      if (wait > Duration.ofMinutes(20) && reviewed >= 2) return
      if (!wait.isNegative && wait <= Duration.ofMinutes(20)) clock.now = next.srs.due
      repo.grade(next.id, pickGrade(rng), durationMillis = rng.nextLong(6_000, 25_000))
      reviewed++
      clock.now = clock.now.plusSeconds(rng.nextLong(8, 20))
    }
  }

  private fun pickGrade(rng: Random): Grade =
    when (rng.nextInt(100)) {
      in 0 until 10 -> Grade.Again
      in 10 until 18 -> Grade.Hard
      in 18 until 90 -> Grade.Know
      else -> Grade.Easy
    }
}

/** A clock the seeder can move through the past. */
internal class ManualClock(private val zone: ZoneId, var now: Instant = Instant.EPOCH) : Clock() {
  override fun getZone(): ZoneId = zone

  override fun withZone(zone: ZoneId): Clock = ManualClock(zone, now)

  override fun instant(): Instant = now
}
