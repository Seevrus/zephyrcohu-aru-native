package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.StockDayRepository
import com.zephyr.boreal.data.repository.UserRepository
import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.domain.model.RoundStore
import com.zephyr.boreal.domain.model.StockDay
import com.zephyr.boreal.domain.model.StockListFilter
import com.zephyr.boreal.domain.model.StockListView
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.domain.utils.receiptOf
import com.zephyr.boreal.domain.utils.soldItem
import com.zephyr.boreal.domain.utils.stockDay
import com.zephyr.boreal.domain.utils.stockDayRow
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.print.PrintSettingsState
import com.zephyr.boreal.store.print.PrintSettingsStore
import com.zephyr.boreal.store.receipts.ReceiptsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class StockListViewModelTest {
  private val userRepository: UserRepository = mock()
  private val receiptsStore: ReceiptsStore = mock()
  private val stockDayRepository: StockDayRepository = mock()
  private val connectivityObserver: ConnectivityObserver = mock()
  private val printSettingsStore: PrintSettingsStore = mock()

  private val userFlow = MutableStateFlow<ApiResource<User>>(ApiResource.Loading())
  private val receiptsFlow = MutableStateFlow<List<Receipt>>(emptyList())
  private val snapshotFlow = MutableStateFlow<StockDay?>(null)
  private val isOnlineFlow = MutableStateFlow(true)
  private val printSettingsFlow =
    MutableStateFlow(PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55"))

  private val snapshot =
    stockDay(
      stockDayRow(opening = 10, current = 10),
      stockDayRow(articleNumber = "CD2", name = "Túrós táska", opening = 4, current = 4),
    )

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(StandardTestDispatcher())
    whenever(userRepository.getCurrentUser()).thenReturn(userFlow)
    whenever(receiptsStore.receipts).thenReturn(receiptsFlow)
    whenever(stockDayRepository.observe(any())).thenReturn(snapshotFlow)
    runBlocking { whenever(stockDayRepository.refresh(any())).thenReturn(true) }
    whenever(connectivityObserver.isInternetReachable).thenReturn(isOnlineFlow)
    whenever(printSettingsStore.printSettingsState).thenReturn(printSettingsFlow)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun user(
    state: UserState = UserState.IDLE,
    ownedStoreId: Int? = 3,
    storeInUseId: Int? = null,
    roundStoreId: Int? = null,
  ): ApiResource<User> {
    val round: Round? =
      roundStoreId?.let { storeId ->
        mock {
          on { id } doReturn 9
          on { store } doReturn RoundStore(storeId, "R1", "Teherautó")
          on { roundFinished } doReturn null
        }
      }
    return ApiResource.Success(
      mock {
        on { this.state } doReturn state
        on { storeOwnedId } doReturn ownedStoreId
        on { this.storeInUseId } doReturn storeInUseId
        on { lastRound } doReturn round
        on { userName } doReturn "ABC"
        on { name } doReturn "Kiss Béla"
      },
    )
  }

  private fun TestScope.createViewModel(): StockListViewModel {
    val viewModel =
      StockListViewModel(userRepository, receiptsStore, stockDayRepository, connectivityObserver, printSettingsStore)
    backgroundScope.launch { viewModel.uiState.collect {} }
    advanceUntilIdle()
    return viewModel
  }

  @Test
  fun `outside a round it shows and refreshes the user's own store`() =
    runTest {
      userFlow.value = user(ownedStoreId = 5)
      snapshotFlow.value = snapshot

      val state = createViewModel().uiState.value

      verify(stockDayRepository).refresh(5)
      assertFalse(state.isOnRound)
      assertEquals(2, state.rows.size)
      assertEquals("R1 Teherautó", state.storeLabel)
    }

  @Test
  fun `on a round it shows the round's store`() =
    runTest {
      userFlow.value = user(state = UserState.ON_ROUND, ownedStoreId = 5, storeInUseId = 8, roundStoreId = 8)

      val state = createViewModel().uiState.value

      verify(stockDayRepository).refresh(8)
      assertTrue(state.isOnRound)
    }

  @Test
  fun `offline it shows what was fetched last`() =
    runTest {
      isOnlineFlow.value = false
      userFlow.value = user()
      snapshotFlow.value = snapshot

      val state = createViewModel().uiState.value

      verify(stockDayRepository, never()).refresh(any())
      assertTrue(state.hasSnapshot)
      assertEquals(2, state.rows.size)
    }

  @Test
  fun `without a fetched snapshot there is nothing to show or print`() =
    runTest {
      isOnlineFlow.value = false
      userFlow.value = user()

      val state = createViewModel().uiState.value

      assertFalse(state.isLoading)
      assertFalse(state.hasSnapshot)
      assertNull(state.textToPrint)
    }

  @Test
  fun `the round view counts the round's receipts`() =
    runTest {
      userFlow.value = user(state = UserState.ON_ROUND, roundStoreId = 3)
      snapshotFlow.value = snapshot
      receiptsFlow.value = listOf(receiptOf(soldItem(3.0)))
      val viewModel = createViewModel()

      viewModel.onViewChange(StockListView.ROUND)
      advanceUntilIdle()

      val sold =
        viewModel.uiState.value.rows
          .single { it.articleNumber == "AB1" }
      assertEquals(StockListView.ROUND, viewModel.uiState.value.view)
      assertEquals(3, sold.sold)
      assertEquals(7, sold.current)
    }

  @Test
  fun `the changed-only filter hides what did not move`() =
    runTest {
      userFlow.value = user(state = UserState.ON_ROUND, roundStoreId = 3)
      snapshotFlow.value = snapshot
      receiptsFlow.value = listOf(receiptOf(soldItem(3.0)))
      val viewModel = createViewModel()

      viewModel.onFilterChange(StockListFilter.CHANGED)
      advanceUntilIdle()

      assertEquals(
        listOf("AB1"),
        viewModel.uiState.value.rows
          .map { it.articleNumber },
      )
    }

  @Test
  fun `the print follows the global setting, not the screen's filter`() =
    runTest {
      userFlow.value = user(state = UserState.ON_ROUND, roundStoreId = 3)
      snapshotFlow.value = snapshot
      receiptsFlow.value = listOf(receiptOf(soldItem(3.0)))
      val viewModel = createViewModel()
      viewModel.onFilterChange(StockListFilter.CHANGED)

      printSettingsFlow.value = printSettingsFlow.value.copy(printFullStorageList = true)
      advanceUntilIdle()
      val full =
        viewModel.uiState.value.textToPrint
          .orEmpty()
      printSettingsFlow.value = printSettingsFlow.value.copy(printFullStorageList = false)
      advanceUntilIdle()
      val changedOnly =
        viewModel.uiState.value.textToPrint
          .orEmpty()

      assertTrue(full.contains("Túrós táska"))
      assertFalse(changedOnly.contains("Túrós táska"))
      assertTrue(changedOnly.contains("Meggyes süti"))
    }

  @Test
  fun `printing needs a selected printer`() =
    runTest {
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = null)
      userFlow.value = user()
      snapshotFlow.value = snapshot

      assertFalse(createViewModel().uiState.value.hasPrinter)
    }
}
