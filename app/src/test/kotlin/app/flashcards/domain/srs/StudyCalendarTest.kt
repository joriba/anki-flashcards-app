package app.flashcards.domain.srs

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StudyCalendarTest {
  private val zurich = ZoneId.of("Europe/Zurich")
  private val cal = StudyCalendar(zurich)

  private fun local(s: String): Instant = java.time.LocalDateTime.parse(s).atZone(zurich).toInstant()

  @Test
  fun `the study day rolls over at 4am local time`() {
    assertEquals(LocalDate.of(2026, 11, 25), cal.dayOf(local("2026-11-26T03:59:59")))
    assertEquals(LocalDate.of(2026, 11, 26), cal.dayOf(local("2026-11-26T04:00:00")))
    assertEquals(LocalDate.of(2026, 11, 26), cal.dayOf(local("2026-11-26T23:30:00")))
    assertEquals(LocalDate.of(2026, 11, 26), cal.dayOf(local("2026-11-27T01:00:00")))
  }

  @Test
  fun `start and end bracket the day`() {
    val day = LocalDate.of(2026, 11, 26)
    assertEquals(local("2026-11-26T04:00:00"), cal.startOf(day))
    assertEquals(local("2026-11-27T04:00:00"), cal.endOf(day))
    assertEquals(day, cal.dayOf(cal.startOf(day)))
    assertEquals(day, cal.dayOf(cal.endOf(day).minusMillis(1)))
  }

  @Test
  fun `daylight saving days are 23 and 25 hours long`() {
    assertEquals(Duration.ofHours(23), Duration.between(cal.startOf(LocalDate.of(2026, 3, 28)), cal.endOf(LocalDate.of(2026, 3, 28))))
    assertEquals(Duration.ofHours(25), Duration.between(cal.startOf(LocalDate.of(2026, 10, 24)), cal.endOf(LocalDate.of(2026, 10, 24))))
  }

  @Test
  fun `midnight rollover is supported and invalid hours rejected`() {
    val midnight = StudyCalendar(zurich, rolloverHour = 0)
    assertEquals(LocalDate.of(2026, 11, 27), midnight.dayOf(local("2026-11-27T00:00:00")))
    assertThrows(IllegalArgumentException::class.java) { StudyCalendar(zurich, 24) }
  }
}
