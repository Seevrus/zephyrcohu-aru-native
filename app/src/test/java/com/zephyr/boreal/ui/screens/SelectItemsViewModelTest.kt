package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.ItemsRepository
import com.zephyr.boreal.data.repository.StoresRepository
import com.zephyr.boreal.data.repository.UserRepository
import com.zephyr.boreal.domain.model.Item
import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.domain.model.RoundStore
import com.zephyr.boreal.domain.model.StoreDetails
import com.zephyr.boreal.domain.model.StoreDetailsExpiration
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.store.receipts.ReceiptsStore
import com.zephyr.boreal.store.store.StoreSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SelectItemsViewModelTest {
  private val itemsRepository: ItemsRepository = mock()
  private val storeSessionStore: StoreSessionStore = mock()
  private val receiptsStore: ReceiptsStore = mock()
  private val userRepository: UserRepository = mock()
  private val storesRepository: StoresRepository = mock()

  private val testDispatcher = UnconfinedTestDispatcher()

  private val itemsFlow = MutableStateFlow<ApiResource<List<Item>>>(ApiResource.Loading())
  private val selectedItemsFlow = MutableStateFlow<Map<Int, Map<Int, Double>>>(emptyMap())
  private val selectedOrderItemsFlow = MutableStateFlow<Map<Int, Double>>(emptyMap())
  private val currentReceiptFlow = MutableStateFlow<com.zephyr.boreal.domain.model.DraftReceipt?>(null)
  private val storeStateFlow = MutableStateFlow<StoreDetails?>(null)
  private val currentUserFlow = MutableStateFlow<ApiResource<User?>>(ApiResource.Loading())

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    whenever(itemsRepository.getItems()).thenReturn(itemsFlow)
    whenever(receiptsStore.selectedItems).thenReturn(selectedItemsFlow)
    whenever(receiptsStore.selectedOrderItems).thenReturn(selectedOrderItemsFlow)
    whenever(receiptsStore.currentReceipt).thenReturn(currentReceiptFlow)
    whenever(storeSessionStore.selectedStoreCurrentState).thenReturn(storeStateFlow)
    whenever(userRepository.getCurrentUser()).thenReturn(currentUserFlow)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel(): SelectItemsViewModel =
    SelectItemsViewModel(
      itemsRepository,
      storeSessionStore,
      receiptsStore,
      userRepository,
      storesRepository,
    )

  @Test
  fun `quantity mapping should use partial articleNumber and varied date formats as fallback`() =
    runTest {
      val item1 = mock<Item>()
      whenever(item1.id).thenReturn(1)
      whenever(item1.name).thenReturn("Item 1")
      whenever(item1.articleNumber).thenReturn("2881304210") // Catalog has NO prefix
      whenever(item1.unitName).thenReturn("kg")
      whenever(item1.vatRate).thenReturn("27")
      whenever(item1.cnCode).thenReturn("1234")

      val exp1 = mock<com.zephyr.boreal.domain.model.Expiration>()
      whenever(exp1.id).thenReturn(10)
      whenever(exp1.expiresAt).thenReturn("2803") // Catalog has short date
      whenever(item1.expirations).thenReturn(listOf(exp1))

      itemsFlow.value = ApiResource.Success(listOf(item1))

      val storeDetails = mock<StoreDetails>()
      val storeExp1 =
        StoreDetailsExpiration(
          itemId = 999,
          articleNumber = "ART-2881304210", // Inventory HAS prefix
          expirationId = 888,
          expiresAt = "202803", // Inventory HAS long date
          quantity = 16.0,
        )
      whenever(storeDetails.expirations).thenReturn(listOf(storeExp1))
      storeStateFlow.value = storeDetails

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      val sellItem =
        viewModel.uiState.value.items
          .first()
      val sellExp = sellItem.expirations.first()
      assertEquals(16.0, sellExp.quantity)
      job.cancel()
    }

  @Test
  fun `expirations with zero quantity should be excluded from sellItem expirations`() =
    runTest {
      val item1 = mock<Item>()
      whenever(item1.id).thenReturn(1)
      whenever(item1.name).thenReturn("Item 1")
      whenever(item1.articleNumber).thenReturn("ART-1")
      whenever(item1.unitName).thenReturn("kg")
      whenever(item1.vatRate).thenReturn("27")
      whenever(item1.cnCode).thenReturn("1234")

      val expWithStock = mock<com.zephyr.boreal.domain.model.Expiration>()
      whenever(expWithStock.id).thenReturn(10)
      whenever(expWithStock.expiresAt).thenReturn("2803")

      val expWithoutStock = mock<com.zephyr.boreal.domain.model.Expiration>()
      whenever(expWithoutStock.id).thenReturn(11)
      whenever(expWithoutStock.expiresAt).thenReturn("2803")

      whenever(item1.expirations).thenReturn(listOf(expWithStock, expWithoutStock))

      itemsFlow.value = ApiResource.Success(listOf(item1))

      val storeDetails = mock<StoreDetails>()
      val storeExp1 =
        StoreDetailsExpiration(
          itemId = 1,
          articleNumber = "ART-1",
          expirationId = 10,
          expiresAt = "202803",
          quantity = 5.0,
        )
      val storeExp2 =
        StoreDetailsExpiration(
          itemId = 1,
          articleNumber = "ART-1",
          expirationId = 11,
          expiresAt = "202803",
          quantity = 0.0,
        )
      whenever(storeDetails.expirations).thenReturn(listOf(storeExp1, storeExp2))
      storeStateFlow.value = storeDetails

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      val sellItem =
        viewModel.uiState.value.items
          .first()
      assertEquals(1, sellItem.expirations.size)
      assertEquals(10, sellItem.expirations.first().expirationId)
      job.cancel()
    }

  @Test
  fun `isAdhocPartner is true when current receipt has no partnerId`() =
    runTest {
      itemsFlow.value = ApiResource.Success(emptyList())
      currentReceiptFlow.value =
        com.zephyr.boreal.domain.model
          .DraftReceipt(partnerId = null)

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.isAdhocPartner)
      job.cancel()
    }

  @Test
  fun `isAdhocPartner is false when current receipt has a partnerId`() =
    runTest {
      itemsFlow.value = ApiResource.Success(emptyList())
      currentReceiptFlow.value =
        com.zephyr.boreal.domain.model
          .DraftReceipt(partnerId = 99)

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      assertEquals(false, viewModel.uiState.value.isAdhocPartner)
      job.cancel()
    }

  @Test
  fun `search query should filter items correctly`() =
    runTest {
      val item1 = mock<Item>()
      whenever(item1.id).thenReturn(1)
      whenever(item1.name).thenReturn("Apple")
      whenever(item1.articleNumber).thenReturn("A1")
      whenever(item1.unitName).thenReturn("kg")
      whenever(item1.vatRate).thenReturn("27")
      whenever(item1.cnCode).thenReturn("1234")
      whenever(item1.netPrice).thenReturn(100.0)
      whenever(item1.expirations).thenReturn(emptyList())
      whenever(item1.barcode).thenReturn(null)

      val item2 = mock<Item>()
      whenever(item2.id).thenReturn(2)
      whenever(item2.name).thenReturn("Banana")
      whenever(item2.articleNumber).thenReturn("B1")
      whenever(item2.unitName).thenReturn("kg")
      whenever(item2.vatRate).thenReturn("27")
      whenever(item2.cnCode).thenReturn("1234")
      whenever(item2.netPrice).thenReturn(100.0)
      whenever(item2.expirations).thenReturn(emptyList())
      whenever(item2.barcode).thenReturn(null)

      itemsFlow.value = ApiResource.Success(listOf(item1, item2))

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }

      viewModel.onSearchQueryChanged("app")
      advanceUntilIdle()

      val state = viewModel.uiState.value
      assertEquals(1, state.items.size)
      assertEquals("Apple", state.items.first().name)
      assertEquals("app", state.searchQuery)
      assertEquals("", state.barcodeQuery)

      job.cancel()
    }

  @Test
  fun `upsert should call receiptsStore`() {
    val viewModel = createViewModel()
    viewModel.upsertSelectedItem(1, 10, 5.0)
    verify(receiptsStore).upsertSelectedItem(1, 10, 5.0)

    viewModel.upsertOrderItem(2, 3.0)
    verify(receiptsStore).upsertOrderItem(2, 3.0)
  }

  @Test
  fun `confirmItemsHandler should update draft receipt and trigger success`() =
    runTest {
      val item1 = mock<Item>()
      whenever(item1.id).thenReturn(1)
      whenever(item1.name).thenReturn("Item 1")
      whenever(item1.articleNumber).thenReturn("ART-1")
      whenever(item1.unitName).thenReturn("kg")
      whenever(item1.vatRate).thenReturn("27")
      whenever(item1.netPrice).thenReturn(100.0)
      whenever(item1.cnCode).thenReturn("1234")
      val exp1 = mock<com.zephyr.boreal.domain.model.Expiration>()
      whenever(exp1.id).thenReturn(10)
      whenever(exp1.expiresAt).thenReturn("2026-03")
      whenever(item1.expirations).thenReturn(listOf(exp1))
      val discount1 =
        com.zephyr.boreal.domain.model.Discount(
          id = 1,
          name = "Fix kedvezmény",
          type = com.zephyr.boreal.domain.model.DiscountType.ABSOLUTE,
          amount = 200.0,
          createdAt = "",
          updatedAt = "",
        )
      whenever(item1.discounts).thenReturn(listOf(discount1))

      itemsFlow.value = ApiResource.Success(listOf(item1))

      val draftReceipt =
        com.zephyr.boreal.domain.model
          .DraftReceipt(partnerId = 99)
      currentReceiptFlow.value = draftReceipt
      selectedItemsFlow.value = mapOf(1 to mapOf(10 to 2.0))

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      var successCalled = false
      viewModel.confirmItemsHandler {
        successCalled = true
      }

      assertTrue(successCalled)
      val captor =
        argumentCaptor<
          (
            com.zephyr.boreal.domain.model.DraftReceipt,
          ) -> com.zephyr.boreal.domain.model.DraftReceipt,
        >()
      verify(receiptsStore).updateCurrentReceipt(captor.capture())
      val resultItem = captor.firstValue(draftReceipt).items.first()
      assertEquals(listOf(discount1), resultItem.availableDiscounts)
      job.cancel()
    }

  @Test
  fun `confirmItemsHandler builds and stores the current order from selectedOrderItems`() =
    runTest {
      val item1 = mock<Item>()
      whenever(item1.id).thenReturn(1)
      whenever(item1.name).thenReturn("Item 1")
      whenever(item1.articleNumber).thenReturn("ART-1")
      whenever(item1.unitName).thenReturn("kg")
      whenever(item1.vatRate).thenReturn("27")
      whenever(item1.netPrice).thenReturn(100.0)
      whenever(item1.cnCode).thenReturn("1234")
      whenever(item1.expirations).thenReturn(emptyList())

      itemsFlow.value = ApiResource.Success(listOf(item1))

      val draftReceipt =
        com.zephyr.boreal.domain.model
          .DraftReceipt(partnerId = 99)
      currentReceiptFlow.value = draftReceipt
      selectedItemsFlow.value = mapOf(1 to mapOf(10 to 2.0))
      selectedOrderItemsFlow.value = mapOf(1 to 3.0)

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      viewModel.confirmItemsHandler {}

      val captor = argumentCaptor<com.zephyr.boreal.domain.model.DraftOrder>()
      verify(receiptsStore).setCurrentOrder(captor.capture())
      assertEquals(99, captor.firstValue.partnerId)
      assertEquals(1, captor.firstValue.items.size)
      assertEquals(
        "ART-1",
        captor.firstValue.items
          .first()
          .articleNumber,
      )
      assertEquals(
        3.0,
        captor.firstValue.items
          .first()
          .quantity,
      )
      job.cancel()
    }

  @Test
  fun `confirmItemsHandler stores an order with no items when nothing was ordered`() =
    runTest {
      val item1 = mock<Item>()
      whenever(item1.id).thenReturn(1)
      whenever(item1.name).thenReturn("Item 1")
      whenever(item1.articleNumber).thenReturn("ART-1")
      whenever(item1.unitName).thenReturn("kg")
      whenever(item1.vatRate).thenReturn("27")
      whenever(item1.netPrice).thenReturn(100.0)
      whenever(item1.cnCode).thenReturn("1234")
      whenever(item1.expirations).thenReturn(emptyList())

      itemsFlow.value = ApiResource.Success(listOf(item1))

      val draftReceipt =
        com.zephyr.boreal.domain.model
          .DraftReceipt(partnerId = 99)
      currentReceiptFlow.value = draftReceipt
      selectedItemsFlow.value = mapOf(1 to mapOf(10 to 2.0))

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      viewModel.confirmItemsHandler {}

      val captor = argumentCaptor<com.zephyr.boreal.domain.model.DraftOrder>()
      verify(receiptsStore).setCurrentOrder(captor.capture())
      assertTrue(captor.firstValue.items.isEmpty())
      job.cancel()
    }

  @Test
  fun `an ad-hoc partner confirms items without an order`() =
    runTest {
      itemsFlow.value = ApiResource.Success(emptyList())
      currentReceiptFlow.value =
        com.zephyr.boreal.domain.model
          .DraftReceipt(partnerId = 1, partnerCode = "", partnerSiteCode = "")
      selectedItemsFlow.value = mapOf(1 to mapOf(10 to 2.0))

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.isAdhocPartner)
      var confirmed = false
      viewModel.confirmItemsHandler { confirmed = true }

      assertTrue(confirmed)
      verify(receiptsStore).setCurrentOrder(null)
      job.cancel()
    }

  private fun details(id: Int) =
    StoreDetails(
      id = id,
      name = "Store $id",
      code = "S$id",
      type = "S",
      state = "R",
      createdAt = "2026-12-17T00:00:00Z",
      updatedAt = "2026-12-17T00:00:00Z",
      expirations = emptyList(),
    )

  private fun userOnRoundAt(storeId: Int): User {
    val round: Round =
      mock {
        on { store } doReturn RoundStore(storeId, "S$storeId", "Store $storeId")
      }
    return mock {
      on { state } doReturn UserState.ON_ROUND
      on { lastRound } doReturn round
    }
  }

  @Test
  fun `a restored store session of the round's store is kept`() =
    runTest {
      storeStateFlow.value = details(5)
      currentUserFlow.value = ApiResource.Success(userOnRoundAt(5))

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      verify(storeSessionStore).awaitRestored()
      verify(storesRepository, never()).getStoreDetails(any(), any())
      verify(storeSessionStore, never()).setStore(any())
      job.cancel()
    }

  @Test
  fun `a saved store session of another store is refilled from the cache`() =
    runTest {
      storeStateFlow.value = details(9)
      currentUserFlow.value = ApiResource.Success(userOnRoundAt(5))
      whenever(storesRepository.getStoreDetails(5)).thenReturn(ApiResource.Success(details(5)))

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      verify(storeSessionStore).setStore(details(5))
      job.cancel()
    }

  @Test
  fun `an empty store session is refilled from the cache once the restore is over`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(userOnRoundAt(5))
      whenever(storesRepository.getStoreDetails(5)).thenReturn(ApiResource.Success(details(5)))

      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect {} }
      advanceUntilIdle()

      val order = inOrder(storeSessionStore)
      order.verify(storeSessionStore).awaitRestored()
      order.verify(storeSessionStore).setStore(details(5))
      job.cancel()
    }
}
