package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.ItemApiService
import com.zephyr.boreal.api.dto.request.SaveSelectedItemsRequestDto
import com.zephyr.boreal.api.dto.request.SellSelectedItemsRequestDto
import com.zephyr.boreal.api.dto.response.StoreDetailsDataDto
import com.zephyr.boreal.data.local.CacheMetadataEntity
import com.zephyr.boreal.data.local.converters.CacheStamp
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.local.dao.ItemDao
import com.zephyr.boreal.data.local.dao.OtherItemDao
import com.zephyr.boreal.data.local.dao.PriceListDao
import com.zephyr.boreal.data.local.dao.StoreDetailsDao
import com.zephyr.boreal.data.mapper.toDomain
import com.zephyr.boreal.data.mapper.toEntity
import com.zephyr.boreal.domain.model.Item
import com.zephyr.boreal.domain.model.OtherItem
import com.zephyr.boreal.domain.model.PriceList
import com.zephyr.boreal.domain.model.StoreDetails
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ItemsRepository
  @Inject
  constructor(
    private val apiService: ItemApiService,
    private val itemDao: ItemDao,
    private val otherItemDao: OtherItemDao,
    private val priceListDao: PriceListDao,
    private val storeDetailsDao: StoreDetailsDao,
    cacheMetadataDao: CacheMetadataDao,
    connectivityObserver: ConnectivityObserver,
    userSessionStore: UserSessionStore,
  ) : BaseRepository(connectivityObserver, userSessionStore, cacheMetadataDao) {
    fun getItems(): Flow<ApiResource<List<Item>>> =
      networkBoundResource(
        query = {
          itemDao.getAllItems().map { entities ->
            entities.map { it.toDomain() }
          }
        },
        fetch = {
          apiService.getItems().data
        },
        saveFetchResult = { dtos ->
          itemDao.insertItems(dtos.map { it.toEntity() })
        },
        queryKey = "get_items",
      )

    fun getOtherItems(): Flow<ApiResource<List<OtherItem>>> =
      networkBoundResource(
        query = {
          otherItemDao.getAllOtherItems().map { entities ->
            entities.map { it.toDomain() }
          }
        },
        fetch = {
          apiService.getOtherItems().data
        },
        saveFetchResult = { dtos ->
          otherItemDao.insertOtherItems(dtos.map { it.toEntity() })
        },
        queryKey = "get_other_items",
      )

    fun getPriceLists(forceRefresh: Boolean = false): Flow<ApiResource<List<PriceList>>> =
      networkBoundResource(
        query = {
          priceListDao.getAllPriceLists().map { entities ->
            entities.map { it.toDomain() }
          }
        },
        fetch = {
          apiService.getPriceLists().data
        },
        saveFetchResult = { dtos ->
          priceListDao.insertPriceLists(dtos.map { it.toEntity() })
        },
        queryKey = "get_price_lists",
        cacheTimeoutMillis = if (forceRefresh) 0L else DEFAULT_CACHE_TIMEOUT_MS,
      )

    /**
     * Saves a load and writes the returned store details through to the cache, so a later cached
     * read cannot serve pre-load quantities.
     *
     * Once the server has accepted the load this never reports an error, because a retry would load
     * the same quantities twice. If the response cannot be read or cached, the data is `null` and all
     * cache timestamps are dropped, so the next online read refetches.
     */
    suspend fun saveSelectedItems(request: SaveSelectedItemsRequestDto): ApiResource<StoreDetails?> {
      val loadedStore =
        try {
          apiService.saveSelectedItems(request).data
        } catch (
          @Suppress("SwallowedException") e: SerializationException,
        ) {
          null
        } catch (e: Exception) {
          return ApiResource.Error(e.localizedMessage ?: "Failed to save selected items")
        }

      val isCached = loadedStore != null && runCatching { cacheStoreDetails(loadedStore) }.isSuccess
      if (!isCached) {
        runCatching { cacheMetadataDao.clearAll() }
      }

      return ApiResource.Success(loadedStore?.toDomain())
    }

    private suspend fun cacheStoreDetails(storeDetails: StoreDetailsDataDto) {
      storeDetailsDao.insertStoreDetails(storeDetails.toEntity())
      cacheMetadataDao.insertCacheMetadata(
        CacheMetadataEntity(
          StoresRepository.storeDetailsQueryKey(storeDetails.id),
          System.currentTimeMillis(),
          CacheStamp.CURRENT,
        ),
      )
    }

    suspend fun sellSelectedItems(request: SellSelectedItemsRequestDto): ApiResource<Unit> =
      try {
        apiService.sellSelectedItems(request)
        ApiResource.Success(Unit)
      } catch (e: Exception) {
        ApiResource.Error(e.localizedMessage ?: "Failed to sell selected items")
      }
  }
