package com.zephyr.boreal.data.repository

import android.content.Context
import com.zephyr.boreal.R
import com.zephyr.boreal.api.StoreApiService
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class StoresRepositorySelectStoreTest {
  private val apiService: StoreApiService = mock()
  private val context: Context =
    mock {
      on { getString(R.string.select_store_error_forbidden) }.thenReturn("another user's store")
      on { getString(R.string.select_store_error_unexpected) }.thenReturn("unexpected")
    }
  private val repository = StoresRepository(apiService, mock(), mock(), mock(), mock(), mock(), context)

  private suspend fun refusedWith(reason: String?): ApiResource<*> {
    whenever(apiService.selectStore(any(), eq("grant-1"))).doAnswer { throw refusal(403, reason) }
    return repository.selectStore(101, "grant-1")
  }

  @Test
  fun `a refused step-up grant is not reported as somebody else's store`() =
    runTest {
      assertEquals("unexpected", (refusedWith("step_up_required") as ApiResource.Error).message)
    }

  @Test
  fun `any other 403 means the store is somebody else's`() =
    runTest {
      assertEquals("another user's store", (refusedWith(null) as ApiResource.Error).message)
    }
}
