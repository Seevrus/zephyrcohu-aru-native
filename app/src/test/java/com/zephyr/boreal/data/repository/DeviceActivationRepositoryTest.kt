package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.DeviceAuthApiService
import com.zephyr.boreal.api.dto.response.ActivationRequestedDto
import com.zephyr.boreal.api.dto.response.DataEnvelopeDto
import com.zephyr.boreal.api.dto.response.LoginResponseDto
import com.zephyr.boreal.api.dto.response.NonceDto
import com.zephyr.boreal.api.dto.response.PartialCompanyDto
import com.zephyr.boreal.api.dto.response.SecretSetDto
import com.zephyr.boreal.api.dto.response.TokenDto
import com.zephyr.boreal.data.local.dao.UserDao
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.domain.model.UserRole
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.security.AppLock
import com.zephyr.boreal.security.FakeDeviceKeyManager
import com.zephyr.boreal.security.FakeTimeSource
import com.zephyr.boreal.security.KeyEncoding
import com.zephyr.boreal.security.LocalVerifier
import com.zephyr.boreal.store.user.DeviceRecord
import com.zephyr.boreal.store.user.StoredToken
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.security.Signature
import java.util.Base64

class DeviceActivationRepositoryTest {
  private val api: DeviceAuthApiService = mock()
  private val userDao: UserDao = mock()
  private val store: UserSessionStore = mock()
  private val keys = FakeDeviceKeyManager()
  private val appLock = AppLock(FakeTimeSource())
  private lateinit var repository: DeviceActivationRepository

  private val deviceInfo = DeviceInfo(model = "Pixel 9", appVersion = "0.51.0")

  @BeforeEach
  fun setUp() {
    repository =
      DeviceActivationRepository(
        api = api,
        keys = keys,
        verifier = LocalVerifier(keys),
        userDao = userDao,
        sessionStore = store,
        deviceInfo = deviceInfo,
        json = Json { ignoreUnknownKeys = true },
        standing = DeviceStanding(store, keys, userDao, mock(), appLock),
        appLock = appLock,
      )
  }

  private fun httpError(
    code: Int,
    body: String = "",
  ) = HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))

  private fun activationResponse() =
    DataEnvelopeDto(
      LoginResponseDto(
        id = 1,
        userName = "abc",
        state = UserState.IDLE,
        name = "Teszt Elek",
        isDev = false,
        roles = listOf(UserRole.APP),
        lastActive = "2026-12-12 20:13:29",
        createdAt = "2026-12-12T19:13:29.000000Z",
        updatedAt = "2026-12-12T19:13:29.000000Z",
        company = PartialCompanyDto(1, "Company"),
        token =
          TokenDto(
            tokenType = "Bearer",
            accessToken = "1|secret",
            abilities = listOf(UserRole.APP),
            expiresAt = "2026-12-13T19:13:29.000000Z",
          ),
      ),
    )

  private fun verifies(
    signature: String,
    data: String,
  ): Boolean =
    Signature
      .getInstance("SHA256withECDSA")
      .apply {
        initVerify(keys.publicKey)
        update(data.toByteArray())
      }.verify(Base64.getDecoder().decode(signature))

  // requestActivation

  @Test
  fun `requesting makes a key, sends it with the device and remembers the request`() =
    runTest {
      whenever(api.requestActivation(any())).thenAnswer {
        DataEnvelopeDto(ActivationRequestedDto(7, keys.fingerprint()))
      }

      val result = repository.requestActivation("abc@002")

      assertEquals(ActivationResult.Success(keys.fingerprint()), result)
      val request = argumentCaptor<com.zephyr.boreal.api.dto.request.ActivationRequestDto>()
      verify(api).requestActivation(request.capture())
      assertEquals("abc@002", request.firstValue.userCode)
      assertEquals(keys.publicKeyPem(), request.firstValue.publicKey)
      assertEquals("Pixel 9", request.firstValue.deviceModel)
      assertEquals("0.51.0", request.firstValue.appVersion)
      verify(store).recordActivationRequest(7, keys.fingerprint(), "abc@002")
    }

  @Test
  fun `a request whose fingerprint the server computes differently is not remembered`() =
    runTest {
      whenever(api.requestActivation(any())).thenReturn(
        DataEnvelopeDto(ActivationRequestedDto(7, "0000-0000-0000-0000")),
      )

      val result = repository.requestActivation("abc@002")

      assertEquals(ActivationResult.Failure(ActivationFailure.FINGERPRINT_MISMATCH), result)
      verify(store, never()).recordActivationRequest(any(), any(), any())
    }

  @Test
  fun `requesting maps the server's refusals`() =
    runTest {
      val cases =
        listOf(
          httpError(422, """{"message":"The given data was invalid."}""") to ActivationFailure.INVALID_INPUT,
          httpError(429) to ActivationFailure.THROTTLED,
          httpError(500) to ActivationFailure.UNKNOWN,
        )

      cases.forEach { (error, expected) ->
        whenever(api.requestActivation(any())).thenThrow(error)

        assertEquals(ActivationResult.Failure(expected), repository.requestActivation("abc@002"), "for ${error.code()}")
      }
      verify(store, never()).recordActivationRequest(any(), any(), any())
    }

  @Test
  fun `requesting without a connection says offline`() =
    runTest {
      whenever(api.requestActivation(any())).thenAnswer { throw IOException("no route") }

      assertEquals(ActivationResult.Failure(ActivationFailure.OFFLINE), repository.requestActivation("abc@002"))
    }

  // activate

  @Test
  fun `activating signs the request id and code with the phone's key and stores the session`() =
    runTest {
      keys.generateKeyPair()
      whenever(store.currentState()).thenReturn(
        com.zephyr.boreal.store.user
          .UserState(device = DeviceRecord(requestId = 7)),
      )
      whenever(api.activate(any())).thenReturn(activationResponse())

      val result = repository.activate("12345678")

      assertEquals(ActivationResult.Success(Unit), result)
      val request = argumentCaptor<com.zephyr.boreal.api.dto.request.ActivateDeviceRequestDto>()
      verify(api).activate(request.capture())
      assertEquals(7, request.firstValue.requestId)
      assertEquals("12345678", request.firstValue.code)
      assertTrue(verifies(request.firstValue.signature, "7:12345678"))
      verify(userDao).insertUser(any())
      val token = argumentCaptor<StoredToken>()
      verify(store).recordActivated(token.capture(), any())
      assertEquals(StoredToken("1|secret", "2026-12-13T19:13:29.000000Z"), token.firstValue)
    }

  @Test
  fun `activating without a request is a dead request`() =
    runTest {
      whenever(store.currentState()).thenReturn(
        com.zephyr.boreal.store.user
          .UserState(),
      )

      assertEquals(ActivationResult.Failure(ActivationFailure.REQUEST_DEAD), repository.activate("12345678"))
      verify(api, never()).activate(any())
    }

  private suspend fun activateWith(error: Throwable): ActivationResult<Unit> {
    keys.generateKeyPair()
    whenever(store.currentState()).thenReturn(
      com.zephyr.boreal.store.user
        .UserState(device = DeviceRecord(requestId = 7)),
    )
    whenever(api.activate(any())).thenAnswer { throw error }
    return repository.activate("12345678")
  }

  @Test
  fun `a wrong code says how many attempts are left`() =
    runTest {
      val error = httpError(422, """{"message":"x","reason":"invalid_code","attemptsLeft":3}""")

      assertEquals(ActivationResult.Failure(ActivationFailure.INVALID_CODE, attemptsLeft = 3), activateWith(error))
    }

  @Test
  fun `the fifth wrong code ends the request`() =
    runTest {
      val error = httpError(410, """{"message":"x","reason":"attempts_exhausted"}""")

      assertEquals(ActivationResult.Failure(ActivationFailure.ATTEMPTS_EXHAUSTED), activateWith(error))
    }

  @Test
  fun `a request that is expired, denied, replaced, used or unknown is dead`() =
    runTest {
      listOf("expired", "denied", "superseded", "used").forEach { reason ->
        val error = httpError(410, """{"message":"x","reason":"$reason"}""")

        assertEquals(ActivationResult.Failure(ActivationFailure.REQUEST_DEAD), activateWith(error), reason)
      }
      assertEquals(ActivationResult.Failure(ActivationFailure.REQUEST_DEAD), activateWith(httpError(404)))
    }

  @Test
  fun `a request nobody approved yet is not approved`() =
    runTest {
      val error = httpError(409, """{"message":"x","reason":"not_approved"}""")

      assertEquals(ActivationResult.Failure(ActivationFailure.NOT_APPROVED), activateWith(error))
    }

  @Test
  fun `a refused signature is a technical error, not the user's`() =
    runTest {
      assertEquals(ActivationResult.Failure(ActivationFailure.UNKNOWN), activateWith(httpError(401)))
    }

  @Test
  fun `activating without a connection says offline`() =
    runTest {
      assertEquals(ActivationResult.Failure(ActivationFailure.OFFLINE), activateWith(IOException("no route")))
    }

  // setSecret

  @Test
  fun `setting the secret signs a fresh nonce, sends the secret and keeps its local verifier`() =
    runTest {
      keys.generateKeyPair()
      whenever(api.nonce()).thenReturn(DataEnvelopeDto(NonceDto("nonce-1", 60)))
      whenever(api.setSecret(any())).thenReturn(DataEnvelopeDto(SecretSetDto("pin")))

      val result = repository.setSecret(SecretKind.PIN, "246810")

      assertEquals(ActivationResult.Success(Unit), result)
      val request = argumentCaptor<com.zephyr.boreal.api.dto.request.SetSecretRequestDto>()
      verify(api).setSecret(request.capture())
      assertEquals("nonce-1", request.firstValue.nonce)
      assertEquals("pin", request.firstValue.kind)
      assertEquals("246810", request.firstValue.secret)
      assertTrue(verifies(request.firstValue.nonceSignature, "nonce-1"))

      val verifier = argumentCaptor<String>()
      val salt = argumentCaptor<String>()
      verify(store).recordSecret(eq(SecretKind.PIN), verifier.capture(), salt.capture())
      val expected = keys.hmac(Base64.getDecoder().decode(salt.firstValue) + "246810".toByteArray())
      assertEquals(KeyEncoding.base64(expected), verifier.firstValue)
    }

  @Test
  fun `a secret the server already has means starting over`() =
    runTest {
      keys.generateKeyPair()
      whenever(api.nonce()).thenReturn(DataEnvelopeDto(NonceDto("nonce-1", 60)))
      whenever(api.setSecret(any())).thenAnswer {
        throw httpError(409, """{"message":"x","reason":"secret_already_set"}""")
      }

      assertEquals(
        ActivationResult.Failure(ActivationFailure.SECRET_ALREADY_SET),
        repository.setSecret(SecretKind.PIN, "246810"),
      )
      verify(store, never()).recordSecret(any(), any(), any())
    }

  @Test
  fun `setting the secret without a connection keeps nothing`() =
    runTest {
      keys.generateKeyPair()
      whenever(api.nonce()).thenAnswer { throw IOException("no route") }

      assertEquals(
        ActivationResult.Failure(ActivationFailure.OFFLINE),
        repository.setSecret(SecretKind.PATTERN, "14789"),
      )
      verify(store, never()).recordSecret(any(), any(), any())
    }

  // startOver

  @Test
  fun `starting over deletes the keys and forgets the activation`() =
    runTest {
      keys.generateKeyPair()

      repository.startOver()

      assertEquals(1, keys.deleted)
      verify(store).deactivate()
    }

  @Test
  fun `setting the secret leaves the app open`() =
    runTest {
      keys.generateKeyPair()
      whenever(api.nonce()).thenReturn(DataEnvelopeDto(NonceDto("nonce-1", 60)))
      whenever(api.setSecret(any())).thenReturn(DataEnvelopeDto(SecretSetDto("pin")))

      repository.setSecret(SecretKind.PIN, "246810", "111111")

      assertEquals(false, appLock.isLocked.value)
    }

  @Test
  fun `refusals of a secret change are told apart`() =
    runTest {
      keys.generateKeyPair()
      whenever(api.nonce()).thenReturn(DataEnvelopeDto(NonceDto("nonce-1", 60)))
      val refusals =
        listOf(
          refusal(401, "invalid_secret", ""","attemptsLeft":17""") to
            ActivationResult.Failure(ActivationFailure.WRONG_OLD_SECRET, attemptsLeft = 17),
          refusal(429, "retry_later", ""","retryAfter":45""") to
            ActivationResult.Failure(ActivationFailure.RETRY_LATER, retryAfterSeconds = 45),
          refusal(423, "device_locked") to ActivationResult.Failure(ActivationFailure.DEVICE_LOCKED),
        )

      refusals.forEach { (error, expected) ->
        org.mockito.kotlin
          .doAnswer { throw error }
          .whenever(api)
          .setSecret(any())

        assertEquals(expected, repository.setSecret(SecretKind.PIN, "246810", "111111"))
      }
    }
}
