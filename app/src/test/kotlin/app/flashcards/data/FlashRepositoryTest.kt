package app.flashcards.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.data.db.FlashDatabase
import app.flashcards.domain.model.CardContent
import app.flashcards.domain.model.CardImage
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.domain.model.Direction
import app.flashcards.domain.model.Example
import app.flashcards.domain.model.Language
import app.flashcards.domain.srs.CardPhase
import app.flashcards.domain.srs.Grade
import app.flashcards.domain.srs.Srs
import app.flashcards.domain.srs.SrsSettings
import app.flashcards.domain.srs.StudyCalendar
import app.flashcards.domain.stats.DueCounts
import app.flashcards.testing.TestClock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashRepositoryTest {
  private val zone = ZoneId.of("Europe/Zurich")
  private val clock = TestClock(java.time.Instant.EPOCH, zone)
  private lateinit var db: FlashDatabase
  private lateinit var repo: FlashRepository

  private val de = Language("de")
  private val en = Language("en")

  @Before
  fun setUp() {
    clock.setLocal("2026-11-26T09:00")
    db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FlashDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repo = FlashRepository(db, Srs(SrsSettings(fuzz = false)), clock, StudyCalendar(zone))
  }

  @After
  fun tearDown() = db.close()

  private val butterfly =
    CardContent(
      front = "  der Schmetterling ",
      back = "butterfly",
      notes = "noun · masculine",
      pronunciation = "/ˈʃmɛtɐlɪŋ/",
      examples = listOf(
        Example("Ein Schmetterling landete auf meiner Hand.", "A butterfly landed on my hand."),
        Example("  ", ""),
        Example("Im Sommer sieht man viele Schmetterlinge.", "In summer you see lots of butterflies."),
      ),
      details = "Origin: …",
      detailsOrigin = DetailsOrigin.Ai,
      image = CardImage.Library("butterfly"),
    )

  private suspend fun overview() = repo.observeDeckOverviews().first().single()

  @Test
  fun createsDecksWithDefaultNames() = runTest {
    val deck = repo.createDeck(de, en)
    assertEquals("Deutsch ⇄ English", deck.name)
    assertEquals("DE·EN", deck.pairTag)
    assertEquals(DeckOverview(deck, 0, DueCounts()), overview())
    repo.renameDeck(deck.id, "  Alltag  ")
    assertEquals("Alltag", repo.deck(deck.id)!!.name)
  }

  @Test
  fun addedCardsAreNormalisedAndDueAsNew() = runTest {
    val deck = repo.createDeck(de, en)
    val card = repo.addCard(deck.id, butterfly)

    assertEquals("der Schmetterling", card.front)
    assertEquals(2, card.examples.size) // blank example dropped, order kept
    assertEquals("Ein Schmetterling landete auf meiner Hand.", card.examples[0].text)
    assertEquals(CardImage.Library("butterfly"), card.image)
    assertEquals(DetailsOrigin.Ai, card.detailsOrigin)
    assertEquals(CardPhase.New, card.phase)
    assertEquals(DueCounts(new = 1), overview().due)
    assertEquals(listOf(card), repo.observeCards(deck.id).first())
  }

  @Test
  fun editingReplacesContentButKeepsTheSchedule() = runTest {
    val deck = repo.createDeck(de, en)
    val card = repo.addCard(deck.id, butterfly)
    val graded = repo.grade(card.id, Grade.Know, 4_000)
    clock.advance(Duration.ofMinutes(1))

    val edited = repo.updateCard(
      card.id,
      butterfly.copy(examples = listOf(Example("Neu.", "New.")), image = CardImage.Svg("<svg/>"), detailsOrigin = DetailsOrigin.AiEdited),
    )
    assertEquals(listOf(Example("Neu.", "New.")), edited.examples)
    assertEquals(CardImage.Svg("<svg/>"), edited.image)
    assertEquals(graded.srs, edited.srs)
    assertTrue(edited.updatedAt.isAfter(graded.updatedAt))
  }

  @Test
  fun gradingReschedulesAndLogsTheReview() = runTest {
    val deck = repo.createDeck(de, en)
    val card = repo.addCard(deck.id, butterfly)

    val learning = repo.grade(card.id, Grade.Know, 6_000)
    assertEquals(CardPhase.Learning, learning.phase)
    assertEquals(clock.now.plus(Duration.ofMinutes(10)), learning.srs.due)
    // Due again in 10 minutes, still today.
    assertEquals(DueCounts(learn = 1), overview().due)

    val stats = repo.dayStats(deck.id, LocalDate.of(2026, 11, 26))
    assertEquals(1, stats.reviews)
    assertEquals(1, stats.byGrade[Grade.Know])
    assertEquals(1, stats.newCount)
  }

  @Test
  fun graduatedCardsLeaveTodaysQueueAndShowUpOnTheirDay() = runTest {
    val deck = repo.createDeck(de, en)
    val card = repo.addCard(deck.id, butterfly)
    val review = repo.grade(card.id, Grade.Easy, 2_000)
    assertEquals(DueCounts(), overview().due)

    val dueDay = repo.calendar.dayOf(review.srs.due)
    assertTrue(dueDay.isAfter(repo.today()))
    assertEquals(1, repo.scheduledOn(deck.id, dueDay))
    assertEquals(0, repo.scheduledOn(deck.id, dueDay.plusDays(1)))

    // On that day it counts as due review work.
    clock.now = repo.calendar.startOf(dueDay).plus(Duration.ofHours(6))
    assertEquals(DueCounts(review = 1), overview().due)
  }

  @Test
  fun studyingAheadIsFlagged() = runTest {
    val deck = repo.createDeck(de, en)
    val card = repo.addCard(deck.id, butterfly)
    repo.grade(card.id, Grade.Easy, 1_000) // new → not ahead
    repo.grade(card.id, Grade.Know, 1_000) // due on a later day → ahead
    val flags = db.reviews().between(deck.id, 0, Long.MAX_VALUE).map { it.ahead }
    assertEquals(listOf(false, true), flags)
  }

  @Test
  fun lateNightReviewsCountTowardsTheEveningsStudyDay() = runTest {
    val deck = repo.createDeck(de, en)
    val a = repo.addCard(deck.id, butterfly)
    val b = repo.addCard(deck.id, butterfly.copy(front = "die Heimat"))
    clock.setLocal("2026-11-26T23:00")
    repo.grade(a.id, Grade.Know, 1_000)
    clock.setLocal("2026-11-27T02:30")
    repo.grade(b.id, Grade.Again, 1_000)

    assertEquals(2, repo.dayStats(deck.id, LocalDate.of(2026, 11, 26)).reviews)
    assertEquals(0, repo.dayStats(deck.id, LocalDate.of(2026, 11, 27)).reviews)
    assertEquals(50, repo.dayStats(deck.id, LocalDate.of(2026, 11, 26)).recalledPercent)
  }

  @Test
  fun reviewDurationsAreCappedAtFiveMinutes() = runTest {
    val deck = repo.createDeck(de, en)
    val card = repo.addCard(deck.id, butterfly)
    repo.grade(card.id, Grade.Know, Duration.ofHours(2).toMillis())
    assertEquals(5, repo.dayStats(deck.id, repo.today()).minutes)
  }

  @Test
  fun deletingACardKeepsItsReviewsInTheStatistics() = runTest {
    val deck = repo.createDeck(de, en)
    val card = repo.addCard(deck.id, butterfly)
    repo.grade(card.id, Grade.Know, 1_000)
    repo.deleteCard(card.id)

    assertNull(repo.card(card.id))
    assertEquals(0, overview().totalCards)
    assertEquals(1, repo.dayStats(deck.id, repo.today()).reviews)
    assertNull(db.reviews().between(deck.id, 0, Long.MAX_VALUE).single().cardId)
  }

  @Test
  fun deletingADeckRemovesCardsExamplesAndHistory() = runTest {
    val keep = repo.createDeck(Language("es"), en)
    val drop = repo.createDeck(de, en)
    val card = repo.addCard(drop.id, butterfly)
    repo.grade(card.id, Grade.Know, 1_000)
    repo.addCard(keep.id, CardContent("la mariposa", "butterfly"))

    repo.deleteDeck(drop.id)

    assertEquals(listOf(keep.id), repo.observeDeckOverviews().first().map { it.deck.id })
    assertNull(repo.card(card.id))
    assertEquals(0, db.query("SELECT * FROM examples", null).use { it.count })
    assertEquals(0, db.reviews().between(drop.id, 0, Long.MAX_VALUE).size)
  }

  @Test
  fun overviewsCountEachDeckSeparately() = runTest {
    val de1 = repo.createDeck(de, en)
    val es = repo.createDeck(Language("es"), en)
    repeat(3) { repo.addCard(de1.id, butterfly.copy(front = "Wort $it")) }
    val known = repo.addCard(es.id, CardContent("la casa", "house"))
    repo.grade(known.id, Grade.Know, 1_000)

    val byName = repo.observeDeckOverviews().first().associate { it.deck.name to (it.totalCards to it.due) }
    assertEquals(3 to DueCounts(new = 3), byName["Deutsch ⇄ English"])
    assertEquals(1 to DueCounts(learn = 1), byName["Español ⇄ English"])
  }

  @Test
  fun streakSpansDecksAndBreaksAfterAMissedDay() = runTest {
    val d = repo.createDeck(de, en)
    val e = repo.createDeck(Language("es"), en)
    val c1 = repo.addCard(d.id, butterfly)
    val c2 = repo.addCard(e.id, CardContent("la casa", "house"))

    repo.grade(c1.id, Grade.Know, 1_000) // Thu 26
    clock.setLocal("2026-11-27T20:00")
    repo.grade(c2.id, Grade.Know, 1_000) // Fri 27, other deck
    clock.setLocal("2026-11-28T08:00")
    assertEquals(2, repo.observeStreak().first()) // Sat, nothing yet: still alive
    repo.grade(c1.id, Grade.Know, 1_000)
    assertEquals(3, repo.observeStreak().first())

    clock.setLocal("2026-11-30T08:00") // skipped Sunday
    assertEquals(0, repo.observeStreak().first())
  }

  @Test
  fun reviewsPerDayCoverTheRequestedWeek() = runTest {
    val deck = repo.createDeck(de, en)
    val card = repo.addCard(deck.id, butterfly)
    clock.setLocal("2026-11-23T10:00")
    repeat(3) { repo.grade(card.id, Grade.Again, 1_000) }
    clock.setLocal("2026-11-25T10:00")
    repo.grade(card.id, Grade.Know, 1_000)

    val week = (23..29).map { LocalDate.of(2026, 11, it) }
    val perDay = repo.observeReviewsPerDay(deck.id, week).first()
    assertEquals(week, perDay.keys.toList())
    assertEquals(listOf(3, 0, 1, 0, 0, 0, 0), perDay.values.toList())
  }

  @Test
  fun unknownCardsAndBlankNamesAreRejected() = runTest {
    try {
      repo.grade(999, Grade.Know, 0)
      fail("expected NoSuchElementException")
    } catch (expected: NoSuchElementException) {}
    try {
      repo.createDeck(de, en, name = " ")
      fail("expected IllegalArgumentException")
    } catch (expected: IllegalArgumentException) {}
  }

  // ---- Reverse cards ----

  @Test
  fun everyCardHasAReverseScheduleThatOnlyCountsOnceTheDeckStudiesIt() = runTest {
    val deck = repo.createDeck(de, en)
    val card = repo.addCard(deck.id, butterfly)
    assertTrue(card.reverse!!.isNew)
    repo.grade(card.id, Grade.Know, 1_000)
    // Off: the reverse side isn't due, and nothing counts twice.
    assertEquals(DueCounts(learn = 1), overview().due)

    repo.setStudyReverse(deck.id, true)
    assertTrue(overview().deck.studyReverse)
    assertEquals(DueCounts(new = 1, learn = 1), overview().due)
    assertEquals(1, overview().totalCards) // still one card, with two sides to study
  }

  @Test
  fun theReverseSideOfANewCardWaitsForTheFront() = runTest {
    val deck = repo.createDeck(de, en)
    repo.setStudyReverse(deck.id, true)
    repo.addCard(deck.id, butterfly)
    assertEquals(DueCounts(new = 1), overview().due)
  }

  @Test
  fun gradingTheReverseKeepsTheFrontsSchedule() = runTest {
    val deck = repo.createDeck(de, en)
    repo.setStudyReverse(deck.id, true)
    val card = repo.addCard(deck.id, butterfly)
    val forward = repo.grade(card.id, Grade.Know, 1_000)
    clock.advance(Duration.ofMinutes(1))

    val after = repo.grade(card.id, Grade.Easy, 2_000, Direction.Reverse)
    assertEquals(forward.srs, after.srs)
    assertEquals(CardPhase.Review, after.reverse!!.phase)
    assertEquals(clock.now, after.reverse!!.lastReview)

    val logs = db.reviews().between(deck.id, 0, Long.MAX_VALUE).map { it.direction }
    assertEquals(listOf(Direction.Forward, Direction.Reverse), logs)
  }
}
