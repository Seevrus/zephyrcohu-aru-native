package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.ItemsRepository
import com.zephyr.boreal.data.repository.StoresRepository
import com.zephyr.boreal.data.repository.UserRepository
import com.zephyr.boreal.domain.model.Expiration
import com.zephyr.boreal.domain.model.Item
import com.zephyr.boreal.domain.model.StorageListItem
import com.zephyr.boreal.domain.model.StoreDetails
import com.zephyr.boreal.domain.model.StoreDetailsExpiration
import com.zephyr.boreal.store.store.StorageSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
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
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

private fun item(
  id: Int,
  articleNumber: String = "ART$id",
  name: String = "Item $id",
  barcode: String? = "ITEMBC$id",
  expirations: List<Expiration> = emptyList(),
): Item =
  Item(
    id = id,
    articleNumber = articleNumber,
    name = name,
    shortName = name,
    unitName = "db",
    vatRate = "AJT",
    netPrice = 100.0,
    cnCode = "",
    barcode = barcode,
    productCatalogCode = "",
    expirations = expirations,
    createdAt = "",
    updatedAt = "",
  )

private fun expiration(
  id: Int,
  expiresAt: String = "260101 00:00:00",
  barcode: String? = "EXPBC$id",
): Expiration = Expiration(id = id, barcode = barcode, expiresAt = expiresAt, createdAt = "", updatedAt = "")

private fun storeDetails(expirations: List<StoreDetailsExpiration>): StoreDetails =
  StoreDetails(
    id = 1,
    name = "Store",
    code = "S",
    type = "SECONDARY",
    state = "IDLE",
    createdAt = "",
    updatedAt = "",
    expirations = expirations,
  )

private fun storeExpiration(
  itemId: Int,
  expirationId: Int,
  quantity: Double,
): StoreDetailsExpiration =
  StoreDetailsExpiration(
    itemId = itemId,
    articleNumber = "ART$itemId",
    expirationId = expirationId,
    expiresAt = "260101",
    quantity = quantity,
  )

@OptIn(ExperimentalCoroutinesApi::class)
class SelectItemsFromStoreViewModelTest {
  private val itemsRepository: ItemsRepository = mock()
  private val storesRepository: StoresRepository = mock()
  private val storageSessionStore: StorageSessionStore = mock()
  private val userRepository: UserRepository = mock()

  private val testDispatcher = StandardTestDispatcher()

  private val itemsFlow = MutableStateFlow<ApiResource<List<Item>>>(ApiResource.Loading())
  private val storageListItemsFlow = MutableStateFlow<List<StorageListItem>?>(null)
  private val primaryStoreDetailsFlow = MutableStateFlow<StoreDetails?>(null)
  private val selectedStoreInitialStateFlow = MutableStateFlow<StoreDetails?>(null)

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    whenever(itemsRepository.getItems()).thenReturn(itemsFlow)
    whenever(storageSessionStore.storageListItems).thenReturn(storageListItemsFlow)
    whenever(storageSessionStore.conflicts).thenReturn(MutableStateFlow(emptyList()))
    whenever(storageSessionStore.primaryStoreDetails).thenReturn(primaryStoreDetailsFlow)
    whenever(storageSessionStore.selectedStoreInitialState).thenReturn(selectedStoreInitialStateFlow)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel(): SelectItemsFromStoreViewModel =
    SelectItemsFromStoreViewModel(itemsRepository, storesRepository, storageSessionStore, userRepository)

  @Test
  fun `builds the working list from items, primary and selected-initial stock`() =
    runTest {
      val exp1 = expiration(id = 11)
      val exp2 = expiration(id = 12)
      primaryStoreDetailsFlow.value =
        storeDetails(listOf(storeExpiration(itemId = 1, expirationId = 11, quantity = 50.0)))
      selectedStoreInitialStateFlow.value =
        storeDetails(listOf(storeExpiration(itemId = 1, expirationId = 11, quantity = 3.0)))
      itemsFlow.value = ApiResource.Success(listOf(item(id = 1, expirations = listOf(exp1, exp2))))

      createViewModel()
      advanceUntilIdle()

      val captor = argumentCaptor<List<StorageListItem>>()
      verify(storageSessionStore).setStorageListItems(captor.capture())

      val built = captor.firstValue
      assertEquals(2, built.size)

      val row1 = built.first { it.expirationId == 11 }
      assertEquals(50.0, row1.primaryStoreQuantity)
      assertEquals(3.0, row1.originalQuantity)
      assertNull(row1.quantityChange)

      val row2 = built.first { it.expirationId == 12 }
      assertNull(row2.primaryStoreQuantity)
      assertNull(row2.originalQuantity)
    }

  @Test
  fun `resumes an existing session working list without rebuilding`() =
    runTest {
      storageListItemsFlow.value =
        listOf(
          StorageListItem(
            itemId = 1,
            expirationId = 11,
            articleNumber = "ART1",
            name = "Item 1",
            expiresAt = "260101",
            itemBarcode = "",
            expirationBarcode = "",
            unitName = "db",
            primaryStoreQuantity = 5.0,
            originalQuantity = 2.0,
            quantityChange = 1,
          ),
        )

      createViewModel()
      advanceUntilIdle()

      verifyNoInteractions(itemsRepository)
      verify(storageSessionStore, never()).setStorageListItems(any())
    }

  private fun row(
    itemId: Int,
    expirationId: Int,
    name: String,
    expiresAt: String = "202701",
    own: Double? = 1.0,
    change: Int? = null,
  ) = StorageListItem(
    itemId = itemId,
    expirationId = expirationId,
    articleNumber = "ART$itemId",
    name = name,
    expiresAt = expiresAt,
    itemBarcode = "ITEMBC$itemId",
    expirationBarcode = "EXPBC$expirationId",
    unitName = "db",
    primaryStoreQuantity = null,
    originalQuantity = own,
    quantityChange = change,
  )

  private fun articlesOf(
    items: List<StorageListItem>,
    query: String = "",
  ) = SelectItemsFromStoreUiState(items = items, searchQuery = query).articles

  @Test
  fun `rows are grouped into articles sorted by name, with expirations by date`() {
    val items =
      listOf(
        row(itemId = 2, expirationId = 22, name = "Beta", expiresAt = "202703"),
        row(itemId = 1, expirationId = 11, name = "Alpha"),
        row(itemId = 2, expirationId = 21, name = "Beta", expiresAt = "202702"),
      )

    val articles = articlesOf(items)

    assertEquals(listOf("Alpha", "Beta"), articles.map { it.name })
    assertEquals("ART2", articles.last().articleNumber)
    assertEquals(listOf(21, 22), articles.last().expirations.map { it.expirationId })
  }

  @Test
  fun `an article sums its own stock and its pending changes`() {
    fun article(vararg changes: Int?) =
      articlesOf(
        changes.mapIndexed { index, change ->
          row(itemId = 1, expirationId = index, name = "Alpha", own = 4.0, change = change)
        },
      ).single()

    assertEquals(8, article(null, null).ownQuantity)
    assertNull(article(null, null).netChange)
    assertEquals(3, article(5, -2).netChange)
    assertEquals(0, article(2, -2).netChange)
  }

  @Test
  fun `a match on any expiration shows the whole article`() {
    val items =
      listOf(
        row(itemId = 1, expirationId = 11, name = "Alpha", expiresAt = "202601"),
        row(itemId = 1, expirationId = 12, name = "Alpha", expiresAt = "202602"),
        row(itemId = 2, expirationId = 21, name = "Beta", expiresAt = "202603"),
      )

    fun found(query: String) = articlesOf(items, query).map { it.name to it.expirations.size }

    assertEquals(listOf("Alpha" to 2), found("alp"))
    assertEquals(listOf("Alpha" to 2), found("202602"))
    assertEquals(listOf("Beta" to 1), found("ITEMBC2"))
    assertEquals(listOf("Alpha" to 2), found("EXPBC12"))
    // The joined code, as matched when selling
    assertEquals(listOf("Alpha" to 2), found("ITEMBC1EXPBC12"))
    assertEquals(emptyList<Pair<String, Int>>(), found("ITEMBC1EXPBC21"))
  }

  @Test
  fun `a scanned code fills the search and expands the matching article`() =
    runTest {
      storageListItemsFlow.value =
        listOf(row(itemId = 1, expirationId = 11, name = "Alpha"), row(itemId = 2, expirationId = 21, name = "Beta"))
      val viewModel = createViewModel()
      val job = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      viewModel.onBarcodeScanned("ITEMBC2EXPBC21")
      advanceUntilIdle()

      assertEquals("ITEMBC2EXPBC21", viewModel.uiState.value.searchQuery)
      assertEquals(setOf(2), viewModel.uiState.value.expandedItemIds)
      job.cancel()
    }

  @Test
  fun `isAnyItemChanged is true once any row has a quantityChange`() {
    val unchanged = StorageListItem(1, 11, "A1", "Alpha", "260101", "", "", "db", null, null)
    val changed = unchanged.copy(itemId = 2, expirationId = 12, quantityChange = 3)

    assertFalse(SelectItemsFromStoreUiState(items = listOf(unchanged)).isAnyItemChanged)
    assertTrue(SelectItemsFromStoreUiState(items = listOf(unchanged, changed)).isAnyItemChanged)
  }

  @Test
  fun `resolveQuantityChange parses the typed text and clears on nothing to change`() {
    fun resolve(text: String) = resolveQuantityChange(text, ownQuantity = 10.0, primaryQuantity = 5.0)

    assertEquals(3, resolve("3"))
    assertEquals(3, resolve("3,7"))
    assertEquals(-3, resolve("-2,5"))
    assertNull(resolve(""))
    assertNull(resolve("0"))
    assertNull(resolve("abc"))
    assertEquals(-10, resolve("-10"))
    assertEquals(5, resolve("1000"))
  }

  @Test
  fun `requestAbandon with changes shows confirmation and does not unlock yet`() =
    runTest {
      storageListItemsFlow.value =
        listOf(StorageListItem(1, 11, "A1", "Alpha", "260101", "", "", "db", null, null, quantityChange = 1))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      var onAbandonedCalled = false
      viewModel.requestAbandon { onAbandonedCalled = true }
      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.showAbandonConfirm)
      verifyNoInteractions(storesRepository)
      assertFalse(onAbandonedCalled)
      uiStateJob.cancel()
    }

  @Test
  fun `requestAbandon without changes unlocks and navigates immediately`() =
    runTest {
      storageListItemsFlow.value =
        listOf(StorageListItem(1, 11, "A1", "Alpha", "260101", "", "", "db", null, null))
      whenever(storesRepository.deselectStore()).thenReturn(ApiResource.Success(Unit))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      var onAbandonedCalled = false
      viewModel.requestAbandon { onAbandonedCalled = true }
      advanceUntilIdle()

      verify(storesRepository).deselectStore()
      verify(userRepository).refreshCurrentUser()
      verify(storageSessionStore).clearStores()
      assertTrue(onAbandonedCalled)
      assertFalse(viewModel.uiState.value.showAbandonConfirm)
      uiStateJob.cancel()
    }

  @Test
  fun `confirmAbandon unlocks, clears the session and navigates even if unlock fails`() =
    runTest {
      storageListItemsFlow.value =
        listOf(StorageListItem(1, 11, "A1", "Alpha", "260101", "", "", "db", null, null, quantityChange = 1))
      whenever(storesRepository.deselectStore()).thenReturn(ApiResource.Error("offline"))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      var onAbandonedCalled = false
      viewModel.confirmAbandon { onAbandonedCalled = true }
      advanceUntilIdle()

      verify(storesRepository).deselectStore()
      verify(userRepository).refreshCurrentUser()
      verify(storageSessionStore).clearStores()
      assertTrue(onAbandonedCalled)
      assertFalse(viewModel.uiState.value.showAbandonConfirm)
      uiStateJob.cancel()
    }

  @Test
  fun `dismissAbandonConfirm hides the confirmation without unlocking`() =
    runTest {
      storageListItemsFlow.value =
        listOf(StorageListItem(1, 11, "A1", "Alpha", "260101", "", "", "db", null, null, quantityChange = 1))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceUntilIdle()

      viewModel.requestAbandon {}
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.showAbandonConfirm)

      viewModel.dismissAbandonConfirm()
      advanceUntilIdle()

      assertFalse(viewModel.uiState.value.showAbandonConfirm)
      uiStateJob.cancel()
      verifyNoInteractions(storesRepository)
    }
}
