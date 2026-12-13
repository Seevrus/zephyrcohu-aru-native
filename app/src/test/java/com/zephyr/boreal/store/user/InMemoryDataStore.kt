package com.zephyr.boreal.store.user

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A DataStore kept in memory, so that tests can use the real session store. */
class InMemoryDataStore : DataStore<Preferences> {
  private val state = MutableStateFlow(emptyPreferences())
  private val mutex = Mutex()
  override val data: Flow<Preferences> = state

  override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
    mutex.withLock { transform(state.value).also { state.value = it } }
}
