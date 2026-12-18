package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.ItemApiService
import com.zephyr.boreal.api.StoreApiService
import com.zephyr.boreal.api.dto.request.SaveSelectedItemsRequestDataDto
import com.zephyr.boreal.api.dto.request.SaveSelectedItemsRequestDto
import com.zephyr.boreal.api.dto.response.StoreDetailsDataDto
import com.zephyr.boreal.api.dto.response.StoreDetailsExpirationDto
import com.zephyr.boreal.api.dto.response.StoreDetailsResponseDto
import com.zephyr.boreal.data.local.CacheMetadataEntity
import com.zephyr.boreal.data.local.StoreDetailsEntity
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.local.dao.StoreDetailsDao
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.user.StoredToken
import com.zephyr.boreal.store.user.UserSessionStore
import com.zephyr.boreal.store.user.UserState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

private const val STORE_ID = 5

/**
 * ZB-31: a load must be visible to the next cached store-details read. Real repositories over
 * in-memory DAOs, so the cache timeout logic is exercised rather than mocked.
 */
class LoadStoreCacheTest {
  private val itemApiService: ItemApiService = mock()
  private val storeApiService: StoreApiService = mock()
  private val storeDetailsDao = FakeStoreDetailsDao()
  private val cacheMetadataDao = FakeCacheMetadataDao()
  private val connectivityObserver: ConnectivityObserver = mock()
  private val userSessionStore: UserSessionStore = mock()

  private lateinit var itemsRepository: ItemsRepository
  private lateinit var storesRepository: StoresRepository

  private val request = SaveSelectedItemsRequestDto(SaveSelectedItemsRequestDataDto(emptyList(), "key"))

  @BeforeEach
  fun setUp() {
    val token = StoredToken(token = "t", expiresAt = "2099-01-01T00:00:00Z")
    whenever(userSessionStore.userState).thenReturn(MutableStateFlow(UserState(storedToken = token)))
    whenever(connectivityObserver.isInternetReachable).thenReturn(MutableStateFlow(true))
    itemsRepository =
      ItemsRepository(
        itemApiService,
        mock(),
        mock(),
        mock(),
        storeDetailsDao,
        cacheMetadataDao,
        connectivityObserver,
        userSessionStore,
        Json,
      )
    storesRepository =
      StoresRepository(
        storeApiService,
        mock(),
        storeDetailsDao,
        connectivityObserver,
        userSessionStore,
        cacheMetadataDao,
        mock(),
      )
  }

  @Test
  fun `a cached read right after a load returns the loaded quantities`() =
    runTest {
      whenever(storeApiService.getStoreDetails(STORE_ID)).thenReturn(response(quantity = 0.0))
      whenever(itemApiService.saveSelectedItems(any())).thenReturn(response(quantity = 10.0))
      storesRepository.getStoreDetails(STORE_ID)

      itemsRepository.saveSelectedItems(request)
      val result = storesRepository.getStoreDetails(STORE_ID)

      assertEquals(10.0, result.quantity())
      verify(storeApiService, times(1)).getStoreDetails(STORE_ID)
    }

  @Test
  fun `an unreadable load response still succeeds and forces the next read to refetch`() =
    runTest {
      whenever(storeApiService.getStoreDetails(STORE_ID))
        .thenReturn(response(quantity = 0.0), response(quantity = 10.0))
      whenever(itemApiService.saveSelectedItems(any())).thenThrow(SerializationException("bad body"))
      storesRepository.getStoreDetails(STORE_ID)

      val loadResult = itemsRepository.saveSelectedItems(request)
      val result = storesRepository.getStoreDetails(STORE_ID)

      assertTrue(loadResult is LoadResult.Saved)
      assertEquals(10.0, result.quantity())
    }

  @Test
  fun `a failed load leaves the cache untouched`() =
    runTest {
      whenever(storeApiService.getStoreDetails(STORE_ID)).thenReturn(response(quantity = 3.0))
      whenever(itemApiService.saveSelectedItems(any())).thenThrow(RuntimeException("timeout"))
      storesRepository.getStoreDetails(STORE_ID)

      val loadResult = itemsRepository.saveSelectedItems(request)
      val result = storesRepository.getStoreDetails(STORE_ID)

      assertEquals(LoadResult.Unknown, loadResult)
      assertEquals(3.0, result.quantity())
      verify(storeApiService, times(1)).getStoreDetails(STORE_ID)
    }

  private fun response(quantity: Double) =
    StoreDetailsResponseDto(
      StoreDetailsDataDto(
        id = STORE_ID,
        name = "Store",
        code = "S5",
        type = "S",
        state = "I",
        createdAt = "2026-04-03T09:00:00Z",
        updatedAt = "2026-04-03T09:00:00Z",
        expirations = listOf(StoreDetailsExpirationDto(1, "ART001", 11, "2027-01-31", quantity)),
      ),
    )

  private fun ApiResource<com.zephyr.boreal.domain.model.StoreDetails>.quantity(): Double? =
    (this as ApiResource.Success)
      .data.expirations
      .single()
      .quantity

  private class FakeStoreDetailsDao : StoreDetailsDao {
    private val rows = MutableStateFlow<Map<Int, StoreDetailsEntity>>(emptyMap())

    override fun getStoreDetails(storeId: Int): Flow<StoreDetailsEntity?> = rows.map { it[storeId] }

    override suspend fun insertStoreDetails(storeDetails: StoreDetailsEntity) {
      rows.value = rows.value + (storeDetails.id to storeDetails)
    }

    override suspend fun deleteStoreDetails(storeId: Int) {
      rows.value = rows.value - storeId
    }
  }

  private class FakeCacheMetadataDao : CacheMetadataDao {
    private val rows = mutableMapOf<String, CacheMetadataEntity>()

    override suspend fun insertCacheMetadata(metadata: CacheMetadataEntity) {
      rows[metadata.queryKey] = metadata
    }

    override suspend fun getCacheMetadata(queryKey: String): CacheMetadataEntity? = rows[queryKey]

    override fun observeCacheMetadata(queryKey: String): Flow<CacheMetadataEntity?> = flowOf(rows[queryKey])

    override suspend fun clearCacheMetadata(queryKey: String) {
      rows.remove(queryKey)
    }

    override suspend fun deleteOldEntries(threshold: Long) {
      rows.values.removeAll { it.fetchedAt < threshold }
    }

    override suspend fun clearAll() {
      rows.clear()
    }
  }
}
