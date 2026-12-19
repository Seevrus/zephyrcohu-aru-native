package com.zephyr.boreal.ui.screens

import androidx.lifecycle.SavedStateHandle
import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.testReceipt
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.receipts.ReceiptsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SummaryViewModelTest {
  private val receiptsStore: ReceiptsStore = mock()
  private val connectivityObserver: ConnectivityObserver = mock()

  private val receiptFlow = MutableStateFlow<Receipt?>(null)
  private val isInternetReachableFlow = MutableStateFlow(true)

  private val testDispatcher = StandardTestDispatcher()

  private fun buildReceipt(
    id: Int,
    serialNumber: Int,
  ) = testReceipt.copy(
    id = id,
    serialNumber = serialNumber,
  )

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    whenever(receiptsStore.receiptBySerialNumber(any())).thenReturn(receiptFlow)
    whenever(connectivityObserver.isInternetReachable).thenReturn(isInternetReachableFlow)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel(serialNumber: Int = 102) =
    SummaryViewModel(SavedStateHandle(mapOf("serialNumber" to serialNumber)), receiptsStore, connectivityObserver)

  @Test
  fun `uiState resolves the receipt by serial number regardless of other receipts`() =
    runTest(testDispatcher) {
      whenever(receiptsStore.receiptBySerialNumber(102)).thenReturn(receiptFlow)
      // Another receipt ordered ahead of the target one must not affect resolution.
      receiptFlow.value = buildReceipt(id = 2, serialNumber = 102)
      val viewModel = createViewModel(serialNumber = 102)
      runCurrent()

      assertEquals(
        102,
        viewModel.uiState.value.receipt
          ?.serialNumber,
      )
    }

  @Test
  fun `uiState reflects offline connectivity`() =
    runTest(testDispatcher) {
      val viewModel = createViewModel()
      runCurrent()

      isInternetReachableFlow.value = false
      runCurrent()

      assertFalse(viewModel.uiState.value.isInternetReachable)
    }

  @Test
  fun `onLeave resets the sell-flow draft and navigates home`() =
    runTest(testDispatcher) {
      val viewModel = createViewModel()
      runCurrent()
      val onNavigateHome: () -> Unit = mock()

      viewModel.onLeave(onNavigateHome)
      advanceUntilIdle()

      verify(receiptsStore).resetSellFlowDraft()
      verify(onNavigateHome).invoke()
      assertTrue(viewModel.uiState.value.isLoading)
    }

  @Test
  fun `onLeave only resets and navigates once when called twice`() =
    runTest(testDispatcher) {
      val viewModel = createViewModel()
      runCurrent()
      val onNavigateHome: () -> Unit = mock()

      viewModel.onLeave(onNavigateHome)
      advanceUntilIdle()
      viewModel.onLeave(onNavigateHome)
      advanceUntilIdle()

      verify(receiptsStore, times(1)).resetSellFlowDraft()
      verify(onNavigateHome, times(1)).invoke()
    }

  @Test
  fun `receipt is null when no matching receipt exists yet`() =
    runTest(testDispatcher) {
      val viewModel = createViewModel()
      runCurrent()

      assertNull(viewModel.uiState.value.receipt)
      verify(receiptsStore, never()).resetSellFlowDraft()
    }
}
