package com.zephyr.boreal.api

import com.zephyr.boreal.data.repository.DeviceStanding
import com.zephyr.boreal.store.core.ApplicationScope
import com.zephyr.boreal.store.user.DeactivationNotice
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.Response
import java.net.HttpURLConnection
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthInterceptor
  @Inject
  constructor(
    private val userSessionStore: UserSessionStore,
    private val standing: DeviceStanding,
    private val json: Json,
    @param:ApplicationScope private val scope: CoroutineScope,
  ) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
      val userState = userSessionStore.userState.value
      val originalRequest = chain.request()

      val requestBuilder =
        originalRequest
          .newBuilder()
          .header("Content-Type", "application/json")
          .header("Accept", "application/json")

      userState.storedToken?.token?.let {
        requestBuilder.addHeader("Authorization", "Bearer $it")
      }

      val response = chain.proceed(requestBuilder.build())
      reportStanding(response)

      return response
    }

    /** Any call may be told that the phone was locked or revoked. An expired token is not that. */
    private fun reportStanding(response: Response) {
      if (response.code != HttpURLConnection.HTTP_FORBIDDEN && response.code != HTTP_LOCKED) return

      when (response.apiError(json)?.reason) {
        "device_locked" -> scope.launch { standing.lockDevice() }
        "device_revoked" -> scope.launch { standing.deactivate(DeactivationNotice.REVOKED) }
      }
    }

    private companion object {
      const val HTTP_LOCKED = 423
    }
  }
