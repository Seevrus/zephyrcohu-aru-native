package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.data.repository.SettlementListSource
import com.zephyr.boreal.data.repository.SettlementPrint
import com.zephyr.boreal.domain.model.Settlement
import com.zephyr.boreal.domain.model.SettlementScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class RoundSettlementViewModelTest {
  private val settlementSource: SettlementListSource = mock()

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(StandardTestDispatcher())
    whenever(settlementSource.observe(any(), eq(false), eq(true))).thenAnswer { invocation ->
      @Suppress("UNCHECKED_CAST")
      (invocation.arguments[0] as Flow<SettlementScope>).map { scope ->
        SettlementPrint(
          text = "list-$scope",
          settlement = Settlement(userName = "list-$scope", name = "n", rounds = emptyList()),
          roundCount = if (scope == SettlementScope.DAY) 3 else 1,
          receiptCount = 5,
          isOnRound = true,
          isEarlierRoundsMissing = scope == SettlementScope.DAY,
        )
      }
    }
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `the running round's list is offered first, asking the source to fetch a day that is missing`() =
    runTest {
      val viewModel = RoundSettlementViewModel(settlementSource)
      val job = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      val state = viewModel.uiState.value
      assertFalse(state.isLoading)
      assertTrue(state.isPrintEnabled)
      assertEquals(SettlementScope.ROUND, state.scope)
      assertEquals("list-ROUND", state.textToPrint)
      assertEquals("list-ROUND", state.settlement?.userName)
      assertTrue(state.isOnRound)
      job.cancel()
    }

  @Test
  fun `choosing the day so far switches the list and tells when earlier rounds are missing`() =
    runTest {
      val viewModel = RoundSettlementViewModel(settlementSource)
      val job = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      viewModel.onScopeSelected(SettlementScope.DAY)
      advanceUntilIdle()

      val state = viewModel.uiState.value
      assertEquals(SettlementScope.DAY, state.scope)
      assertEquals(3, state.roundCount)
      assertEquals("list-DAY", state.settlement?.userName)
      assertTrue(state.isEarlierRoundsMissing)
      job.cancel()
    }
}
