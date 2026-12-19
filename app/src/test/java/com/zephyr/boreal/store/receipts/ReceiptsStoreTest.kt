package com.zephyr.boreal.store.receipts

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.zephyr.boreal.data.local.record.ReceiptDao
import com.zephyr.boreal.data.local.record.ReceiptEntity
import com.zephyr.boreal.data.mapper.toDomain
import com.zephyr.boreal.data.mapper.toEntity
import com.zephyr.boreal.domain.model.DraftOrder
import com.zephyr.boreal.domain.model.DraftReceipt
import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.ReceiptBuyer
import com.zephyr.boreal.domain.model.ReceiptItem
import com.zephyr.boreal.domain.model.ReceiptVendor
import com.zephyr.boreal.domain.model.TempSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptsStoreTest {
  @TempDir
  lateinit var tempDir: File

  private lateinit var testDispatcher: TestDispatcher
  private lateinit var testScope: TestScope

  @BeforeEach
  fun setUp() {
    testDispatcher = StandardTestDispatcher()
    testScope = TestScope(testDispatcher + Job())
  }

  @AfterEach
  fun tearDown() {
    testScope.cancel()
  }

  private fun createTestDataStore(
    scope: CoroutineScope = testScope,
    fileName: String = "test_receipts_${System.nanoTime()}.preferences_pb",
  ): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
      scope = scope,
      produceFile = { File(tempDir, fileName) },
    )

  private val buyer =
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
    )

  private val vendor =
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
    )

  private fun buildReceiptItem(id: Int) =
    ReceiptItem(
      id = id,
      articleNumber = "ART-$id",
      name = "Item $id",
      quantity = 2.0,
      unitName = "db",
      netPrice = 500.0,
      netAmount = 1000.0,
      vatRate = "27%",
      vatAmount = 270.0,
      grossAmount = 1270.0,
      discountName = null,
      cnCode = "CN001",
      expiresAt = "2026-12-31",
    )

  private fun buildReceipt(id: Int) =
    Receipt(
      id = id,
      companyId = 1,
      companyCode = "BOR",
      partnerId = 7,
      partnerCode = "P007",
      partnerSiteCode = "S001",
      serialNumber = 100 + id,
      yearCode = 2026,
      cancelSerialNumber = null,
      cancelYearCode = null,
      vendor = vendor,
      buyer = buyer,
      invoiceDate = "2026-07-01",
      fulfillmentDate = "2026-07-09",
      paidDate = "2026-07-09",
      user = null,
      items = listOf(buildReceiptItem(id)),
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

  private fun buildReceiptEntity(id: Int): ReceiptEntity = buildReceipt(id).toEntity()

  @Test
  fun `receipts reflects receiptDao entities mapped to domain`() =
    runTest(testDispatcher) {
      val entity1 = buildReceiptEntity(1)
      val entity2 = buildReceiptEntity(2)
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(listOf(entity1, entity2)))

      val store = ReceiptsStore(receiptDao, createTestDataStore(), testScope)
      // receipts uses WhileSubscribed, so a subscriber is required before .value reflects the DAO.
      testScope.launch { store.receipts.collect() }
      runCurrent()

      assertEquals(listOf(entity1.toDomain(), entity2.toDomain()), store.receipts.value)
    }

  @Test
  fun `the stored receipts are read although no screen collects them`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(listOf(buildReceiptEntity(1))))

      val store = ReceiptsStore(receiptDao, FakeDataStore(), testScope)
      runCurrent()

      assertEquals(listOf(1), store.storedReceipts().map { it.id })
    }

  @Test
  fun `addReceipt inserts the receipt mapped to an entity`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val store = ReceiptsStore(receiptDao, createTestDataStore(), testScope)
      runCurrent()

      val receipt = buildReceipt(id = 42)
      store.addReceipt(receipt)

      val captor = argumentCaptor<ReceiptEntity>()
      verify(receiptDao).insertReceipt(captor.capture())
      assertEquals(receipt.toEntity(), captor.firstValue)
    }

  @Test
  fun `resetReceipts clears receiptDao and the in-memory draft state`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val store = ReceiptsStore(receiptDao, FakeDataStore(), testScope)
      runCurrent()

      store.setCurrentReceipt(DraftReceipt(partnerId = 7))
      store.upsertSelectedItem(itemId = 1, expirationId = 1, quantity = 2.0)
      store.upsertOrderItem(itemId = 1, quantity = 3.0)
      store.setCurrentOrder(DraftOrder(partnerId = 7, orderedAt = "2026-07-01 08:00:00", items = emptyList()))
      store.setOtherItemSelections(mapOf(1 to TempSelection(netPrice = 500.0, quantity = 2, comment = "note")))
      runCurrent()

      assertEquals(7, store.currentReceipt.value?.partnerId)
      assertTrue(store.selectedItems.value.isNotEmpty())
      assertTrue(store.selectedOrderItems.value.isNotEmpty())
      assertEquals(7, store.currentOrder.value?.partnerId)
      assertTrue(store.otherItemSelections.value.isNotEmpty())

      store.resetReceipts()
      runCurrent()

      verify(receiptDao).clearReceipts()
      assertNull(store.currentReceipt.value)
      assertTrue(store.selectedItems.value.isEmpty())
      assertTrue(store.selectedOrderItems.value.isEmpty())
      assertNull(store.currentOrder.value)
      assertTrue(store.otherItemSelections.value.isEmpty())
    }

  @Test
  fun `resetSellFlowDraft clears the in-memory draft but not receiptDao`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val store = ReceiptsStore(receiptDao, FakeDataStore(), testScope)
      runCurrent()

      store.setCurrentReceipt(DraftReceipt(partnerId = 7))
      store.upsertSelectedItem(itemId = 1, expirationId = 1, quantity = 2.0)
      store.upsertOrderItem(itemId = 1, quantity = 3.0)
      store.setCurrentOrder(DraftOrder(partnerId = 7, orderedAt = "2026-07-01 08:00:00", items = emptyList()))
      store.setOtherItemSelections(mapOf(1 to TempSelection(netPrice = 500.0, quantity = 2, comment = "note")))
      runCurrent()

      store.resetSellFlowDraft()
      runCurrent()

      verify(receiptDao, never()).clearReceipts()
      assertNull(store.currentReceipt.value)
      assertTrue(store.selectedItems.value.isEmpty())
      assertTrue(store.selectedOrderItems.value.isEmpty())
      assertNull(store.currentOrder.value)
      assertTrue(store.otherItemSelections.value.isEmpty())
    }

  @Test
  fun `resetSellFlowDraft clears the persisted draft, not just memory`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val sharedDataStore = FakeDataStore()

      val firstStore = ReceiptsStore(receiptDao, sharedDataStore, testScope)
      runCurrent()
      firstStore.setCurrentReceipt(DraftReceipt(partnerId = 9))
      runCurrent()

      firstStore.resetSellFlowDraft()
      runCurrent()

      val secondStore = ReceiptsStore(receiptDao, sharedDataStore, testScope)
      runCurrent()

      assertNull(secondStore.currentReceipt.value)
    }

  @Test
  fun `draft receipt, order, and selections survive a fresh store instance backed by the same DataStore`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val sharedDataStore = FakeDataStore()

      val firstStore = ReceiptsStore(receiptDao, sharedDataStore, testScope)
      runCurrent()
      firstStore.setCurrentReceipt(DraftReceipt(partnerId = 9))
      firstStore.upsertSelectedItem(itemId = 1, expirationId = 1, quantity = 4.0)
      firstStore.upsertOrderItem(itemId = 2, quantity = 5.0)
      firstStore.setCurrentOrder(DraftOrder(partnerId = 9, orderedAt = "2026-07-01 08:00:00", items = emptyList()))
      firstStore.setOtherItemSelections(mapOf(3 to TempSelection(netPrice = 800.0, quantity = 1, comment = "note")))
      advanceUntilIdle()

      val secondStore = ReceiptsStore(receiptDao, sharedDataStore, testScope)
      runCurrent()

      assertEquals(9, secondStore.currentReceipt.value?.partnerId)
      assertEquals(mapOf(1 to mapOf(1 to 4.0)), secondStore.selectedItems.value)
      assertEquals(mapOf(2 to 5.0), secondStore.selectedOrderItems.value)
      assertEquals(9, secondStore.currentOrder.value?.partnerId)
      assertEquals(
        mapOf(3 to TempSelection(netPrice = 800.0, quantity = 1, comment = "note")),
        secondStore.otherItemSelections.value,
      )
    }

  @Test
  fun `an edited email survives a fresh store instance`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val sharedDataStore = FakeDataStore()

      val firstStore = ReceiptsStore(receiptDao, sharedDataStore, testScope)
      runCurrent()
      firstStore.setCurrentReceipt(DraftReceipt(partnerId = 9, email = "shop@example.hu"))
      firstStore.updateCurrentReceipt { it.copy(email = "billing@example.hu") }
      advanceUntilIdle()

      val secondStore = ReceiptsStore(receiptDao, sharedDataStore, testScope)
      runCurrent()

      assertEquals("billing@example.hu", secondStore.currentReceipt.value?.email)
    }

  @Test
  fun `resetReceipts clears the persisted draft, not just memory`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val sharedDataStore = FakeDataStore()

      val firstStore = ReceiptsStore(receiptDao, sharedDataStore, testScope)
      runCurrent()
      firstStore.setCurrentReceipt(DraftReceipt(partnerId = 9))
      runCurrent()

      firstStore.resetReceipts()
      runCurrent()

      val secondStore = ReceiptsStore(receiptDao, sharedDataStore, testScope)
      runCurrent()

      assertNull(secondStore.currentReceipt.value)
    }

  @Test
  fun `a draft stored with an invoice type is still restored`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val oldDataStore = FakeDataStore()
      oldDataStore.edit {
        it[stringPreferencesKey("draft_sell_flow_state")] =
          """{"currentReceipt":{"partnerId":9,"paymentDays":8,"invoiceType":"PAPER"}}"""
      }

      val store = ReceiptsStore(receiptDao, oldDataStore, testScope)
      runCurrent()

      assertEquals(9, store.currentReceipt.value?.partnerId)
      assertEquals(8, store.currentReceipt.value?.paymentDays)
    }

  @Test
  fun `a corrupt persisted blob falls back to an empty draft instead of crashing`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val corruptDataStore = FakeDataStore()
      corruptDataStore.edit { it[stringPreferencesKey("draft_sell_flow_state")] = "not valid json" }

      val store = ReceiptsStore(receiptDao, corruptDataStore, testScope)
      runCurrent()

      assertNull(store.currentReceipt.value)
      assertTrue(store.selectedItems.value.isEmpty())
    }

  @Test
  fun `a burst of draft mutations persists once, with the last snapshot`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val dataStore = FakeDataStore()
      val store = ReceiptsStore(receiptDao, dataStore, testScope)
      runCurrent()

      repeat(5) { i -> store.upsertSelectedItem(itemId = 1, expirationId = 1, quantity = (i + 1).toDouble()) }
      // Nothing has been written yet: the debounce window hasn't elapsed.
      assertEquals(0, dataStore.writeCount)

      advanceUntilIdle()

      assertEquals(1, dataStore.writeCount)
      assertEquals(mapOf(1 to mapOf(1 to 5.0)), store.selectedItems.value)
    }

  @Test
  fun `resetSellFlowDraft is not overtaken by a stale in-flight debounced write`() =
    runTest(testDispatcher) {
      val receiptDao: ReceiptDao = mock()
      whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
      val dataStore = FakeDataStore()
      val store = ReceiptsStore(receiptDao, dataStore, testScope)
      runCurrent()

      store.setCurrentReceipt(DraftReceipt(partnerId = 9))
      // The debounced write for the mutation above is still pending when the reset happens.
      store.resetSellFlowDraft()
      advanceUntilIdle()

      val secondStore = ReceiptsStore(receiptDao, dataStore, testScope)
      runCurrent()

      assertNull(secondStore.currentReceipt.value)
    }

  private fun TestScope.createStore(dataStore: DataStore<Preferences> = FakeDataStore()): ReceiptsStore {
    val receiptDao: ReceiptDao = mock()
    whenever(receiptDao.getAllReceipts()).thenReturn(flowOf(emptyList()))
    return ReceiptsStore(receiptDao, dataStore, testScope).also { runCurrent() }
  }

  @Test
  fun `beginSubmission gives the sale a key and marks the outcome unknown`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.setCurrentReceipt(DraftReceipt(partnerId = 9))

      val key = store.beginSubmission()

      assertTrue(key.isNotBlank())
      assertEquals(key, store.currentReceipt.value?.idempotencyKey)
      assertTrue(store.currentReceipt.value?.isCreateOutcomeUnknown == true)
    }

  @Test
  fun `beginSubmission keeps the key of a sale that was sent before`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.setCurrentReceipt(DraftReceipt(partnerId = 9))

      val first = store.beginSubmission()
      val second = store.beginSubmission()

      assertEquals(first, second)
    }

  @Test
  fun `the key and the unknown outcome are on disk when beginSubmission returns`() =
    runTest(testDispatcher) {
      val sharedDataStore = FakeDataStore()
      val firstStore = createStore(sharedDataStore)
      firstStore.setCurrentReceipt(DraftReceipt(partnerId = 9))

      val key = firstStore.beginSubmission()
      // No time passes: the debounced write has not run, so this is what the submission itself wrote.
      val secondStore = createStore(sharedDataStore)

      assertEquals(key, secondStore.currentReceipt.value?.idempotencyKey)
      assertTrue(secondStore.currentReceipt.value?.isCreateOutcomeUnknown == true)
    }

  @Test
  fun `a sale with an unknown outcome cannot be edited`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.setCurrentReceipt(DraftReceipt(partnerId = 9, email = "shop@example.hu"))
      store.upsertSelectedItem(itemId = 1, expirationId = 1, quantity = 2.0)
      store.beginSubmission()

      store.updateCurrentReceipt { it.copy(email = "other@example.hu") }
      store.upsertSelectedItem(itemId = 1, expirationId = 1, quantity = null)

      assertEquals("shop@example.hu", store.currentReceipt.value?.email)
      assertEquals(mapOf(1 to mapOf(1 to 2.0)), store.selectedItems.value)
    }

  @Test
  fun `confirmSubmission ends the unknown outcome and keeps it ended after a restart`() =
    runTest(testDispatcher) {
      val sharedDataStore = FakeDataStore()
      val store = createStore(sharedDataStore)
      store.setCurrentReceipt(DraftReceipt(partnerId = 9))
      store.beginSubmission()

      store.confirmSubmission()
      val restarted = createStore(sharedDataStore)

      assertFalse(store.currentReceipt.value?.isCreateOutcomeUnknown == true)
      assertFalse(restarted.currentReceipt.value?.isCreateOutcomeUnknown == true)
    }

  @Test
  fun `rejectSubmission frees the sale for edits and gives its next send a new key`() =
    runTest(testDispatcher) {
      val sharedDataStore = FakeDataStore()
      val store = createStore(sharedDataStore)
      store.setCurrentReceipt(DraftReceipt(partnerId = 9, email = "shop@example.hu"))
      val rejectedKey = store.beginSubmission()

      store.rejectSubmission()
      store.updateCurrentReceipt { it.copy(email = "other@example.hu") }
      val restarted = createStore(sharedDataStore)
      val nextKey = store.beginSubmission()

      assertEquals("other@example.hu", store.currentReceipt.value?.email)
      assertNotEquals(rejectedKey, nextKey)
      assertNull(restarted.currentReceipt.value?.idempotencyKey)
    }

  @Test
  fun `a new sale does not carry the key of the previous one`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.setCurrentReceipt(DraftReceipt(partnerId = 9))
      val firstKey = store.beginSubmission()
      store.confirmSubmission()
      store.resetSellFlowDraft()

      store.setCurrentReceipt(DraftReceipt(partnerId = 9))

      assertNotEquals(firstKey, store.beginSubmission())
    }
}
