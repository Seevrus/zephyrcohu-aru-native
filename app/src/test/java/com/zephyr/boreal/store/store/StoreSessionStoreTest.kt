package com.zephyr.boreal.store.store

import androidx.datastore.preferences.core.preferencesOf
import com.zephyr.boreal.domain.model.StoreDetails
import com.zephyr.boreal.domain.model.StoreDetailsExpiration
import com.zephyr.boreal.store.receipts.FakeDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StoreSessionStoreTest {
  private val dataStore = FakeDataStore()
  private val scopes = mutableListOf<CoroutineScope>()

  @AfterEach
  fun tearDown() {
    scopes.forEach { it.cancel() }
  }

  /**
   * The app's scope. Not `backgroundScope`: `advanceUntilIdle` leaves the work of that one
   * undone, and the writes must be finished before a "restart".
   */
  private fun TestScope.appScope(): CoroutineScope =
    CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob()).also { scopes += it }

  private fun details(
    id: Int = 3,
    quantity: Double = 10.0,
  ) = StoreDetails(
    id = id,
    name = "Store $id",
    code = "S$id",
    type = "S",
    state = "R",
    createdAt = "2026-12-17T00:00:00Z",
    updatedAt = "2026-12-17T00:00:00Z",
    expirations =
      listOf(
        StoreDetailsExpiration(
          itemId = 1,
          articleNumber = "AB1",
          expirationId = 11,
          expiresAt = "202706",
          quantity = quantity,
        ),
      ),
  )

  private fun StoreDetails?.quantity() = this?.expirations?.single()?.quantity

  /** What the app does after a process death: a new store object on the same saved data. */
  private suspend fun TestScope.restarted(): StoreSessionStore {
    advanceUntilIdle()
    val store = StoreSessionStore(dataStore, appScope())
    store.awaitRestored()
    return store
  }

  @Test
  fun `a sale survives a restart`() =
    runTest {
      val store = StoreSessionStore(dataStore, appScope())
      store.setStore(details())
      store.sellItems(mapOf(1 to mapOf(11 to 4.0)))

      val restored = restarted()

      assertEquals(6.0, restored.selectedStoreCurrentState.value.quantity())
      assertEquals(10.0, restored.selectedStoreInitialState.value.quantity())
    }

  @Test
  fun `a storno survives a restart`() =
    runTest {
      val store = StoreSessionStore(dataStore, appScope())
      store.setStore(details())
      store.sellItems(mapOf(1 to mapOf(11 to 4.0)))
      store.updateExpirationQuantity(itemId = 1, expirationId = 11, quantityChange = 3.0)

      assertEquals(9.0, restarted().selectedStoreCurrentState.value.quantity())
    }

  @Test
  fun `a new round replaces what was saved`() =
    runTest {
      val store = StoreSessionStore(dataStore, appScope())
      store.setStore(details(id = 3))
      store.sellItems(mapOf(1 to mapOf(11 to 4.0)))
      store.setStore(details(id = 4, quantity = 7.0))

      val restored = restarted()

      assertEquals(4, restored.selectedStoreCurrentState.value?.id)
      assertEquals(7.0, restored.selectedStoreCurrentState.value.quantity())
    }

  @Test
  fun `resetting to the round start is saved`() =
    runTest {
      val store = StoreSessionStore(dataStore, appScope())
      store.setStore(details())
      store.sellItems(mapOf(1 to mapOf(11 to 4.0)))
      store.resetSelectedStoreCurrentState()

      assertEquals(10.0, restarted().selectedStoreCurrentState.value.quantity())
    }

  @Test
  fun `a cleared store stays cleared after a restart`() =
    runTest {
      val store = StoreSessionStore(dataStore, appScope())
      store.setStore(details())
      store.clearStore()

      val restored = restarted()

      assertNull(restored.selectedStoreCurrentState.value)
      assertNull(restored.selectedStoreInitialState.value)
    }

  @Test
  fun `an unreadable saved state counts as none`() =
    runTest {
      val broken = FakeDataStore(preferencesOf(StoreSessionStore.DRAFT_STORE_SESSION_STATE to "{broken"))

      val store = StoreSessionStore(broken, appScope())
      store.awaitRestored()

      assertNull(store.selectedStoreCurrentState.value)
    }

  @Test
  fun `nothing saved is restored as an empty store`() =
    runTest {
      val store = StoreSessionStore(dataStore, appScope())

      store.awaitRestored()

      assertNull(store.selectedStoreCurrentState.value)
    }

  @Test
  fun `a store set before the restore finished is not overwritten by it`() =
    runTest {
      val earlier = StoreSessionStore(dataStore, appScope())
      earlier.setStore(details(id = 3))
      advanceUntilIdle()

      val store = StoreSessionStore(dataStore, appScope())
      store.setStore(details(id = 4, quantity = 7.0))
      store.awaitRestored()

      assertEquals(4, store.selectedStoreCurrentState.value?.id)
    }
}
