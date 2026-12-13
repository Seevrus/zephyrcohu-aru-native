package com.zephyr.boreal.security

import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.store.user.DeviceRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

class UnlockPolicyTest {
  private val confirmedAt = Instant.parse("2026-12-13T08:00:00Z")
  private val record =
    DeviceRecord(
      secretKind = SecretKind.PIN,
      localVerifier = "value",
      verifierSalt = "salt",
      lastServerConfirmedAt = confirmedAt.toString(),
    )

  private fun after(duration: Duration) = confirmedAt.plus(duration)

  @Test
  fun `the phone may check the entry itself for less than 24 hours`() {
    assertTrue(UnlockPolicy.canCheckLocally(record, after(Duration.ofHours(23).plusMinutes(59))))
    assertFalse(UnlockPolicy.canCheckLocally(record, after(Duration.ofHours(24))))
  }

  @Test
  fun `a clock set back to before the confirmation needs the server`() {
    assertFalse(UnlockPolicy.canCheckLocally(record, after(Duration.ofMinutes(-1))))
  }

  @Test
  fun `without a confirmation, a verifier or after a server refusal the server has to check`() {
    val now = after(Duration.ofMinutes(1))

    assertFalse(UnlockPolicy.canCheckLocally(record.copy(lastServerConfirmedAt = null), now))
    assertFalse(UnlockPolicy.canCheckLocally(record.copy(localVerifier = null), now))
    assertFalse(UnlockPolicy.canCheckLocally(record.copy(requiresOnlineUnlock = true), now))
  }

  @Test
  fun `the waits grow after the fifth wrong entry`() {
    val seconds = (1..10).map { UnlockPolicy.waitAfter(it).seconds }

    assertEquals(listOf(0L, 0L, 0L, 0L, 30L, 60L, 300L, 900L, 900L, 900L), seconds)
  }

  @Test
  fun `the remaining wait counts down to zero and never exceeds the longest wait`() {
    val waiting = record.copy(nextAttemptAt = after(Duration.ofSeconds(30)).toString())

    assertEquals(20, UnlockPolicy.remainingWaitSeconds(waiting, after(Duration.ofSeconds(10))))
    assertEquals(0, UnlockPolicy.remainingWaitSeconds(waiting, after(Duration.ofSeconds(31))))
    assertEquals(900, UnlockPolicy.remainingWaitSeconds(waiting, after(Duration.ofHours(-2))))
    assertEquals(0, UnlockPolicy.remainingWaitSeconds(record, confirmedAt))
  }
}
