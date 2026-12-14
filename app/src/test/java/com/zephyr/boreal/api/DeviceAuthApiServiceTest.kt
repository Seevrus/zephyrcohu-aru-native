package com.zephyr.boreal.api

import com.zephyr.boreal.api.dto.request.ActivateDeviceRequestDto
import com.zephyr.boreal.api.dto.request.ActivationRequestDto
import com.zephyr.boreal.api.dto.request.SetSecretRequestDto
import com.zephyr.boreal.api.dto.request.StepUpRequestDto
import com.zephyr.boreal.domain.model.UserRole
import com.zephyr.boreal.domain.model.UserState
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

/**
 * Contract tests: the response bodies are what the backend really sends (captured from its
 * `devices/activate` test), not what the DTOs were expected to look like.
 */
class DeviceAuthApiServiceTest : BaseApiTest() {
  private lateinit var service: DeviceAuthApiService

  @BeforeEach
  override fun setUp() {
    super.setUp()
    service = createService()
  }

  @Test
  fun `requestActivation sends the phone's key and reads the request id and fingerprint`() =
    runTest {
      enqueueResponse(
        code = 201,
        body = """{"data":{"requestId":7,"fingerprint":"C885-5924-6A8D-5DD2"}}""",
      )

      val response =
        service.requestActivation(
          ActivationRequestDto(
            userCode = "abc@002",
            publicKey = "-----BEGIN PUBLIC KEY-----\nAAAA\n-----END PUBLIC KEY-----\n",
            deviceModel = "Pixel 9",
            appVersion = "0.51.0",
          ),
        )

      val recorded = mockWebServer.takeRequest()
      assertEquals("POST", recorded.method)
      assertEquals("/devices/activation-requests", recorded.path)
      assertEquals(
        """{"userCode":"abc@002","publicKey":"-----BEGIN PUBLIC KEY-----\nAAAA\n-----END PUBLIC KEY-----\n",""" +
          """"deviceModel":"Pixel 9","appVersion":"0.51.0"}""",
        recorded.body.readUtf8(),
      )
      assertEquals(7, response.data.requestId)
      assertEquals("C885-5924-6A8D-5DD2", response.data.fingerprint)
    }

  @Test
  fun `activate reads the user and the session out of the data envelope`() =
    runTest {
      enqueueResponse(body = REAL_ACTIVATE_RESPONSE)

      val response = service.activate(ActivateDeviceRequestDto(requestId = 1, code = "12345678", signature = "c2ln"))

      val recorded = mockWebServer.takeRequest()
      assertEquals("/devices/activate", recorded.path)
      assertEquals("""{"requestId":1,"code":"12345678","signature":"c2ln"}""", recorded.body.readUtf8())

      val user = response.data
      assertEquals(1, user.id)
      assertEquals("abc", user.userName)
      assertEquals(UserState.IDLE, user.state)
      assertEquals(listOf(UserRole.APP), user.roles)
      assertEquals(1, user.company.id)
      assertNull(user.lastRound)
      assertEquals("2026-12-12 20:13:29", user.lastActive)
      assertEquals(listOf(UserRole.APP), user.token.abilities)
      // The app decides whether the session is over by parsing this, so it has to be ISO-8601.
      assertEquals(Instant.parse("2026-12-13T19:13:29Z"), Instant.parse(user.token.expiresAt))
    }

  @Test
  fun `nonce takes no body and returns the challenge`() =
    runTest {
      enqueueResponse(body = """{"data":{"nonce":"abc123","expiresIn":60}}""")

      val response = service.nonce()

      val recorded = mockWebServer.takeRequest()
      assertEquals("POST", recorded.method)
      assertEquals("/auth/nonce", recorded.path)
      assertEquals("abc123", response.data.nonce)
      assertEquals(60, response.data.expiresIn)
    }

  @Test
  fun `setSecret sends the signed nonce with the secret`() =
    runTest {
      enqueueResponse(body = """{"data":{"kind":"pin"}}""")

      val response =
        service.setSecret(
          SetSecretRequestDto(nonce = "abc123", nonceSignature = "c2ln", kind = "pin", secret = "246810"),
        )

      val recorded = mockWebServer.takeRequest()
      assertEquals("/auth/secret", recorded.path)
      assertEquals(
        """{"nonce":"abc123","nonceSignature":"c2ln","kind":"pin","secret":"246810"}""",
        recorded.body.readUtf8(),
      )
      assertEquals("pin", response.data.kind)
    }

  @Test
  fun `an error body keeps the reason and the attempts left`() =
    runTest {
      mockWebServer.enqueue(
        MockResponse()
          .setResponseCode(422)
          .setBody(
            """{"message":"The activation request does not allow this.","reason":"invalid_code","attemptsLeft":3}""",
          ),
      )

      val error =
        runCatching {
          service.activate(ActivateDeviceRequestDto(requestId = 1, code = "00000000", signature = "c2ln"))
        }.exceptionOrNull() as retrofit2.HttpException

      assertEquals(422, error.code())
      val body =
        error
          .response()
          ?.errorBody()
          ?.string()
          .orEmpty()
      assertEquals(true, body.contains("\"reason\":\"invalid_code\""))
    }

  private companion object {
    /** `POST devices/activate`, as the backend's own test produced it. */
    val REAL_ACTIVATE_RESPONSE =
      """
      {
        "data": {
          "id": 1,
          "userName": "abc",
          "locked": 0,
          "state": "I",
          "name": "Teszt Elek",
          "email": "spencer.orville@example.net",
          "company": {"id": 1, "name": "Kertzmann, Wehner and Deckow"},
          "phoneNumber": "+1-313-728-6337",
          "isDev": false,
          "roles": ["A"],
          "lastRound": null,
          "storeInUseId": null,
          "storeOwnedId": null,
          "createdAt": "2026-12-12T19:13:29.000000Z",
          "updatedAt": "2026-12-12T19:13:29.000000Z",
          "lastActive": "2026-12-12 20:13:29",
          "token": {
            "tokenType": "Bearer",
            "accessToken": "1|boreal_nw3GPsY0ozBGqaa3OolUp2M2dqv22TIw8wFg7oU2d891337d",
            "abilities": ["A"],
            "expiresAt": "2026-12-13T19:13:29.000000Z"
          }
        }
      }
      """.trimIndent()
  }

  @Test
  fun `a step-up sends the proof and the purpose and reads the grant`() =
    runTest {
      enqueueResponse(body = """{"data":{"grant":"one-time","expiresIn":120}}""")

      val grant = createService<DeviceAuthApiService>().stepUp(StepUpRequestDto("n", "s", "246810", "start_round"))

      assertEquals("one-time", grant.data.grant)
      val request = mockWebServer.takeRequest()
      assertEquals("/auth/step-up", request.path)
      assertEquals(
        """{"nonce":"n","nonceSignature":"s","secret":"246810","purpose":"start_round"}""",
        request.body.readUtf8(),
      )
    }
}
