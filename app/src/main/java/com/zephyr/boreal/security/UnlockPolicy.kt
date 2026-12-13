package com.zephyr.boreal.security

import com.zephyr.boreal.store.user.DeviceRecord
import java.time.Duration
import java.time.Instant

/**
 * The rules of unlocking: when the phone may check the PIN or pattern itself, and how long it
 * waits after wrong entries. The waits are those of the server (`config/boreal.php`).
 */
object UnlockPolicy {
  /** How long after the last server confirmation the phone may check an entry on its own. */
  private val OFFLINE_GRACE: Duration = Duration.ofHours(24)

  /** Wrong entries in a row after which only the server may check. */
  const val LOCAL_ATTEMPT_LIMIT = 20

  private val LONGEST_WAIT: Duration = Duration.ofMinutes(15)
  private val WAITS =
    listOf(
      Duration.ofSeconds(30),
      Duration.ofMinutes(1),
      Duration.ofMinutes(5),
      LONGEST_WAIT,
    )
  private const val FIRST_ATTEMPT_WITH_WAIT = 5
  private const val ALMOST_A_SECOND = 999L

  fun canCheckLocally(
    record: DeviceRecord,
    now: Instant,
  ): Boolean {
    val confirmedAt = record.lastServerConfirmedAt?.toInstantOrNull()
    if (!record.hasSecret || record.requiresOnlineUnlock || confirmedAt == null) {
      return false
    }

    val age = Duration.between(confirmedAt, now)
    // A negative age means the clock was set back.
    return !age.isNegative && age < OFFLINE_GRACE
  }

  fun waitAfter(failedAttempts: Int): Duration =
    if (failedAttempts < FIRST_ATTEMPT_WITH_WAIT) {
      Duration.ZERO
    } else {
      WAITS[minOf(failedAttempts - FIRST_ATTEMPT_WITH_WAIT, WAITS.lastIndex)]
    }

  fun remainingWaitSeconds(
    record: DeviceRecord,
    now: Instant,
  ): Int {
    val until = record.nextAttemptAt?.toInstantOrNull() ?: return 0
    val remaining = Duration.between(now, until).coerceIn(Duration.ZERO, LONGEST_WAIT)
    // Rounded up, so that "0" only shows once the next entry is really accepted.
    return remaining.plusMillis(ALMOST_A_SECOND).seconds.toInt()
  }

  private fun String.toInstantOrNull(): Instant? = runCatching { Instant.parse(this) }.getOrNull()
}
