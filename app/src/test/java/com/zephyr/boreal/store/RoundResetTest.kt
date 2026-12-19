package com.zephyr.boreal.store

import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.store.receipts.ReceiptsStore
import com.zephyr.boreal.store.store.StoreSessionStore
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class RoundResetTest {
  private val receiptsStore: ReceiptsStore = mock()
  private val storeSessionStore: StoreSessionStore = mock()
  private val userSessionStore: UserSessionStore = mock()
  private val cacheMetadataDao: CacheMetadataDao = mock()
  private val roundReset = RoundReset(receiptsStore, storeSessionStore, userSessionStore, cacheMetadataDao)

  @Test
  fun `a reset leaves no receipts, no stock and no cached user of the round`() =
    runTest {
      roundReset.reset()

      verify(receiptsStore).resetReceipts()
      verify(storeSessionStore).clearStore()
      verify(userSessionStore).setPendingResetAfterPrint(false)
      verify(cacheMetadataDao).clearCacheMetadata("get_current_user")
    }

  @Test
  fun `a reset missed after printing is made up for`() =
    runTest {
      whenever(userSessionStore.isPendingResetAfterPrint).thenReturn(flowOf(true))

      roundReset.resumeIfPending()

      verify(receiptsStore).resetReceipts()
    }

  @Test
  fun `nothing is reset when nothing was missed`() =
    runTest {
      whenever(userSessionStore.isPendingResetAfterPrint).thenReturn(flowOf(false))

      roundReset.resumeIfPending()

      verify(receiptsStore, never()).resetReceipts()
    }
}
