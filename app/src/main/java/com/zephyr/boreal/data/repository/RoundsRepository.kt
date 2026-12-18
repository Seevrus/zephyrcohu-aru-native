package com.zephyr.boreal.data.repository

import android.util.Log
import com.zephyr.boreal.api.RoundApiService
import com.zephyr.boreal.api.dto.request.FinishRoundRequestDataDto
import com.zephyr.boreal.api.dto.request.FinishRoundRequestDto
import com.zephyr.boreal.api.dto.request.StartRoundRequestDataDto
import com.zephyr.boreal.api.dto.request.StartRoundRequestDto
import com.zephyr.boreal.data.local.CacheMetadataEntity
import com.zephyr.boreal.data.local.converters.CacheStamp
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.local.dao.RoundDao
import com.zephyr.boreal.data.mapper.toDomain
import com.zephyr.boreal.data.mapper.toEntity
import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.core.ApplicationScope
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoundsRepository
  @Inject
  constructor(
    private val apiService: RoundApiService,
    private val roundDao: RoundDao,
    connectivityObserver: ConnectivityObserver,
    userSessionStore: UserSessionStore,
    cacheMetadataDao: CacheMetadataDao,
    @param:ApplicationScope private val scope: CoroutineScope,
  ) : BaseRepository(connectivityObserver, userSessionStore, cacheMetadataDao) {
    fun getRounds(): Flow<ApiResource<List<Round>>> =
      networkBoundResource(
        query = {
          roundDao.getAllRounds().map { entities ->
            entities
              .map { it.toDomain() }
              .filter { it.roundFinished != null }
              .sortedByDescending { it.roundFinished }
          }
        },
        fetch = {
          apiService.getRounds(scope = SCOPE_USER).data
        },
        saveFetchResult = { dtos ->
          roundDao.insertRounds(dtos.map { it.toEntity() })
        },
        queryKey = "get_rounds",
      )

    /** The finished rounds that started on [date], from the cache. */
    fun observeDay(date: String): Flow<List<Round>> =
      roundDao.getRoundsStartedOn(date).map { entities ->
        entities.map { it.toDomain() }.filter { it.roundFinished != null }
      }

    /** Whether the rounds of [date] were ever fetched, so the cache can be trusted to hold all of them. */
    suspend fun isDaySynced(date: String): Boolean = cacheMetadataDao.getCacheMetadata(dayKey(date)) != null

    fun observeDaySynced(date: String): Flow<Boolean> =
      cacheMetadataDao.observeCacheMetadata(dayKey(date)).map {
        it !=
          null
      }

    /** @return whether the rounds of the day were fetched and cached */
    suspend fun refreshDay(date: String): Boolean =
      try {
        val rounds = apiService.getRounds(scope = SCOPE_USER, date = date).data
        roundDao.insertRounds(rounds.map { it.toEntity() })
        cacheMetadataDao.insertCacheMetadata(
          CacheMetadataEntity(dayKey(date), System.currentTimeMillis(), CacheStamp.CURRENT),
        )
        true
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (
        @Suppress("TooGenericExceptionCaught") e: Exception,
      ) {
        Log.w(TAG, "Failed to refresh the rounds of $date", e)
        false
      }

    /** For a caller that leaves its screen right away, which would cancel its own request. */
    fun refreshDayInBackground(date: String) {
      scope.launch { refreshDay(date) }
    }

    suspend fun startRound(
      request: StartRoundRequestDataDto,
      stepUpGrant: String,
    ): ApiResource<Round> =
      try {
        val response = apiService.startRound(StartRoundRequestDto(request), stepUpGrant)
        roundDao.insertRounds(listOf(response.data.toEntity()))
        ApiResource.Success(response.data.toDomain())
      } catch (e: Exception) {
        ApiResource.Error(e.localizedMessage ?: "Failed to start round")
      }

    suspend fun finishRound(request: FinishRoundRequestDataDto): ApiResource<Round> =
      try {
        val response = apiService.finishRound(FinishRoundRequestDto(request))
        roundDao.insertRounds(listOf(response.data.toEntity()))
        ApiResource.Success(response.data.toDomain())
      } catch (e: Exception) {
        ApiResource.Error(e.localizedMessage ?: "Failed to finish round")
      }

    private fun dayKey(date: String) = "get_rounds_day_$date"

    companion object {
      private const val TAG = "RoundsRepository"
      private const val SCOPE_USER = "user"
    }
  }
