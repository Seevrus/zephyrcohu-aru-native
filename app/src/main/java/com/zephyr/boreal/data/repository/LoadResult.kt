package com.zephyr.boreal.data.repository

import com.zephyr.boreal.domain.model.LoadConflict
import com.zephyr.boreal.domain.model.StoreDetails

sealed interface LoadResult {
  /** The server accepted the load. [store] is `null` if its answer could not be read. */
  data class Saved(
    val store: StoreDetails?,
  ) : LoadResult

  /** Nothing was applied: the stock no longer allows the load. */
  data class Conflict(
    val conflict: LoadConflict,
  ) : LoadResult

  /** Nothing was applied, for another reason. */
  data object Rejected : LoadResult

  /** The load may or may not have been applied. Only the same submission may be sent again. */
  data object Unknown : LoadResult
}
