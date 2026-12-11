package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.api.dto.request.SaveSelectedItemsRequestDto
import com.zephyr.boreal.data.repository.ItemsRepository
import com.zephyr.boreal.data.repository.LoadResult
import com.zephyr.boreal.domain.model.LoadConflict
import com.zephyr.boreal.domain.model.LoadConflictLine
import com.zephyr.boreal.domain.model.LoadConflictNotice
import com.zephyr.boreal.domain.model.LoadStoreRole
import com.zephyr.boreal.domain.model.StorageListItem
import com.zephyr.boreal.domain.model.StoreDetails
import com.zephyr.boreal.domain.model.StoreDetailsExpiration
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.receipts.FakeDataStore
import com.zephyr.boreal.store.store.StorageSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

private fun store(
  id: Int,
  quantity: Double,
) = StoreDetails(
  id = id,
  name = "Store $id",
  code = "S$id",
  type = "S",
  state = "L",
  createdAt = "",
  updatedAt = "",
  expirations = listOf(StoreDetailsExpiration(1, "ART1", 11, "202701", quantity)),
)

private val row =
  StorageListItem(
    itemId = 1,
    expirationId = 11,
    articleNumber = "ART1",
    name = "Dió",
    expiresAt = "202701",
    itemBarcode = "",
    expirationBarcode = "",
    unitName = "db",
    primaryStoreQuantity = 10.0,
    originalQuantity = 3.0,
    quantityChange = 8,
  )

/** Sending a load, with the real session store: the idempotency key and the frozen counts. */
@OptIn(ExperimentalCoroutinesApi::class)
class StorageSubmissionTest {
  private val testDispatcher = StandardTestDispatcher()
  private val storeScope = TestScope(testDispatcher)
  private val dataStore = FakeDataStore()
  private val itemsRepository: ItemsRepository = mock()
  private val connectivityObserver: ConnectivityObserver = mock()

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    whenever(connectivityObserver.isInternetReachable).thenReturn(MutableStateFlow(true))
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun TestScope.session(): StorageSessionStore {
    val session = StorageSessionStore(dataStore, storeScope.backgroundScope)
    runCurrent()
    return session
  }

  private fun TestScope.sessionWithChanges() =
    session().also {
      it.setStores(primary = store(id = 1, quantity = 10.0), selected = store(id = 5, quantity = 3.0))
      it.setStorageListItems(listOf(row))
    }

  private fun TestScope.viewModel(session: StorageSessionStore): ReviewStorageChangesViewModel {
    val viewModel = ReviewStorageChangesViewModel(itemsRepository, session, connectivityObserver)
    backgroundScope.launch { viewModel.uiState.collect() }
    advanceUntilIdle()
    return viewModel
  }

  private fun TestScope.send(
    viewModel: ReviewStorageChangesViewModel,
    onConflict: () -> Unit = {},
  ) {
    viewModel.confirmSend(onSaved = {}, onConflict = onConflict)
    advanceUntilIdle()
  }

  private suspend fun sentKeys(times: Int): List<String> {
    val captor = argumentCaptor<SaveSelectedItemsRequestDto>()
    verify(itemsRepository, times(times)).saveSelectedItems(captor.capture())
    return captor.allValues.map { it.data.idempotencyKey }
  }

  @Test
  fun `the key is stored before the load is sent`() =
    runTest(testDispatcher) {
      val session = sessionWithChanges()
      var storedKeyAtSend: String? = null
      whenever(itemsRepository.saveSelectedItems(any())).thenAnswer {
        // A second store reads only what is on disk: what a restarted process would see.
        storedKeyAtSend = session().idempotencyKey.value
        LoadResult.Unknown
      }

      send(viewModel(session))

      assertEquals(sentKeys(times = 1).single(), storedKeyAtSend)
    }

  @Test
  fun `after an unknown outcome the counts are frozen and the same key is sent again`() =
    runTest(testDispatcher) {
      val session = sessionWithChanges()
      whenever(itemsRepository.saveSelectedItems(any())).thenReturn(LoadResult.Unknown)
      send(viewModel(session))

      val restarted = session()
      restarted.updateQuantityChange(itemId = 1, expirationId = 11, quantityChange = 1)
      val viewModel = viewModel(restarted)

      assertEquals(
        8,
        restarted.storageListItems.value
          ?.single()
          ?.quantityChange,
      )
      assertTrue(viewModel.uiState.value.isOutcomeUnknown)
      send(viewModel)
      val keys = sentKeys(times = 2)
      assertEquals(keys[0], keys[1])
    }

  @Test
  fun `a saved load drops the key`() =
    runTest(testDispatcher) {
      val session = sessionWithChanges()
      whenever(itemsRepository.saveSelectedItems(any())).thenReturn(LoadResult.Saved(null))

      send(viewModel(session))

      assertNull(session.idempotencyKey.value)
      assertTrue(session.isStorageSavedToApi.value)
    }

  @Test
  fun `a rejected load unfreezes the counts`() =
    runTest(testDispatcher) {
      val session = sessionWithChanges()
      whenever(itemsRepository.saveSelectedItems(any())).thenReturn(LoadResult.Rejected)
      val viewModel = viewModel(session)

      send(viewModel)
      session.updateQuantityChange(itemId = 1, expirationId = 11, quantityChange = 1)

      assertTrue(viewModel.uiState.value.isError)
      assertFalse(viewModel.uiState.value.isOutcomeUnknown)
      assertEquals(
        1,
        session.storageListItems.value
          ?.single()
          ?.quantityChange,
      )
    }

  @Test
  fun `a conflict replaces the load-start stock, re-clamps the change and takes a new key`() =
    runTest(testDispatcher) {
      val session = sessionWithChanges()
      val conflict =
        LoadConflict(
          lines = listOf(LoadConflictLine(11, LoadStoreRole.PRIMARY, available = 2, requested = 8)),
          primaryStore = store(id = 1, quantity = 2.0),
          driverStore = store(id = 5, quantity = 4.0),
        )
      whenever(itemsRepository.saveSelectedItems(any())).thenReturn(LoadResult.Conflict(conflict), LoadResult.Unknown)
      val viewModel = viewModel(session)
      var conflictShown = false

      send(viewModel, onConflict = { conflictShown = true })

      assertTrue(conflictShown)
      assertEquals(
        row.copy(primaryStoreQuantity = 2.0, originalQuantity = 4.0, quantityChange = 2),
        session.storageListItems.value?.single(),
      )
      assertEquals(conflict.primaryStore, session.primaryStoreDetails.value)
      assertEquals(conflict.driverStore, session.selectedStoreInitialState.value)
      assertEquals(
        listOf(LoadConflictNotice("Dió", "202701", LoadStoreRole.PRIMARY, available = 2, requested = 8)),
        session.conflicts.value,
      )
      assertNull(session.idempotencyKey.value)

      send(viewModel)

      val keys = sentKeys(times = 2)
      assertNotEquals(keys[0], keys[1])
      assertNotNull(session.idempotencyKey.value)
      assertTrue(session.conflicts.value.isEmpty())
    }
}
