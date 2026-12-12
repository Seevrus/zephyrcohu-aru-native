package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.DeviceAuthApiService
import com.zephyr.boreal.api.dto.request.ActivateDeviceRequestDto
import com.zephyr.boreal.api.dto.request.ActivationRequestDto
import com.zephyr.boreal.api.dto.request.SetSecretRequestDto
import com.zephyr.boreal.api.dto.response.ApiErrorDto
import com.zephyr.boreal.data.local.dao.UserDao
import com.zephyr.boreal.data.mapper.toEntity
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.domain.model.UserRole
import com.zephyr.boreal.security.DeviceKeyManager
import com.zephyr.boreal.security.KeyEncoding
import com.zephyr.boreal.security.LocalVerifier
import com.zephyr.boreal.store.user.StoredToken
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pairs this phone with its user: asks for approval with a fresh key, redeems the code with a
 * signature, and sets the first PIN or pattern. See the design doc, §3.1–§3.2.
 */
@Singleton
class DeviceActivationRepository
  @Inject
  constructor(
    private val api: DeviceAuthApiService,
    private val keys: DeviceKeyManager,
    private val verifier: LocalVerifier,
    private val userDao: UserDao,
    private val sessionStore: UserSessionStore,
    private val deviceInfo: DeviceInfo,
    private val json: Json,
  ) {
    private class StepFailed(
      val kind: ActivationFailure,
    ) : Exception()

    /**
     * Makes a new key pair (a new request replaces the old one) and asks the server for an
     * approval. Returns the fingerprint to read out to the approver.
     */
    suspend fun requestActivation(userCode: String): ActivationResult<String> =
      attempt {
        keys.generateKeyPair()
        val response =
          api
            .requestActivation(
              ActivationRequestDto(
                userCode = userCode,
                publicKey = keys.publicKeyPem(),
                deviceModel = deviceInfo.model,
                appVersion = deviceInfo.appVersion,
              ),
            ).data

        if (response.fingerprint != keys.fingerprint()) throw StepFailed(ActivationFailure.FINGERPRINT_MISMATCH)

        sessionStore.recordActivationRequest(response.requestId, response.fingerprint, userCode)
        response.fingerprint
      }

    /** Redeems the approver's code. The signature over `requestId:code` proves this phone made the request. */
    suspend fun activate(code: String): ActivationResult<Unit> =
      attempt {
        val requestId =
          sessionStore.currentState().device.requestId ?: throw StepFailed(ActivationFailure.REQUEST_DEAD)
        val signature = KeyEncoding.base64(keys.sign("$requestId:$code".toByteArray()))

        val user = api.activate(ActivateDeviceRequestDto(requestId, code, signature)).data

        userDao.insertUser(user.toEntity())
        sessionStore.recordActivated(
          token =
            StoredToken(
              token = user.token.accessToken,
              isPasswordExpired = user.token.abilities.contains(UserRole.PASSWORD_EXPIRED),
              expiresAt = user.token.expiresAt,
            ),
          confirmedAt = Instant.now().toString(),
        )
      }

    /** Sets the first PIN or pattern on the server, then keeps what the phone needs to check it offline. */
    suspend fun setSecret(
      kind: SecretKind,
      secret: String,
    ): ActivationResult<Unit> =
      attempt {
        val nonce = api.nonce().data.nonce
        val nonceSignature = KeyEncoding.base64(keys.sign(nonce.toByteArray()))

        api.setSecret(SetSecretRequestDto(nonce, nonceSignature, kind.wireName, secret))

        val local = verifier.create(secret)
        sessionStore.recordSecret(kind, local.value, local.salt)
      }

    /** Forgets this activation, keys included. */
    suspend fun startOver() {
      keys.deleteKeys()
      sessionStore.deactivate()
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T> attempt(step: suspend () -> T): ActivationResult<T> =
      try {
        ActivationResult.Success(step())
      } catch (e: CancellationException) {
        throw e
      } catch (e: StepFailed) {
        ActivationResult.Failure(e.kind)
      } catch (e: HttpException) {
        failureOf(e)
      } catch (
        @Suppress("SwallowedException") e: IOException,
      ) {
        ActivationResult.Failure(ActivationFailure.OFFLINE)
      } catch (
        @Suppress("SwallowedException") e: Exception,
      ) {
        ActivationResult.Failure(ActivationFailure.UNKNOWN)
      }

    private fun failureOf(error: HttpException): ActivationResult.Failure {
      val body =
        runCatching {
          error
            .response()
            ?.errorBody()
            ?.string()
            ?.let { json.decodeFromString<ApiErrorDto>(it) }
        }.getOrNull()

      val kind =
        when (error.code()) {
          HTTP_UNPROCESSABLE ->
            if (body?.reason == REASON_INVALID_CODE) ActivationFailure.INVALID_CODE else ActivationFailure.INVALID_INPUT
          HTTP_TOO_MANY_REQUESTS -> ActivationFailure.THROTTLED
          HTTP_CONFLICT ->
            when (body?.reason) {
              REASON_NOT_APPROVED -> ActivationFailure.NOT_APPROVED
              REASON_SECRET_ALREADY_SET -> ActivationFailure.SECRET_ALREADY_SET
              else -> ActivationFailure.UNKNOWN
            }
          HTTP_GONE ->
            if (body?.reason ==
              REASON_ATTEMPTS_EXHAUSTED
            ) {
              ActivationFailure.ATTEMPTS_EXHAUSTED
            } else {
              ActivationFailure.REQUEST_DEAD
            }
          HTTP_NOT_FOUND -> ActivationFailure.REQUEST_DEAD
          else -> ActivationFailure.UNKNOWN
        }

      return ActivationResult.Failure(kind, attemptsLeft = body?.attemptsLeft)
    }

    private companion object {
      const val HTTP_NOT_FOUND = 404
      const val HTTP_CONFLICT = 409
      const val HTTP_GONE = 410
      const val HTTP_UNPROCESSABLE = 422
      const val HTTP_TOO_MANY_REQUESTS = 429
      const val REASON_INVALID_CODE = "invalid_code"
      const val REASON_NOT_APPROVED = "not_approved"
      const val REASON_SECRET_ALREADY_SET = "secret_already_set"
      const val REASON_ATTEMPTS_EXHAUSTED = "attempts_exhausted"
    }
  }
