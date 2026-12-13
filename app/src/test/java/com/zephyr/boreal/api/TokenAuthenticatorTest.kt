package com.zephyr.boreal.api

import com.zephyr.boreal.data.repository.SessionFixture
import com.zephyr.boreal.data.repository.sessionAnswer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.wheneverBlocking
import kotlin.concurrent.thread

class TokenAuthenticatorTest {
  private val server = MockWebServer()
  private val fixture = SessionFixture(CoroutineScope(Dispatchers.Unconfined))
  private lateinit var client: OkHttpClient

  @BeforeEach
  fun setUp() {
    runBlocking { fixture.activate(token = "old-token") }
    wheneverBlocking { fixture.sessionApi.refresh(any()) }.doAnswer {
      Thread.sleep(200)
      sessionAnswer("new-token")
    }
    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest) =
          when (request.getHeader("Authorization")) {
            "Bearer new-token" -> MockResponse().setResponseCode(200)
            else -> MockResponse().setResponseCode(401)
          }
      }
    client = OkHttpClient.Builder().authenticator(TokenAuthenticator({ fixture.repository }, fixture.json)).build()
  }

  @AfterEach
  fun tearDown() {
    server.shutdown()
  }

  private fun get(
    path: String = "/api/items",
    token: String = "old-token",
  ): Int {
    val request =
      Request
        .Builder()
        .url(server.url(path))
        .header("Authorization", "Bearer $token")
        .build()
    return client.newCall(request).execute().use { it.code }
  }

  @Test
  fun `an expired token is renewed and the request repeated`() {
    assertEquals(200, get())
  }

  @Test
  fun `requests failing at the same time share one refresh`() {
    val codes = mutableListOf<Int>()
    val threads =
      List(5) {
        thread {
          val code = get()
          synchronized(codes) { codes.add(code) }
        }
      }
    threads.forEach { it.join() }

    assertEquals(List(5) { 200 }, codes)
    verifyBlocking(fixture.sessionApi, times(1)) { refresh(any()) }
  }

  @Test
  fun `the session endpoints are never refreshed for`() {
    assertEquals(401, get(path = "/api/auth/unlock"))

    verifyBlocking(fixture.sessionApi, never()) { refresh(any()) }
  }

  @Test
  fun `a refused secret is not a session problem`() {
    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest) =
          MockResponse().setResponseCode(401).setBody("""{"reason":"invalid_secret"}""")
      }

    assertEquals(401, get(path = "/api/auth/secret"))

    verifyBlocking(fixture.sessionApi, never()) { refresh(any()) }
  }

  @Test
  fun `a request still refused after the refresh is given up`() {
    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(401)
      }

    assertEquals(401, get())
    assertEquals(2, server.requestCount)
  }
}
