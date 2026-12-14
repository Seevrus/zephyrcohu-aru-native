package com.zephyr.boreal.api

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RedactingLoggingTest {
  private val server = MockWebServer()
  private val logged = StringBuilder()
  private val client =
    OkHttpClient
      .Builder()
      .addInterceptor(redactingLoggingInterceptor { logged.appendLine(it) })
      .build()

  @AfterEach
  fun tearDown() {
    server.shutdown()
  }

  private fun exchange(
    requestBody: String,
    responseBody: String = "{}",
  ) {
    server.enqueue(MockResponse().setBody(responseBody).setHeader("Content-Type", "application/json"))
    val request =
      Request
        .Builder()
        .url(server.url("/api/auth/secret"))
        .header("Authorization", "Bearer 12|very-secret-token")
        .header("X-Step-Up", "one-time-header")
        .post(requestBody.toRequestBody("application/json".toMediaType()))
        .build()
    client.newCall(request).execute().use { it.body?.string() }
  }

  @Test
  fun `the PIN or pattern is masked, the rest of the request is not`() {
    val body = """{"kind":"pin","secret":"246810","oldSecret":"135791"}"""

    exchange(body)

    assertFalse("246810" in logged)
    assertFalse("135791" in logged)
    assertTrue("""{"kind":"pin","secret":"***","oldSecret":"***"}""" in logged)
    assertTrue("/api/auth/secret" in logged)
    assertEquals(body, server.takeRequest().body.readUtf8())
  }

  @Test
  fun `session tokens and step-up grants are masked`() {
    exchange("{}", """{"data":{"token":{"accessToken":"34|fresh-token"},"grant":"one-time-grant"}}""")

    assertFalse("very-secret-token" in logged)
    assertFalse("fresh-token" in logged)
    assertFalse("one-time-grant" in logged)
    assertFalse("one-time-header" in logged)
  }

  @Test
  fun `an activation code is masked, a company code is not`() {
    exchange("""{"requestId":7,"code":"12345678"}""", """{"company":{"code":"002"}}""")

    assertFalse("12345678" in logged)
    assertTrue(""""code":"002"""" in logged)
  }
}
