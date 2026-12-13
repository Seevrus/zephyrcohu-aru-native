package com.zephyr.boreal.api

import com.zephyr.boreal.data.repository.DeviceStanding
import com.zephyr.boreal.store.user.DeactivationNotice
import com.zephyr.boreal.store.user.StoredToken
import com.zephyr.boreal.store.user.UserSessionStore
import com.zephyr.boreal.store.user.UserState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class AuthInterceptorTest {
  private lateinit var mockWebServer: MockWebServer
  private lateinit var interceptor: AuthInterceptor
  private val userSessionStore: UserSessionStore = mock()
  private val standing: DeviceStanding = mock()
  private val testDispatcher = StandardTestDispatcher()
  private val testScope = TestScope(testDispatcher)

  @BeforeEach
  fun setUp() {
    mockWebServer = MockWebServer()
    interceptor = AuthInterceptor(userSessionStore, standing, Json { ignoreUnknownKeys = true }, testScope)
  }

  @AfterEach
  fun tearDown() {
    mockWebServer.shutdown()
  }

  @Test
  fun `intercept should add the Authorization header and no device id`() =
    runTest {
      val userState =
        UserState(
          storedToken = StoredToken("token-abc", ""),
        )
      whenever(userSessionStore.userState).thenReturn(MutableStateFlow(userState))

      mockWebServer.enqueue(MockResponse().setResponseCode(200))

      val client =
        OkHttpClient
          .Builder()
          .addInterceptor(interceptor)
          .build()

      val request = Request.Builder().url(mockWebServer.url("/")).build()
      client.newCall(request).execute()

      val recordedRequest = mockWebServer.takeRequest()
      assertEquals("Bearer token-abc", recordedRequest.getHeader("Authorization"))
      assertNull(recordedRequest.getHeader("X-Device-Id"))
      assertEquals("application/json", recordedRequest.getHeader("Content-Type"))
      assertEquals("application/json", recordedRequest.getHeader("Accept"))
    }

  private fun answeredWith(
    code: Int,
    body: String,
  ): Int {
    whenever(userSessionStore.userState).thenReturn(MutableStateFlow(UserState(StoredToken("token", null))))
    mockWebServer.enqueue(MockResponse().setResponseCode(code).setBody(body))
    val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
    val response = client.newCall(Request.Builder().url(mockWebServer.url("/")).build()).execute()
    testDispatcher.scheduler.advanceUntilIdle()
    assertEquals(body, response.body?.string())
    return response.code
  }

  @Test
  fun `an expired token does not end anything`() =
    runTest {
      answeredWith(401, "")

      verifyNoInteractions(standing)
    }

  @Test
  fun `any call can report that the phone was locked`() =
    runTest {
      answeredWith(423, """{"reason":"device_locked"}""")

      verifyBlocking(standing) { lockDevice() }
    }

  @Test
  fun `any call can report that the phone was revoked`() =
    runTest {
      answeredWith(403, """{"reason":"device_revoked"}""")

      verifyBlocking(standing) { deactivate(DeactivationNotice.REVOKED) }
    }

  @Test
  fun `another refusal with 403 is left to the caller`() =
    runTest {
      answeredWith(403, """{"reason":"step_up_required"}""")

      verifyNoInteractions(standing)
    }
}
