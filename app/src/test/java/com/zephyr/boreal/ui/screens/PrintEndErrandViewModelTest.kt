package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.data.repository.SettlementListSource
import com.zephyr.boreal.data.repository.SettlementPrint
import com.zephyr.boreal.domain.model.Settlement
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.store.RoundReset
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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class PrintEndErrandViewModelTest {
  private val settlementSource: SettlementListSource = mock()
  private val roundReset: RoundReset = mock()

  private val testDispatcher = StandardTestDispatcher()

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    answerWith { scope ->
      SettlementPrint(
        text = "list-$scope",
        settlement = Settlement(userName = "list-$scope", name = "n", rounds = emptyList()),
        suggestedFileName = "file.txt",
        roundCount = if (scope == SettlementScope.DAY) 2 else 1,
        receiptCount = 3,
        isEarlierRoundsMissing = false,
      )
    }
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun answerWith(print: (SettlementScope) -> SettlementPrint) {
    whenever(settlementSource.observe(any(), eq(true), eq(false))).thenAnswer { invocation ->
      @Suppress("UNCHECKED_CAST")
      (invocation.arguments[0] as Flow<SettlementScope>).map(print)
    }
  }

  private fun createViewModel() = PrintEndErrandViewModel(settlementSource, roundReset)

  @Test
  fun `the closing round's list is offered for printing`() =
    runTest {
      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      val state = viewModel.uiState.value
      assertFalse(state.isLoading)
      assertTrue(state.isPrintEnabled)
      assertEquals(SettlementScope.ROUND, state.scope)
      assertEquals("list-ROUND", state.textToPrint)
      assertEquals("list-ROUND", state.settlement?.userName)
      assertEquals(1, state.roundCount)
      uiStateJob.cancel()
    }

  @Test
  fun `printing is disabled and no text offered when the user has no round`() =
    runTest {
      answerWith { SettlementPrint() }

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      assertFalse(viewModel.uiState.value.isPrintEnabled)
      assertNull(viewModel.uiState.value.textToPrint)
      uiStateJob.cancel()
    }

  @Test
  fun `choosing the whole day switches the text to the day's list`() =
    runTest {
      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      viewModel.onScopeSelected(SettlementScope.DAY)
      advanceUntilIdle()

      assertEquals(SettlementScope.DAY, viewModel.uiState.value.scope)
      assertEquals("list-DAY", viewModel.uiState.value.textToPrint)
      assertEquals(
        "list-DAY",
        viewModel.uiState.value.settlement
          ?.userName,
      )
      assertEquals(2, viewModel.uiState.value.roundCount)
      uiStateJob.cancel()
    }

  @Test
  fun `a successful print is remembered for the reset after a restart`() =
    runTest {
      val viewModel = createViewModel()
      advanceUntilIdle()

      viewModel.onPrintSuccess()
      advanceUntilIdle()

      verify(roundReset).markPrinted()
    }

  @Test
  fun `leaving without printing exits directly and runs the reset sequence`() =
    runTest {
      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      var exited = false
      viewModel.exit { exited = true }
      advanceUntilIdle()

      assertTrue(exited)
      verify(roundReset).reset()
      uiStateJob.cancel()
    }

  @Test
  fun `leaving twice resets the round once`() =
    runTest {
      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      var exitCount = 0
      viewModel.exit { exitCount++ }
      viewModel.exit { exitCount++ }
      advanceUntilIdle()

      verify(roundReset, times(1)).reset()
      assertEquals(1, exitCount)
      uiStateJob.cancel()
    }
}
