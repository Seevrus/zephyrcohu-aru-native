package com.zephyr.boreal.api

import com.zephyr.boreal.data.repository.SessionRepository
import dagger.Lazy
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject

/**
 * Renews an expired session when a request is refused with 401, and repeats the request. The
 * screen that made it only sees its usual loading for a little longer.
 */
class TokenAuthenticator
  @Inject
  constructor(
    // Lazy: the repository's API is built on the client this authenticator belongs to.
    private val session: Lazy<SessionRepository>,
    private val json: Json,
  ) : Authenticator {
    override fun authenticate(
      route: Route?,
      response: Response,
    ): Request? {
      val request = response.request
      val isAlreadyRepeated = response.priorResponse != null
      val isSessionPath = SESSION_PATHS.any { request.url.encodedPath.endsWith(it) }
      if (isAlreadyRepeated || isSessionPath || response.apiError(json)?.reason in PROOF_REFUSALS) {
        return null
      }

      val staleToken = request.header("Authorization")?.removePrefix("Bearer ")
      return runBlocking { session.get().refresh(staleToken) }?.let {
        request.newBuilder().header("Authorization", "Bearer $it").build()
      }
    }

    private companion object {
      /** Calls that make or precede a session. A 401 from them is their own answer. */
      val SESSION_PATHS =
        listOf("auth/unlock", "auth/refresh", "auth/nonce", "devices/activation-requests", "devices/activate")

      /** Refusals of what was sent, which a new token cannot help. */
      val PROOF_REFUSALS = listOf("invalid_secret", "invalid_signature")
    }
  }
