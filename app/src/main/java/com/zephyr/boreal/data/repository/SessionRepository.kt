package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.DeviceAuthApiService
import com.zephyr.boreal.api.apiError
import com.zephyr.boreal.api.dto.request.RefreshRequestDto
import com.zephyr.boreal.api.dto.request.StepUpRequestDto
import com.zephyr.boreal.api.dto.request.UnlockEventDto
import com.zephyr.boreal.api.dto.request.UnlockEventsRequestDto
import com.zephyr.boreal.api.dto.request.UnlockRequestDto
import com.zephyr.boreal.api.dto.response.DataEnvelopeDto
import com.zephyr.boreal.api.dto.response.LoginResponseDto
import com.zephyr.boreal.data.local.dao.UserDao
import com.zephyr.boreal.data.mapper.toDomain
import com.zephyr.boreal.data.mapper.toEntity
import com.zephyr.boreal.di.SessionApi
import com.zephyr.boreal.domain.model.StepUpPurpose
import com.zephyr.boreal.domain.model.canUseApp
import com.zephyr.boreal.security.AppLock
import com.zephyr.boreal.security.DeviceKeyManager
import com.zephyr.boreal.security.KeyEncoding
import com.zephyr.boreal.security.TimeSource
import com.zephyr.boreal.store.user.ActivationState
import com.zephyr.boreal.store.user.DeactivationNotice
import com.zephyr.boreal.store.user.StoredToken
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** What came of asking the server for a session. */
sealed interface UnlockResult {
  data object Success : UnlockResult

  data class WrongSecret(
    val attemptsLeft: Int?,
    val retryAfterSeconds: Int?,
  ) : UnlockResult

  /** Too many wrong entries: nothing is checked for this long. */
  data class Wait(
    val seconds: Int,
  ) : UnlockResult

  data object DeviceLocked : UnlockResult

  /** The activation is gone: the phone has to be activated again. */
  data object Deactivated : UnlockResult

  data object Offline : UnlockResult

  data object Failed : UnlockResult
}

/** What came of asking the server to allow one sensitive operation. */
sealed interface StepUpResult {
  data class Granted(
    val grant: String,
  ) : StepUpResult

  /** Refused for the same reasons as an unlock; never [UnlockResult.Success]. */
  data class Refused(
    val reason: UnlockResult,
  ) : StepUpResult
}

/**
 * The phone's session with the server: unlocking, renewing an expired token, step-ups and
 * reporting the unlocks made offline. Unlock and refresh run one at a time, because each new
 * session ends the previous one.
 */
@Singleton
@Suppress("LongParameterList")
class SessionRepository
  @Inject
  constructor(
    // Without the authenticator, so that a refresh can never wait for itself.
    @param:SessionApi private val sessionApi: DeviceAuthApiService,
    private val api: DeviceAuthApiService,
    private val keys: DeviceKeyManager,
    private val userDao: UserDao,
    private val store: UserSessionStore,
    private val standing: DeviceStanding,
    private val appLock: AppLock,
    private val deviceInfo: DeviceInfo,
    private val time: TimeSource,
    private val json: Json,
  ) {
    private data class Proof(
      val fingerprint: String,
      val nonce: String,
      val signature: String,
    )

    /** What the server said to a call made with the phone's proof. */
    private sealed interface Proven<out T> {
      data class Accepted<T>(
        val value: T,
      ) : Proven<T>

      data class Refused(
        val result: UnlockResult,
      ) : Proven<Nothing>
    }

    private val sessionMutex = Mutex()
    private val flushMutex = Mutex()

    /** Whether the user last seen on this phone lacked the role the app needs. */
    suspend fun isAppRoleMissing(): Boolean =
      userDao
        .getUser()
        .first()
        ?.toDomain()
        ?.canUseApp == false

    suspend fun unlockOnServer(secret: String): UnlockResult =
      sessionMutex.withLock {
        startSession { proof ->
          sessionApi.unlock(
            UnlockRequestDto(proof.fingerprint, proof.nonce, proof.signature, secret, deviceInfo.appVersion),
          )
        }
      }

    /**
     * The token to use instead of [staleToken], renewed with the phone's key if nobody has done it
     * yet. Null if there is none to be had.
     */
    suspend fun refresh(staleToken: String?): String? =
      sessionMutex.withLock {
        val state = store.currentState()
        val current = state.storedToken?.token
        when {
          current != null && current != staleToken -> current
          state.device.activationState != ActivationState.ACTIVATED -> null
          else -> {
            val result =
              startSession { proof ->
                sessionApi.refresh(
                  RefreshRequestDto(proof.fingerprint, proof.nonce, proof.signature, deviceInfo.appVersion),
                )
              }
            if (result == UnlockResult.Success) store.currentState().storedToken?.token else null
          }
        }
      }

    /**
     * Has the server check the secret for one operation. Not under the session lock: an expired
     * token is renewed while this call waits, and the renewal takes that lock.
     */
    suspend fun stepUp(
      secret: String,
      purpose: StepUpPurpose,
    ): StepUpResult {
      val answer =
        proven { proof ->
          api
            .stepUp(StepUpRequestDto(proof.nonce, proof.signature, secret, purpose.wireName))
            .data
            .grant
        }
      return when (answer) {
        is Proven.Accepted -> StepUpResult.Granted(answer.value)
        is Proven.Refused -> StepUpResult.Refused(answer.result)
      }
    }

    /** The server's side of an unlock the phone has already let through. */
    suspend fun confirmLocalUnlock(
      secret: String,
      unlockedAt: String,
      isOnline: Boolean,
    ) {
      when (if (isOnline) unlockOnServer(secret) else UnlockResult.Offline) {
        UnlockResult.Success -> flushOfflineUnlocks()
        is UnlockResult.WrongSecret -> {
          store.requireOnlineUnlock()
          appLock.lock()
        }
        UnlockResult.Offline, UnlockResult.Failed, is UnlockResult.Wait -> store.addOfflineUnlock(unlockedAt)
        UnlockResult.DeviceLocked, UnlockResult.Deactivated -> Unit
      }
    }

    suspend fun flushOfflineUnlocks() {
      flushMutex.withLock {
        val pending = store.currentState().device.pendingOfflineUnlocks
        for (chunk in pending.chunked(EVENTS_PER_REQUEST)) {
          if (!send(chunk)) break
          store.removeOfflineUnlocks(chunk)
        }
      }
    }

    /** Whether the events are done with. Ones the server calls invalid would never be accepted. */
    private suspend fun send(occurredAt: List<String>): Boolean =
      try {
        val response = api.unlockEvents(UnlockEventsRequestDto(occurredAt.map(::UnlockEventDto)))
        response.isSuccessful || response.code() == HTTP_UNPROCESSABLE
      } catch (
        @Suppress("SwallowedException") e: IOException,
      ) {
        false
      }

    private suspend fun startSession(call: suspend (Proof) -> DataEnvelopeDto<LoginResponseDto>): UnlockResult {
      val answer =
        proven { proof ->
          val user = call(proof).data

          userDao.insertUser(user.toEntity())
          store.recordSessionConfirmed(
            StoredToken(user.token.accessToken, user.token.expiresAt),
            time.now().toString(),
          )
        }
      return when (answer) {
        is Proven.Accepted -> UnlockResult.Success
        is Proven.Refused -> answer.result
      }
    }

    private suspend fun <T> proven(call: suspend (Proof) -> T): Proven<T> {
      // A rejected signature may only mean that the nonce was not accepted: try a fresh one once.
      val answer = attempt(call) ?: attempt(call)
      if (answer != null) {
        return answer
      }

      standing.deactivate(DeactivationNotice.KEY_MISMATCH)
      return Proven.Refused(UnlockResult.Deactivated)
    }

    /** Null if the server did not accept the signature. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T> attempt(call: suspend (Proof) -> T): Proven<T>? =
      try {
        val fingerprint = checkNotNull(store.currentState().device.fingerprint)
        val nonce = sessionApi.nonce().data.nonce
        val signature = KeyEncoding.base64(keys.sign(nonce.toByteArray()))
        Proven.Accepted(call(Proof(fingerprint, nonce, signature)))
      } catch (e: CancellationException) {
        throw e
      } catch (e: HttpException) {
        refusalOf(e)?.let { Proven.Refused(it) }
      } catch (
        @Suppress("SwallowedException") e: IOException,
      ) {
        Proven.Refused(UnlockResult.Offline)
      } catch (
        @Suppress("SwallowedException") e: Exception,
      ) {
        Proven.Refused(UnlockResult.Failed)
      }

    private suspend fun refusalOf(error: HttpException): UnlockResult? {
      val body = error.apiError(json)

      return when (body?.reason) {
        "invalid_signature" -> null
        "invalid_secret" -> UnlockResult.WrongSecret(body.attemptsLeft, body.retryAfter)
        "retry_later" -> UnlockResult.Wait(body.retryAfter ?: DEFAULT_WAIT_SECONDS)
        "device_locked" -> {
          standing.lockDevice()
          UnlockResult.DeviceLocked
        }
        "device_revoked" -> {
          standing.deactivate(DeactivationNotice.REVOKED)
          UnlockResult.Deactivated
        }
        else -> UnlockResult.Failed
      }
    }

    private companion object {
      const val EVENTS_PER_REQUEST = 50
      const val HTTP_UNPROCESSABLE = 422
      const val DEFAULT_WAIT_SECONDS = 30
    }
  }
