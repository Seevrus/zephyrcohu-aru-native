package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.RoundApiService
import com.zephyr.boreal.api.dto.response.RoundPartnerListDto
import com.zephyr.boreal.api.dto.response.RoundResponseDataDto
import com.zephyr.boreal.api.dto.response.RoundStoreDto
import com.zephyr.boreal.api.dto.response.RoundUserDto
import com.zephyr.boreal.api.dto.response.RoundsResponseDto
import com.zephyr.boreal.data.local.CacheMetadataEntity
import com.zephyr.boreal.data.local.RoundEntity
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.local.dao.RoundDao
import com.zephyr.boreal.data.mapper.toEntity
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RoundsRepositoryTest {
  private val apiService: RoundApiService = mock()
  private val roundDao: RoundDao = mock()
  private val cacheMetadataDao: CacheMetadataDao = mock()
  private val connectivityObserver: ConnectivityObserver = mock()
  private val userSessionStore: UserSessionStore = mock()

  private fun TestScope.repository() =
    RoundsRepository(apiService, roundDao, connectivityObserver, userSessionStore, cacheMetadataDao, this)

  private fun roundDto(
    id: Int,
    finished: Boolean,
  ) = RoundResponseDataDto(
    id = id,
    user = RoundUserDto(1, "user1", "Kovács Béla"),
    store = RoundStoreDto(2, "K1", "Kamion 1"),
    partnerList = RoundPartnerListDto(3, "Északi kör"),
    roundStarted = "2026-12-10",
    roundFinished = if (finished) "2026-12-10" else null,
  )

  @Test
  fun `a refreshed day is asked for the own rounds of that day, cached and marked as synced`() =
    runTest {
      val rounds = listOf(roundDto(1, finished = true), roundDto(2, finished = true))
      whenever(apiService.getRounds("user", "2026-12-10")).thenReturn(RoundsResponseDto(rounds))

      assertTrue(repository().refreshDay("2026-12-10"))

      verify(roundDao).insertRounds(rounds.map { it.toEntity() })
      val marker = argumentCaptor<CacheMetadataEntity>()
      verify(cacheMetadataDao).insertCacheMetadata(marker.capture())
      assertEquals("get_rounds_day_2026-12-10", marker.firstValue.queryKey)
    }

  @Test
  fun `a failed refresh keeps the cache and does not mark the day as synced`() =
    runTest {
      whenever(apiService.getRounds("user", "2026-12-10")).doSuspendableAnswer { throw IOException("offline") }

      assertFalse(repository().refreshDay("2026-12-10"))

      verify(roundDao, never()).insertRounds(any())
      verify(cacheMetadataDao, never()).insertCacheMetadata(any())
    }

  @Test
  fun `a day is synced once its marker exists`() =
    runTest {
      whenever(cacheMetadataDao.getCacheMetadata("get_rounds_day_2026-12-10"))
        .thenReturn(CacheMetadataEntity("get_rounds_day_2026-12-10", 1L, 0))

      assertTrue(repository().isDaySynced("2026-12-10"))
      assertFalse(repository().isDaySynced("2026-12-11"))
    }

  @Test
  fun `the synced marker is observed`() =
    runTest {
      whenever(cacheMetadataDao.observeCacheMetadata("get_rounds_day_2026-12-10"))
        .thenReturn(flowOf(null, CacheMetadataEntity("get_rounds_day_2026-12-10", 1L, 0)))

      assertEquals(listOf(false, true), repository().observeDaySynced("2026-12-10").toList())
    }

  @Test
  fun `the cached day lists only its finished rounds`() =
    runTest {
      val entities: List<RoundEntity> =
        listOf(roundDto(1, finished = true), roundDto(2, finished = false)).map {
          it.toEntity()
        }
      whenever(roundDao.getRoundsStartedOn("2026-12-10")).thenReturn(flowOf(entities))

      assertEquals(listOf(1), repository().observeDay("2026-12-10").first().map { it.id })
    }

  @Test
  fun `a background refresh runs on the application scope`() =
    runTest {
      whenever(apiService.getRounds("user", "2026-12-10")).thenReturn(RoundsResponseDto(emptyList()))

      repository().refreshDayInBackground("2026-12-10")
      advanceUntilIdle()

      verify(roundDao).insertRounds(emptyList())
    }
}
