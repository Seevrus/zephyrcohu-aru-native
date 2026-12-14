package com.zephyr.boreal.data.repository

import com.zephyr.boreal.data.local.CacheMetadataEntity
import com.zephyr.boreal.data.local.converters.CacheDecodeGuard
import com.zephyr.boreal.data.local.converters.CacheStamp
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.user.StoredToken
import com.zephyr.boreal.store.user.UserSessionStore
import com.zephyr.boreal.store.user.UserState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class BaseRepositoryTest {
  private val connectivityObserver: ConnectivityObserver = mock()
  private val userSessionStore: UserSessionStore = mock()
  private val cacheMetadataDao: CacheMetadataDao = mock()

  private lateinit var repository: TestRepository

  private class TestRepository(
    connectivityObserver: ConnectivityObserver,
    userSessionStore: UserSessionStore,
    cacheMetadataDao: CacheMetadataDao,
  ) : BaseRepository(connectivityObserver, userSessionStore, cacheMetadataDao) {
    fun <ResultType, RequestType> testNetworkBoundResource(
      query: () -> kotlinx.coroutines.flow.Flow<ResultType>,
      fetch: suspend () -> RequestType,
      saveFetchResult: suspend (RequestType) -> Unit,
      shouldFetch: (ResultType?) -> Boolean = { true },
      queryKey: String? = null,
      degradeGroup: String? = queryKey,
      cacheTimeoutMillis: Long = DEFAULT_CACHE_TIMEOUT_MS,
    ) = networkBoundResource(
      query,
      fetch,
      saveFetchResult,
      shouldFetch,
      queryKey,
      cacheTimeoutMillis = cacheTimeoutMillis,
      degradeGroup = degradeGroup,
    )
  }

  @BeforeEach
  fun setUp() {
    val userStateFlow =
      MutableStateFlow(
        UserState(
          storedToken = StoredToken("token", "2099-01-01T00:00:00Z"),
        ),
      )
    whenever(userSessionStore.userState).thenReturn(userStateFlow)

    val connectivityFlow = MutableStateFlow(true)
    whenever(connectivityObserver.isInternetReachable).thenReturn(connectivityFlow)

    repository = TestRepository(connectivityObserver, userSessionStore, cacheMetadataDao)
    InFlightFetches.forgetAll()
  }

  @AfterEach
  fun tearDown() {
    // Guards against a mark leaking into another test sharing this JVM if a future assertion
    // change stops consuming it.
    CacheDecodeGuard.consumeDegraded("test_group")
  }

  @Test
  fun `should fetch from network when stale and save to DB`() =
    runTest {
      val queryData = "LocalData"
      val networkData = "NetworkData"
      var savedData: String? = null

      whenever(cacheMetadataDao.getCacheMetadata("test_key")).thenReturn(null)

      val flow =
        repository.testNetworkBoundResource(
          query = { flowOf(queryData) },
          fetch = { networkData },
          saveFetchResult = { savedData = it },
          queryKey = "test_key",
        )

      val results = flow.toList()

      // 1. Loading(LocalData)
      // 2. Success(LocalData) -> actually it emits from query() after saving.
      // Since query() is flowOf(queryData), it doesn't change when savedData changes in this test.
      // In a real DB, query() would emit the NEW data.

      assertTrue(results[0] is ApiResource.Loading)
      assertEquals(queryData, results[0].getOrNull())
      assertEquals(networkData, savedData)
      verify(cacheMetadataDao).insertCacheMetadata(any())
    }

  @Test
  fun `should NOT fetch from network when NOT stale`() =
    runTest {
      val queryData = "LocalData"
      val currentTime = System.currentTimeMillis()

      whenever(cacheMetadataDao.getCacheMetadata("test_key"))
        .thenReturn(CacheMetadataEntity("test_key", currentTime, CacheStamp.CURRENT))

      val flow =
        repository.testNetworkBoundResource(
          query = { flowOf(queryData) },
          fetch = { "NetworkData" },
          saveFetchResult = { },
          queryKey = "test_key",
        )

      val results = flow.toList()

      assertEquals(1, results.size)
      assertTrue(results[0] is ApiResource.Success)
      assertEquals(queryData, results[0].getOrNull())
    }

  @Test
  fun `should fetch from network when cache stamp does not match even if fetchedAt is fresh`() =
    runTest {
      val queryData = "LocalData"
      val currentTime = System.currentTimeMillis()

      whenever(cacheMetadataDao.getCacheMetadata("test_key"))
        .thenReturn(CacheMetadataEntity("test_key", currentTime, CacheStamp.CURRENT - 1))

      val flow =
        repository.testNetworkBoundResource(
          query = { flowOf(queryData) },
          fetch = { "NetworkData" },
          saveFetchResult = { },
          queryKey = "test_key",
        )

      val results = flow.toList()

      assertTrue(results[0] is ApiResource.Loading)
    }

  @Test
  fun `should fetch from network when the query's group was marked degraded even if not stale`() =
    runTest {
      val queryData = "LocalData"
      val currentTime = System.currentTimeMillis()

      whenever(cacheMetadataDao.getCacheMetadata("test_key"))
        .thenReturn(CacheMetadataEntity("test_key", currentTime, CacheStamp.CURRENT))
      CacheDecodeGuard.markDegraded("test_group")

      val flow =
        repository.testNetworkBoundResource(
          query = { flowOf(queryData) },
          fetch = { "NetworkData" },
          saveFetchResult = { },
          queryKey = "test_key",
          degradeGroup = "test_group",
        )

      val results = flow.toList()

      assertTrue(results[0] is ApiResource.Loading)
    }

  @Test
  fun `should return error when session is invalid`() =
    runTest {
      whenever(userSessionStore.userState).thenReturn(MutableStateFlow(UserState()))

      val flow =
        repository.testNetworkBoundResource(
          query = { flowOf("LocalData") },
          fetch = { "NetworkData" },
          saveFetchResult = { },
          queryKey = "test_key",
        )

      val results = flow.toList()
      assertTrue(results[0] is ApiResource.Error)
      assertEquals("Invalid session. Please log in.", (results[0] as ApiResource.Error).message)
    }

  @Test
  fun `should return existing data when offline`() =
    runTest {
      whenever(connectivityObserver.isInternetReachable).thenReturn(MutableStateFlow(false))
      whenever(cacheMetadataDao.getCacheMetadata("test_key")).thenReturn(null)

      val flow =
        repository.testNetworkBoundResource(
          query = { flowOf("LocalData") },
          fetch = { "NetworkData" },
          saveFetchResult = { },
          queryKey = "test_key",
        )

      val results = flow.toList()
      assertTrue(results[0] is ApiResource.Success)
      assertEquals("LocalData", results[0].getOrNull())
    }

  @Test
  fun `should retry on network error`() =
    runTest {
      whenever(cacheMetadataDao.getCacheMetadata("test_key")).thenReturn(null)

      var attempts = 0
      val flow =
        repository.testNetworkBoundResource(
          query = { flowOf("LocalData") },
          fetch = {
            attempts++
            throw IOException("Network failure")
          },
          saveFetchResult = { },
          queryKey = "test_key",
        )

      val results = flow.toList()

      assertEquals(3, attempts) // 1 initial + 2 retries
      assertEquals(2, results.size) // Loading -> Error(LocalData)
      assertTrue(results[0] is ApiResource.Loading)
      assertTrue(results[1] is ApiResource.Error)
      assertEquals("LocalData", results[1].getOrNull())
    }

  /** A server whose answers are released one by one, in front of an in-memory table. */
  private inner class SlowSource {
    val table = MutableStateFlow("old")
    val requests = mutableListOf<CompletableDeferred<String>>()

    fun resource(
      key: String = "shared_key",
      cacheTimeoutMillis: Long = BaseRepository.DEFAULT_CACHE_TIMEOUT_MS,
    ) = repository.testNetworkBoundResource(
      query = { table },
      fetch = { CompletableDeferred<String>().also { requests += it }.await() },
      saveFetchResult = { table.value = it },
      queryKey = key,
      cacheTimeoutMillis = cacheTimeoutMillis,
    )
  }

  private suspend fun Flow<ApiResource<String>>.settled() = first { it !is ApiResource.Loading }

  @Test
  fun `collectors of a stale key share one fetch`() =
    runTest {
      val source = SlowSource()

      val first = async { source.resource().settled() }
      val second = async { source.resource().settled() }
      runCurrent()

      assertEquals(1, source.requests.size)
      source.requests.single().complete("new")
      assertEquals("new", first.await().getOrNull())
      assertEquals("new", second.await().getOrNull())
      verify(cacheMetadataDao).insertCacheMetadata(any())
    }

  @Test
  fun `a failed fetch reaches every collector and the next one fetches again`() =
    runTest {
      val source = SlowSource()

      val first = async { source.resource().settled() }
      val second = async { source.resource().settled() }
      runCurrent()
      source.requests.single().completeExceptionally(IllegalStateException("boom"))

      assertEquals("boom", (first.await() as ApiResource.Error).message)
      assertEquals("boom", (second.await() as ApiResource.Error).message)

      val third = async { source.resource().settled() }
      runCurrent()
      assertEquals(2, source.requests.size)
      source.requests[1].complete("new")
      assertEquals("new", third.await().getOrNull())
    }

  @Test
  fun `cancelling the collector that started the fetch leaves the other one served`() =
    runTest {
      val source = SlowSource()

      val first = async { source.resource().settled() }
      runCurrent()
      val second = async { source.resource().settled() }
      runCurrent()
      first.cancel()
      runCurrent()
      source.requests.single().complete("new")

      assertEquals("new", second.await().getOrNull())
      assertEquals(1, source.requests.size)
    }

  @Test
  fun `different keys fetch independently`() =
    runTest {
      val source = SlowSource()

      val first = async { source.resource("store_1").settled() }
      val second = async { source.resource("store_2").settled() }
      runCurrent()

      assertEquals(2, source.requests.size)
      source.requests.forEach { it.complete("new") }
      first.await()
      second.await()
    }

  @Test
  fun `a forced refresh makes its own request`() =
    runTest {
      val source = SlowSource()

      val cached = async { source.resource().settled() }
      runCurrent()
      val forced = async { source.resource(cacheTimeoutMillis = 0L).settled() }
      runCurrent()

      assertEquals(2, source.requests.size)
      source.requests[1].complete("newer")
      assertEquals("newer", forced.await().getOrNull())
      source.requests[0].complete("older")
      cached.await()
      // only the forced request marks the cache fresh
      verify(cacheMetadataDao).insertCacheMetadata(any())
    }

  @Test
  fun `a forgotten fetch is not joined and does not mark the cache fresh`() =
    runTest {
      val source = SlowSource()

      val before = async { source.resource().settled() }
      runCurrent()
      InFlightFetches.forget("shared_key")
      val after = async { source.resource().settled() }
      runCurrent()

      assertEquals(2, source.requests.size)
      source.requests[0].complete("older")
      before.await()
      verify(cacheMetadataDao, never()).insertCacheMetadata(any())
      source.requests[1].complete("newer")
      assertEquals("newer", after.await().getOrNull())
      verify(cacheMetadataDao).insertCacheMetadata(any())
    }

  @Test
  fun `a collector that leaves at the loading state holds nothing up`() =
    runTest {
      val source = SlowSource()

      // what `first()` does in the view models that only want the cached value
      assertTrue(source.resource().first() is ApiResource.Loading)
      val next = async { source.resource().settled() }
      runCurrent()

      assertEquals(1, source.requests.size)
      source.requests.single().complete("new")
      assertEquals("new", next.await().getOrNull())
    }
}
