package com.zephyr.boreal.security

import java.time.Duration
import java.time.Instant

/** A clock the test moves by hand. */
class FakeTimeSource(
  var instant: Instant = Instant.parse("2026-12-13T08:00:00Z"),
) : TimeSource {
  private var elapsed = 0L

  override fun now(): Instant = instant

  override fun elapsedMillis(): Long = elapsed

  fun advance(duration: Duration) {
    instant = instant.plus(duration)
    elapsed += duration.toMillis()
  }
}
