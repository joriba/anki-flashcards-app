package app.flashcards.domain.srs

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Maps instants to "study days". Like Anki, a day starts at [rolloverHour] local time rather
 * than midnight, so a late-night session still counts towards the evening it started in.
 */
class StudyCalendar(val zone: ZoneId, val rolloverHour: Int = 4) {
  init {
    require(rolloverHour in 0..23) { "rolloverHour must be 0..23" }
  }

  fun dayOf(instant: Instant): LocalDate = instant.atZone(zone).minusHours(rolloverHour.toLong()).toLocalDate()

  /** First instant of [day]. Uses the zone's rules, so DST days are 23 or 25 hours long. */
  fun startOf(day: LocalDate): Instant = day.atTime(rolloverHour, 0).atZone(zone).toInstant()

  /** First instant after [day] (exclusive end). */
  fun endOf(day: LocalDate): Instant = startOf(day.plusDays(1))
}
