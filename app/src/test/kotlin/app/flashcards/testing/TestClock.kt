package app.flashcards.testing

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** A clock tests can move: `clock.advance(Duration.ofDays(1))`. */
class TestClock(var now: Instant, private val zone: ZoneId = ZoneId.of("Europe/Zurich")) : Clock() {
  override fun getZone(): ZoneId = zone

  override fun withZone(zone: ZoneId): Clock = TestClock(now, zone)

  override fun instant(): Instant = now

  fun advance(d: Duration) {
    now = now.plus(d)
  }

  /** Jump to a local wall-clock time in this clock's zone, e.g. "2026-11-26T09:00". */
  fun setLocal(dateTime: String) {
    now = LocalDateTime.parse(dateTime).atZone(zone).toInstant()
  }
}
