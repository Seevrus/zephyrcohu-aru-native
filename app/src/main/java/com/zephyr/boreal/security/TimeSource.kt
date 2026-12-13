package com.zephyr.boreal.security

import android.os.SystemClock
import java.time.Instant
import javax.inject.Inject

interface TimeSource {
  /** The wall clock, which the user can change. */
  fun now(): Instant

  /** Time since the phone started, sleep included. Cannot be set back. */
  fun elapsedMillis(): Long
}

class SystemTimeSource
  @Inject
  constructor() : TimeSource {
    override fun now(): Instant = Instant.now()

    override fun elapsedMillis(): Long = SystemClock.elapsedRealtime()
  }
