package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.data.local.record.ReceiptDao
import com.zephyr.boreal.data.local.record.ReceiptEntity
import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.ItemsRepository
import com.zephyr.boreal.data.repository.UserRepository
import com.zephyr.boreal.domain.model.DraftReceipt
import com.zephyr.boreal.domain.model.DraftReceiptItem
import com.zephyr.boreal.domain.model.InvoiceType
import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.ReceiptBuyer
import com.zephyr.boreal.domain.model.ReceiptVendor
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.receipts.FakeDataStore
import com.zephyr.boreal.store.receipts.ReceiptsStore
import com.zephyr.boreal.store.store.StoreSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

private const val STORED_SERIAL_NUMBER = 100
private const val FIRST_SERIAL_NUMBER = 100

/**
 * Abandoning a sale must not touch the receipts already made in the round. The view model tests
 * mock [ReceiptsStore], so only a real store can show what is left behind.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AbandonSaleKeepsReceiptsTest {
  private class InMemoryReceiptDao : ReceiptDao {
    private val receipts = MutableStateFlow<List<ReceiptEntity>>(emptyList())

    val stored: List<ReceiptEntity> get() = receipts.value

    override fun getAllReceipts(): Flow<List<ReceiptEntity>> = receipts

    override fun findBySerialNumber(serialNumber: Int): Flow<ReceiptEntity?> =
      receipts.map { all -> all.find { it.serialNumber == serialNumber } }

    override suspend fun getMaxAdhocPartnerId(): Int? =
      receipts.value.filter { it.partnerCode.isEmpty() }.maxOfOrNull { it.partnerId }

    override suspend fun getMaxSerialNumber(): Int? = receipts.value.maxOfOrNull { it.serialNumber }

    override suspend fun insertReceipt(receipt: ReceiptEntity) {
      receipts.update { it + receipt }
    }

    override suspend fun clearReceipts() {
      receipts.value = emptyList()
    }

    override suspend fun updatePrintedState(
      id: Int,
      isPrinted: Boolean,
    ) = Unit
  }

  private val testDispatcher = UnconfinedTestDispatcher()
  private val storeScope = TestScope(testDispatcher)
  private val receiptDao = InMemoryReceiptDao()
  private val userRepository: UserRepository = mock()
  private val storeSessionStore: StoreSessionStore = mock()
  private val itemsRepository: ItemsRepository = mock()
  private val connectivityObserver: ConnectivityObserver = mock()
  private lateinit var receiptsStore: ReceiptsStore

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    whenever(userRepository.getCurrentUser()).thenReturn(MutableStateFlow(ApiResource.Success(null)))
    whenever(storeSessionStore.selectedStoreCurrentState).thenReturn(MutableStateFlow(null))
    whenever(itemsRepository.getItems()).thenReturn(MutableStateFlow(ApiResource.Success(emptyList())))
    whenever(connectivityObserver.isInternetReachable).thenReturn(MutableStateFlow(true))
    receiptsStore = ReceiptsStore(receiptDao, FakeDataStore(), storeScope)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** One receipt already made in this round, and a second sale in progress. */
  private suspend fun sellOnceAndStartAnotherSale() {
    receiptsStore.addReceipt(buildReceipt())
    receiptsStore.setCurrentReceipt(DraftReceipt(partnerId = 7, items = listOf(buildDraftItem())))
    receiptsStore.upsertSelectedItem(itemId = 1, expirationId = 1, quantity = 2.0)
  }

  private suspend fun assertOnlyTheDraftIsGone() {
    assertEquals(listOf(STORED_SERIAL_NUMBER), receiptDao.stored.map { it.serialNumber })
    assertNull(receiptsStore.currentReceipt.value)
    assertTrue(receiptsStore.selectedItems.value.isEmpty())
    assertEquals(STORED_SERIAL_NUMBER + 1, receiptsStore.nextAvailableSerialNumber(FIRST_SERIAL_NUMBER))
  }

  private fun createReviewItemsViewModel() =
    ReviewItemsViewModel(
      receiptsStore = receiptsStore,
      receiptsRepository = mock(),
      userRepository = userRepository,
      storeSessionStore = storeSessionStore,
      connectivityObserver = connectivityObserver,
    )

  @Test
  fun `cancelling a sale on the review screen keeps the round's receipts`() =
    runTest(testDispatcher) {
      sellOnceAndStartAnotherSale()

      createReviewItemsViewModel().cancelReceipt(onNavigateHome = {})
      advanceUntilIdle()

      assertOnlyTheDraftIsGone()
    }

  @Test
  fun `removing the last item of a sale keeps the round's receipts`() =
    runTest(testDispatcher) {
      sellOnceAndStartAnotherSale()

      createReviewItemsViewModel().removeItem(id = 1, expirationId = 1, onNavigateHome = {})
      advanceUntilIdle()

      assertOnlyTheDraftIsGone()
    }

  @Test
  fun `leaving item selection keeps the round's receipts`() =
    runTest(testDispatcher) {
      sellOnceAndStartAnotherSale()
      val viewModel =
        SelectItemsViewModel(itemsRepository, storeSessionStore, receiptsStore, userRepository, mock())

      viewModel.resetSellFlowDraft()
      advanceUntilIdle()

      assertOnlyTheDraftIsGone()
    }

  private fun buildDraftItem() =
    DraftReceiptItem(
      id = 1,
      articleNumber = "ART-1",
      name = "Item 1",
      quantity = 2.0,
      unitName = "db",
      netPrice = 500.0,
      netAmount = 1000.0,
      vatRate = "27",
      vatAmount = 270.0,
      grossAmount = 1270.0,
      discountName = null,
      expirationId = 1,
      cnCode = "CN001",
      expiresAt = "202612",
    )

  private fun buildReceipt(): Receipt =
    Receipt(
      id = 1,
      companyId = 1,
      companyCode = "BOR",
      partnerId = 7,
      partnerCode = "P007",
      partnerSiteCode = "S001",
      serialNumber = STORED_SERIAL_NUMBER,
      yearCode = 2026,
      cancelSerialNumber = null,
      cancelYearCode = null,
      vendor =
        ReceiptVendor(
          name = "Boreal Kft.",
          country = "HU",
          postalCode = "1000",
          city = "Budapest",
          address = "Fő utca 1.",
          felir = "FELIR1",
          iban = "HU00",
          bankAccount = "11111111",
          vatNumber = "12345678-1-42",
        ),
      buyer =
        ReceiptBuyer(
          id = 7,
          name = "Partner Ltd.",
          country = "HU",
          postalCode = "2000",
          city = "Szentendre",
          address = "Kossuth utca 2.",
          deliveryName = "Partner Ltd.",
          deliveryCountry = "HU",
          deliveryPostalCode = "2000",
          deliveryCity = "Szentendre",
          deliveryAddress = "Kossuth utca 2.",
          iban = null,
          bankAccount = null,
          vatNumber = "87654321-1-13",
        ),
      invoiceDate = "2026-07-01",
      fulfillmentDate = "2026-07-09",
      invoiceType = InvoiceType.PAPER,
      paidDate = "2026-07-09",
      user = null,
      items = emptyList(),
      otherItems = emptyList(),
      quantity = 2.0,
      netAmount = 1000.0,
      vatAmount = 270.0,
      grossAmount = 1270.0,
      vatAmounts = emptyList(),
      roundAmount = 0.0,
      roundedAmount = 1270.0,
      lastDownloadedAt = null,
      createdAt = "2026-07-01T00:00:00Z",
      updatedAt = "2026-07-01T00:00:00Z",
    )
}
