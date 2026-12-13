package com.zephyr.boreal.api

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AuthApiServiceTest : BaseApiTest() {
  private lateinit var service: AuthApiService

  @BeforeEach
  override fun setUp() {
    super.setUp()
    service = createService()
  }

  @Test
  fun `checkToken should send GET request and parse response`() =
    runTest {
      val mockResponseBody =
        """
        {
          "id": 1,
          "userName": "testuser",
          "state": "I",
          "name": "Test User",
          "isDev": false,
          "roles": ["AM"],
          "lastActive": "2026-04-03T10:00:00Z",
          "createdAt": "2026-04-03T09:00:00Z",
          "updatedAt": "2026-04-03T09:00:00Z",
          "company": {
            "id": 3,
            "code": "C3",
            "name": "Company 3",
            "country": "HU",
            "postalCode": "1000",
            "city": "Budapest",
            "address": "Test Street 1",
            "felir": "AA0000000",
            "vatNumber": "12345678-2-41",
            "iban": "HU1234567890",
            "bankAccount": "12345678-12345678-12345678"
          },
          "token": {
            "tokenType": "Bearer",
            "accessToken": "mocked_token",
            "abilities": ["AM"]
          }
        }
        """.trimIndent()
      enqueueResponse(body = mockResponseBody)

      val response = service.checkToken()

      val recordedRequest = mockWebServer.takeRequest()
      assertEquals("GET", recordedRequest.method)
      assertEquals("/users/check-token", recordedRequest.path)

      assertEquals(3, response.company.id)
      assertEquals("mocked_token", response.token.accessToken)
    }
}
