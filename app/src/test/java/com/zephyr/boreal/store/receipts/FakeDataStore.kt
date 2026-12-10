package com.zephyr.boreal.store.receipts

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * `androidx.datastore:datastore-preferences:1.2.1`'s file-based storage fails with
 * "Unable to rename ... likely multiple instances of DataStore" on Windows whenever a
 * *second* real write targets an already-existing file (its rename-based atomic swap doesn't
 * overwrite on Windows, unlike POSIX `rename()` on the real Android runtime this code
 * actually ships on). Verified via an isolated repro with zero [ReceiptsStore] involvement —
 * not a bug in this store's concurrency handling. Tests that need more than one write against
 * the same persisted state use this in-memory fake instead of a real file-backed DataStore.
 */
internal class FakeDataStore(
  initial: Preferences = emptyPreferences(),
) : DataStore<Preferences> {
  private val state = MutableStateFlow(initial)
  override val data: Flow<Preferences> = state
  var writeCount = 0
    private set

  override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
    writeCount++
    val updated = transform(state.value)
    state.value = updated
    return updated
  }
}
