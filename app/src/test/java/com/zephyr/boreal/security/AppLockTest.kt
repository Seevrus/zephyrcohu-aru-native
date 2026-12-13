package com.zephyr.boreal.security

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration

class AppLockTest {
  private val time = FakeTimeSource()
  private val appLock = AppLock(time)

  private fun awayFor(duration: Duration) {
    appLock.onBackground()
    time.advance(duration)
    appLock.onForeground()
  }

  @Test
  fun `a freshly started app is locked`() {
    assertTrue(appLock.isLocked.value)
  }

  @Test
  fun `less than 15 minutes in the background keeps the app open`() {
    appLock.unlock()

    awayFor(Duration.ofMinutes(14).plusSeconds(59))

    assertFalse(appLock.isLocked.value)
  }

  @Test
  fun `15 minutes in the background locks the app`() {
    appLock.unlock()

    awayFor(Duration.ofMinutes(15))

    assertTrue(appLock.isLocked.value)
  }

  @Test
  fun `time spent in the foreground does not count`() {
    appLock.unlock()
    awayFor(Duration.ofMinutes(1))

    time.advance(Duration.ofHours(1))
    appLock.onForeground()

    assertFalse(appLock.isLocked.value)
  }
}
