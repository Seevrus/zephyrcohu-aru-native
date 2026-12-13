package com.zephyr.boreal.store.user

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.zephyr.boreal.domain.model.SecretKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UserSessionStoreTest {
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

  /** See [com.zephyr.boreal.store.receipts.ReceiptsStoreTest]'s identical fake for the rationale. */
  private class FakeDataStore(
    initial: Preferences = emptyPreferences(),
  ) : DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
      val updated = transform(state.value)
      state.value = updated
      return updated
    }
  }

  private fun createStore(dataStore: FakeDataStore = FakeDataStore()) = UserSessionStore(dataStore, testScope)

  @Test
  fun `isPendingResetAfterPrint defaults to false`() =
    runTest(testDispatcher) {
      val store = createStore()

      assertFalse(store.isPendingResetAfterPrint.first())
    }

  @Test
  fun `setPendingResetAfterPrint persists true`() =
    runTest(testDispatcher) {
      val store = createStore()

      store.setPendingResetAfterPrint(true)

      assertTrue(store.isPendingResetAfterPrint.first())
    }

  @Test
  fun `setPendingResetAfterPrint false clears a previously set flag`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.setPendingResetAfterPrint(true)

      store.setPendingResetAfterPrint(false)

      assertFalse(store.isPendingResetAfterPrint.first())
    }

  @Test
  fun `a new store has no activation`() =
    runTest(testDispatcher) {
      val state = createStore().currentState()

      assertEquals(DeviceRecord(), state.device)
      assertNull(state.storedToken)
    }

  @Test
  fun `an activation request is kept for the next start`() =
    runTest(testDispatcher) {
      val dataStore = FakeDataStore()
      createStore(dataStore).recordActivationRequest(42, "4F2A-91C0-1B3D-77AE", "abc@002")

      val device = createStore(dataStore).currentState().device

      assertEquals(ActivationState.REQUESTED, device.activationState)
      assertEquals(42, device.requestId)
      assertEquals("4F2A-91C0-1B3D-77AE", device.fingerprint)
      assertEquals("abc@002", device.userCode)
    }

  @Test
  fun `activation stores the token and when the server last confirmed the phone`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.recordActivationRequest(42, "4F2A-91C0-1B3D-77AE", "abc@002")

      store.recordActivated(StoredToken("tok", "2026-12-13T19:13:29.000000Z"), "2026-12-12T19:13:29Z")

      val state = store.currentState()
      assertEquals(ActivationState.ACTIVATED, state.device.activationState)
      assertEquals("2026-12-12T19:13:29Z", state.device.lastServerConfirmedAt)
      assertEquals("tok", state.storedToken?.token)
      assertNull(state.device.requestId)
    }

  @Test
  fun `a secret is kept with its verifier`() =
    runTest(testDispatcher) {
      val store = createStore()

      store.recordSecret(SecretKind.PATTERN, "verifier", "salt")

      val device = store.currentState().device
      assertEquals(SecretKind.PATTERN, device.secretKind)
      assertEquals("verifier", device.localVerifier)
      assertEquals("salt", device.verifierSalt)
      assertTrue(device.hasSecret)
    }

  @Test
  fun `deactivate wipes the phone's record but keeps the last user code`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.recordActivationRequest(42, "4F2A-91C0-1B3D-77AE", "abc@002")
      store.recordActivated(StoredToken("tok", null), "2026-12-12T19:13:29Z")
      store.recordSecret(SecretKind.PIN, "verifier", "salt")

      store.deactivate()

      val state = store.currentState()
      assertNull(state.storedToken)
      assertEquals(DeviceRecord(userCode = "abc@002"), state.device)
    }

  @Test
  fun `a new secret forgets the wrong entries`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.recordFailedAttempt(7, "2026-12-13T08:05:00Z")
      store.requireOnlineUnlock()

      store.recordSecret(SecretKind.PIN, "value", "salt")

      val device = store.currentState().device
      assertEquals(0, device.failedLocalAttempts)
      assertNull(device.nextAttemptAt)
      assertFalse(device.requiresOnlineUnlock)
    }

  @Test
  fun `a locked phone loses its session until the server issues one again`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.recordActivated(StoredToken("tok", null), "2026-12-12T19:13:29Z")

      store.recordDeviceLocked()
      assertNull(store.currentState().storedToken)
      assertTrue(store.currentState().device.isDeviceLocked)

      store.recordSessionConfirmed(StoredToken("next", null), "2026-12-13T08:00:00Z")
      assertFalse(store.currentState().device.isDeviceLocked)
      assertEquals("2026-12-13T08:00:00Z", store.currentState().device.lastServerConfirmedAt)
    }

  @Test
  fun `deactivating drops the queued unlocks and keeps the reason`() =
    runTest(testDispatcher) {
      val store = createStore()
      store.addOfflineUnlock("2026-12-13T09:00:00Z")
      store.addOfflineUnlock("2026-12-13T08:00:00Z")
      assertEquals(
        listOf("2026-12-13T08:00:00Z", "2026-12-13T09:00:00Z"),
        store.currentState().device.pendingOfflineUnlocks,
      )

      store.deactivate(DeactivationNotice.REVOKED)

      assertTrue(
        store
          .currentState()
          .device.pendingOfflineUnlocks
          .isEmpty(),
      )
      assertEquals(DeactivationNotice.REVOKED, store.currentState().device.notice)
    }
}
