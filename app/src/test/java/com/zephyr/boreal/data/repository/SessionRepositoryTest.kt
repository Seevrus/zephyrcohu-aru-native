package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.dto.request.StepUpRequestDto
import com.zephyr.boreal.api.dto.request.UnlockEventsRequestDto
import com.zephyr.boreal.api.dto.request.UnlockRequestDto
import com.zephyr.boreal.api.dto.response.DataEnvelopeDto
import com.zephyr.boreal.api.dto.response.StepUpGrantDto
import com.zephyr.boreal.domain.model.StepUpPurpose
import com.zephyr.boreal.store.user.ActivationState
import com.zephyr.boreal.store.user.DeactivationNotice
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import retrofit2.Response
import java.io.IOException
import java.security.Signature
import java.util.Base64

class SessionRepositoryTest {
  private fun sessionTest(block: suspend SessionFixture.() -> Unit) =
    runTest {
      val fixture = SessionFixture(backgroundScope)
      fixture.activate()
      fixture.block()
    }

  private suspend fun SessionFixture.record() = store.currentState().device

  private suspend fun SessionFixture.token() = store.currentState().storedToken?.token

  @Test
  fun `an unlock proves the key, sends the app version and stores the new session`() =
    sessionTest {
      whenever(sessionApi.unlock(any())).thenReturn(sessionAnswer())
      time.advance(java.time.Duration.ofHours(30))

      assertEquals(UnlockResult.Success, repository.unlockOnServer("246810"))

      val request = argumentCaptor<UnlockRequestDto>()
      verify(sessionApi).unlock(request.capture())
      assertEquals(keys.fingerprint(), request.firstValue.deviceFingerprint)
      assertEquals("246810", request.firstValue.secret)
      assertEquals("0.52.0", request.firstValue.appVersion)
      val verification = Signature.getInstance("SHA256withECDSA")
      verification.initVerify(keys.publicKey)
      verification.update("nonce-1".toByteArray())
      assertTrue(verification.verify(Base64.getDecoder().decode(request.firstValue.nonceSignature)))
      assertEquals("new-token", token())
      assertEquals(time.now().toString(), record().lastServerConfirmedAt)
      verify(userDao).insertUser(any())
    }

  @Test
  fun `a wrong secret reports what the server says about further tries`() =
    sessionTest {
      whenever(sessionApi.unlock(any()))
        .thenThrow(refusal(401, "invalid_secret", ""","attemptsLeft":15,"retryAfter":30"""))

      assertEquals(UnlockResult.WrongSecret(15, 30), repository.unlockOnServer("000000"))
      assertEquals("old-token", token())
    }

  @Test
  fun `during a wait the server says how long`() =
    sessionTest {
      whenever(sessionApi.unlock(any())).thenThrow(refusal(429, "retry_later", ""","retryAfter":20"""))

      assertEquals(UnlockResult.Wait(20), repository.unlockOnServer("246810"))
    }

  @Test
  fun `a locked phone loses its session and shows as locked`() =
    sessionTest {
      appLock.unlock()
      whenever(sessionApi.unlock(any())).thenThrow(refusal(423, "device_locked"))

      assertEquals(UnlockResult.DeviceLocked, repository.unlockOnServer("246810"))

      assertTrue(record().isDeviceLocked)
      assertTrue(appLock.isLocked.value)
      assertNull(token())
    }

  @Test
  fun `a revoked phone forgets its activation and keys`() =
    sessionTest {
      whenever(sessionApi.unlock(any())).thenThrow(refusal(403, "device_revoked"))

      assertEquals(UnlockResult.Deactivated, repository.unlockOnServer("246810"))

      assertEquals(ActivationState.NONE, record().activationState)
      assertEquals(DeactivationNotice.REVOKED, record().notice)
      assertEquals(1, keys.deleted)
      verify(userDao).clearUser()
      verify(cacheMetadataDao).clearCacheMetadata("get_current_user")
    }

  @Test
  fun `a key the server rejects twice needs a new activation`() =
    sessionTest {
      // A new error each time, as the server would send: a body can only be read once.
      whenever(sessionApi.refresh(any())).doAnswer { throw refusal(401, "invalid_signature") }

      assertNull(repository.refresh("old-token"))

      verify(sessionApi, times(2)).refresh(any())
      assertEquals(DeactivationNotice.KEY_MISMATCH, record().notice)
    }

  @Test
  fun `a single rejected signature is retried with a new nonce`() =
    sessionTest {
      var calls = 0
      whenever(sessionApi.refresh(any())).doAnswer {
        calls++
        if (calls == 1) throw refusal(401, "invalid_signature")
        sessionAnswer()
      }

      assertEquals("new-token", repository.refresh("old-token"))
      assertEquals(ActivationState.ACTIVATED, record().activationState)
    }

  @Test
  fun `a token that was already replaced is used without asking the server`() =
    sessionTest {
      assertEquals("old-token", repository.refresh("older-token"))

      verify(sessionApi, never()).refresh(any())
    }

  @Test
  fun `no network leaves everything as it was`() =
    sessionTest {
      whenever(sessionApi.unlock(any())).doAnswer { throw IOException("offline") }

      assertEquals(UnlockResult.Offline, repository.unlockOnServer("246810"))
      assertEquals("old-token", token())
    }

  @Test
  fun `an unlock without network is queued with its time`() =
    sessionTest {
      repository.confirmLocalUnlock("246810", "2026-12-13T08:00:00Z", isOnline = false)

      assertEquals(listOf("2026-12-13T08:00:00Z"), record().pendingOfflineUnlocks)
      verify(sessionApi, never()).unlock(any())
    }

  @Test
  fun `an unlock the server could not be reached for is queued too`() =
    sessionTest {
      whenever(sessionApi.unlock(any())).doAnswer { throw IOException("timeout") }

      repository.confirmLocalUnlock("246810", "2026-12-13T08:00:00Z", isOnline = true)

      assertEquals(listOf("2026-12-13T08:00:00Z"), record().pendingOfflineUnlocks)
    }

  @Test
  fun `a secret the server refuses locks the app until the server accepts one`() =
    sessionTest {
      appLock.unlock()
      whenever(sessionApi.unlock(any())).thenThrow(refusal(401, "invalid_secret", ""","attemptsLeft":19"""))

      repository.confirmLocalUnlock("246810", time.now().toString(), isOnline = true)

      assertTrue(appLock.isLocked.value)
      assertTrue(record().requiresOnlineUnlock)
    }

  @Test
  fun `queued unlocks are sent 50 at a time and dropped once accepted`() =
    sessionTest {
      repeat(60) { store.addOfflineUnlock("2026-12-13T08:00:%02dZ".format(it)) }

      repository.flushOfflineUnlocks()

      val requests = argumentCaptor<UnlockEventsRequestDto>()
      verify(api, times(2)).unlockEvents(requests.capture())
      assertEquals(listOf(50, 10), requests.allValues.map { it.events.size })
      assertTrue(record().pendingOfflineUnlocks.isEmpty())
    }

  @Test
  fun `queued unlocks stay when the server does not take them`() =
    sessionTest {
      store.addOfflineUnlock("2026-12-13T08:00:00Z")
      whenever(api.unlockEvents(any())).thenReturn(Response.error(500, okhttp3.ResponseBody.create(null, "")))

      repository.flushOfflineUnlocks()

      assertEquals(1, record().pendingOfflineUnlocks.size)
    }

  @Test
  fun `a step-up proves the key and gives the grant`() =
    sessionTest {
      whenever(api.stepUp(any())).thenReturn(DataEnvelopeDto(StepUpGrantDto("grant-1", 120)))

      assertEquals(StepUpResult.Granted("grant-1"), repository.stepUp("246810", StepUpPurpose.START_ROUND))

      val request = argumentCaptor<StepUpRequestDto>()
      verify(api).stepUp(request.capture())
      assertEquals("246810", request.firstValue.secret)
      assertEquals("start_round", request.firstValue.purpose)
      assertEquals("nonce-1", request.firstValue.nonce)
      assertEquals("old-token", token())
    }

  @Test
  fun `a refused step-up says why, like an unlock`() =
    sessionTest {
      whenever(api.stepUp(any()))
        .thenThrow(refusal(401, "invalid_secret", ""","attemptsLeft":15,"retryAfter":30"""))

      assertEquals(
        StepUpResult.Refused(UnlockResult.WrongSecret(15, 30)),
        repository.stepUp("000000", StepUpPurpose.START_LOADING),
      )
    }

  @Test
  fun `a step-up on a locked phone locks the app`() =
    sessionTest {
      appLock.unlock()
      whenever(api.stepUp(any())).thenThrow(refusal(423, "device_locked"))

      assertEquals(
        StepUpResult.Refused(UnlockResult.DeviceLocked),
        repository.stepUp("246810", StepUpPurpose.START_ROUND),
      )
      assertTrue(appLock.isLocked.value)
    }

  @Test
  fun `an expired token can be renewed while a step-up is waiting`() =
    sessionTest {
      whenever(sessionApi.refresh(any())).thenReturn(sessionAnswer())
      var renewed: String? = null
      api.stub {
        onBlocking { stepUp(any()) } doSuspendableAnswer {
          // What the authenticator does on a 401, in the middle of the call.
          renewed = repository.refresh("old-token")
          DataEnvelopeDto(StepUpGrantDto("grant-1", 120))
        }
      }

      assertEquals(StepUpResult.Granted("grant-1"), repository.stepUp("246810", StepUpPurpose.START_ROUND))
      assertEquals("new-token", renewed)
    }
}
