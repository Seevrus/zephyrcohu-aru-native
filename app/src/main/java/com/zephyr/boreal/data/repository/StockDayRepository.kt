package com.zephyr.boreal.data.repository

import android.util.Log
import com.zephyr.boreal.api.StoreApiService
import com.zephyr.boreal.data.local.StockDayEntity
import com.zephyr.boreal.data.local.converters.PersistenceJson
import com.zephyr.boreal.data.local.dao.StockDayDao
import com.zephyr.boreal.domain.model.StockDay
import com.zephyr.boreal.store.core.ApplicationScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the latest stock-day snapshot of a store. There is no freshness window: callers refresh at
 * the moments they know matter, and whatever was fetched last is what an offline phone shows.
 */
@Singleton
class StockDayRepository
  @Inject
  constructor(
    private val apiService: StoreApiService,
    private val stockDayDao: StockDayDao,
    @param:ApplicationScope private val scope: CoroutineScope,
  ) {
    private val json = PersistenceJson.instance

    fun observe(storeId: Int): Flow<StockDay?> = stockDayDao.getStockDay(storeId).map { it?.let(::decode) }

    /** @return whether a new snapshot was fetched and cached */
    suspend fun refresh(storeId: Int): Boolean =
      try {
        val stockDay = apiService.getStockDay(storeId).data
        stockDayDao.insertStockDay(StockDayEntity(storeId, json.encodeToString(stockDay)))
        true
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (
        @Suppress("TooGenericExceptionCaught") e: Exception,
      ) {
        Log.w(TAG, "Failed to refresh the stock day of store $storeId", e)
        false
      }

    /** For a caller that leaves its screen right away, which would cancel its own request. */
    fun refreshInBackground(storeId: Int) {
      scope.launch { refresh(storeId) }
    }

    private fun decode(entity: StockDayEntity): StockDay? =
      try {
        json.decodeFromString(entity.snapshot)
      } catch (e: SerializationException) {
        Log.w(TAG, "Failed to decode a cached stock day, dropping it", e)
        null
      }

    companion object {
      private const val TAG = "StockDayRepository"
    }
  }
