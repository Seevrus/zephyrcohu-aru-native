package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.DeviceAuthApiService
import com.zephyr.boreal.api.dto.response.DataEnvelopeDto
import com.zephyr.boreal.api.dto.response.NonceDto
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.local.dao.UserDao
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.security.AppLock
import com.zephyr.boreal.security.FakeDeviceKeyManager
import com.zephyr.boreal.security.FakeTimeSource
import com.zephyr.boreal.security.LocalVerifier
import com.zephyr.boreal.store.user.InMemoryDataStore
import com.zephyr.boreal.store.user.StoredToken
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.Json
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.mockito.kotlin.wheneverBlocking
import retrofit2.Response

/** The session layer with its real store, keys and lock; only the server and Room are mocked. */
class SessionFixture(
  scope: CoroutineScope,
) {
  val sessionApi: DeviceAuthApiService = mock()
  val api: DeviceAuthApiService = mock()
  val userDao: UserDao = mock()
  val cacheMetadataDao: CacheMetadataDao = mock()
  val keys = FakeDeviceKeyManager()
  val verifier = LocalVerifier(keys)
  val json = Json { ignoreUnknownKeys = true }
  val time = FakeTimeSource()
  val appLock = AppLock(time)
  val store = UserSessionStore(InMemoryDataStore(), scope)
  val standing = DeviceStanding(store, keys, userDao, cacheMetadataDao, appLock)
  val repository =
    SessionRepository(
      sessionApi = sessionApi,
      api = api,
      keys = keys,
      userDao = userDao,
      store = store,
      standing = standing,
      appLock = appLock,
      deviceInfo = DeviceInfo(model = "Pixel 9", appVersion = "0.52.0"),
      time = time,
      json = json,
    )

  init {
    whenever(userDao.getUser()).thenReturn(flowOf(null))
    wheneverBlocking { sessionApi.nonce() }.thenReturn(DataEnvelopeDto(NonceDto("nonce-1", 60)))
    wheneverBlocking { api.unlockEvents(org.mockito.kotlin.any()) }.thenReturn(Response.success(Unit))
  }

  /** An activated phone with a PIN, whose session the server confirmed just now. */
  suspend fun activate(
    secret: String = "246810",
    token: String = "old-token",
  ) {
    keys.generateKeyPair()
    store.recordActivationRequest(7, keys.fingerprint(), "abc@002")
    store.recordActivated(StoredToken(token, "2026-12-14T08:00:00Z"), time.now().toString())
    val local = verifier.create(secret)
    store.recordSecret(SecretKind.PIN, local.value, local.salt)
  }
}
