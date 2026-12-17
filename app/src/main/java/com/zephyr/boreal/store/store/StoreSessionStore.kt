package com.zephyr.boreal.store.store

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.zephyr.boreal.data.local.converters.PersistenceJson
import com.zephyr.boreal.domain.model.StoreDetails
import com.zephyr.boreal.store.core.ApplicationScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The stock of the store of the running round: the state at round start, and the current one that
 * every sale and storno adjusts.
 *
 * It is a **record**, saved after every change and restored after a restart. The cached store
 * cannot stand in for it: that holds the quantities of the last download, which does not include
 * the sales made since. It is written at once, not debounced, because a change is made once per
 * sale or storno and the last one must not be lost to a process death.
 *
 * Readers that fill an empty store must first [awaitRestored], or they would fill what is just
 * about to be restored.
 */
@Singleton
class StoreSessionStore
  @Inject
  constructor(
    private val dataStore: DataStore<Preferences>,
    @param:ApplicationScope private val scope: CoroutineScope,
  ) {
    companion object {
      private const val TAG = "StoreSessionStore"
      val DRAFT_STORE_SESSION_STATE = stringPreferencesKey("draft_store_session_state")
    }

    private val json = PersistenceJson.instance
    private val restored = CompletableDeferred<Unit>()

    // Track the initial state of the store at the start of the round
    private val _selectedStoreInitialState = MutableStateFlow<StoreDetails?>(null)
    val selectedStoreInitialState: StateFlow<StoreDetails?> = _selectedStoreInitialState.asStateFlow()

    // Track the active state of the store (expirations updated dynamically in-memory)
    private val _selectedStoreCurrentState = MutableStateFlow<StoreDetails?>(null)
    val selectedStoreCurrentState: StateFlow<StoreDetails?> = _selectedStoreCurrentState.asStateFlow()

    // Convenient alias for general consumption
    val selectedStore: StateFlow<StoreDetails?> = _selectedStoreCurrentState

    /** The state to write; only the latest one matters if changes come faster than the writes. */
    private val pendingWrite = MutableStateFlow<DraftStoreSessionState?>(null)

    init {
      scope.launch {
        val saved = decode(dataStore.data.first())
        // Only an empty state is filled: a store set in the meantime is newer than what was saved.
        _selectedStoreInitialState.update { it ?: saved.selectedStoreInitialState }
        _selectedStoreCurrentState.update { it ?: saved.selectedStoreCurrentState }
        restored.complete(Unit)
      }
      scope.launch {
        // Before the restore, a write could replace what is about to be read.
        restored.await()
        pendingWrite.collectLatest { snapshot ->
          if (snapshot != null) {
            dataStore.edit { it[DRAFT_STORE_SESSION_STATE] = json.encodeToString(snapshot) }
          }
        }
      }
    }

    /** Suspends until what was saved before the last restart is back, if there was any. */
    suspend fun awaitRestored() {
      restored.await()
    }

    private fun decode(preferences: Preferences): DraftStoreSessionState {
      val raw = preferences[DRAFT_STORE_SESSION_STATE] ?: return DraftStoreSessionState()
      return try {
        json.decodeFromString(raw)
      } catch (e: SerializationException) {
        Log.w(TAG, "Corrupt persisted store session state, falling back to an empty store", e)
        DraftStoreSessionState()
      }
    }

    private fun persist() {
      pendingWrite.value =
        DraftStoreSessionState(
          selectedStoreInitialState = _selectedStoreInitialState.value,
          selectedStoreCurrentState = _selectedStoreCurrentState.value,
        )
    }

    /**
     * Initializes the store state with a newly loaded StoreDetails object.
     * Both the initial and current active state will be set to this base.
     */
    fun setStore(storeDetails: StoreDetails) {
      _selectedStoreInitialState.value = storeDetails
      _selectedStoreCurrentState.value = storeDetails
      persist()
    }

    /**
     * Decrements expiration quantities from the current store based on items sold.
     * @param soldQuantities Maps itemId -> (expirationId -> quantitySold)
     */
    fun sellItems(soldQuantities: Map<Int, Map<Int, Double>>) {
      _selectedStoreCurrentState.update { current ->
        current?.copy(
          expirations =
            current.expirations.map { expiration ->
              val soldQuantity = soldQuantities[expiration.itemId]?.get(expiration.expirationId) ?: 0.0
              if (soldQuantity > 0.0) {
                expiration.copy(quantity = maxOf(0.0, expiration.quantity - soldQuantity))
              } else {
                expiration
              }
            },
        )
      }
      persist()
    }

    /**
     * Updates an expiration's quantity directly. Useful for manual storage adjustments/loads.
     * @param itemId The product/item ID
     * @param expirationId The specific batch expiration ID
     * @param quantityChange The double delta to apply (positive or negative)
     */
    fun updateExpirationQuantity(
      itemId: Int,
      expirationId: Int,
      quantityChange: Double,
    ) {
      _selectedStoreCurrentState.update { current ->
        current?.copy(
          expirations =
            current.expirations.map { expiration ->
              if (expiration.itemId == itemId && expiration.expirationId == expirationId) {
                expiration.copy(quantity = maxOf(0.0, expiration.quantity + quantityChange))
              } else {
                expiration
              }
            },
        )
      }
      persist()
    }

    /**
     * Resets only the active mutable state back to the initial round snapshot.
     */
    fun resetSelectedStoreCurrentState() {
      _selectedStoreCurrentState.value = _selectedStoreInitialState.value
      persist()
    }

    /**
     * Clears the store state entirely.
     */
    fun clearStore() {
      _selectedStoreInitialState.value = null
      _selectedStoreCurrentState.value = null
      persist()
    }
  }
