package com.zephyr.boreal.store

import com.zephyr.boreal.data.local.converters.CacheGroups
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.repository.invalidate
import com.zephyr.boreal.store.receipts.ReceiptsStore
import com.zephyr.boreal.store.store.StoreSessionStore
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Clears what the phone holds of a round once its closing screen is left. */
class RoundReset
  @Inject
  constructor(
    private val receiptsStore: ReceiptsStore,
    private val storeSessionStore: StoreSessionStore,
    private val userSessionStore: UserSessionStore,
    private val cacheMetadataDao: CacheMetadataDao,
  ) {
    /** The list is on paper, so the reset is made up for at the next start if the app dies before it. */
    suspend fun markPrinted() = userSessionStore.setPendingResetAfterPrint(true)

    suspend fun resumeIfPending() {
      if (userSessionStore.isPendingResetAfterPrint.first()) {
        reset()
      }
    }

    suspend fun reset() {
      receiptsStore.resetReceipts()
      // Cleared, not set back: a later round with the same store must load its stock anew.
      storeSessionStore.clearStore()
      userSessionStore.setPendingResetAfterPrint(false)
      // The round is over, so whatever is cached about the user is out of date.
      cacheMetadataDao.invalidate(CacheGroups.CURRENT_USER)
    }
  }
