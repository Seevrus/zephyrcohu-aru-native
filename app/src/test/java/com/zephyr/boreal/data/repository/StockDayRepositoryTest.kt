package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.StoreApiService
import com.zephyr.boreal.api.dto.response.StockDayResponseDto
import com.zephyr.boreal.data.local.StockDayEntity
import com.zephyr.boreal.data.local.dao.StockDayDao
import com.zephyr.boreal.domain.utils.stockDay
import com.zephyr.boreal.domain.utils.stockDayRow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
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
class StockDayRepositoryTest {
  private val apiService: StoreApiService = mock()
  private val dao: StockDayDao = mock()

  private fun TestScope.repository() = StockDayRepository(apiService, dao, this)

  private val snapshot = stockDay(stockDayRow(opening = 3, current = 3))

  @Test
  fun `a fetched snapshot is cached and read back`() =
    runTest {
      whenever(apiService.getStockDay(3)).thenReturn(StockDayResponseDto(snapshot))

      assertTrue(repository().refresh(3))

      val saved = argumentCaptor<StockDayEntity>()
      verify(dao).insertStockDay(saved.capture())
      whenever(dao.getStockDay(3)).thenReturn(flowOf(saved.firstValue))
      assertEquals(snapshot, repository().observe(3).first())
    }

  @Test
  fun `a failed fetch keeps what is cached`() =
    runTest {
      whenever(apiService.getStockDay(3)).doSuspendableAnswer { throw IOException("offline") }

      assertFalse(repository().refresh(3))

      verify(dao, never()).insertStockDay(any())
    }

  @Test
  fun `an unreadable cached snapshot counts as none`() =
    runTest {
      whenever(dao.getStockDay(3)).thenReturn(flowOf(StockDayEntity(3, "{broken")))

      assertNull(repository().observe(3).first())
    }

  @Test
  fun `a background refresh runs on the application scope`() =
    runTest {
      whenever(apiService.getStockDay(3)).thenReturn(StockDayResponseDto(snapshot))

      repository().refreshInBackground(3)
      advanceUntilIdle()

      verify(dao).insertStockDay(any())
    }
}
