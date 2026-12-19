package com.zephyr.boreal.data.repository

import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import kotlinx.coroutines.CompletableDeferred

/**
 * The requests behind `networkBoundResource`, the latest one per cache key, so that collectors of
 * the same stale data share one. Global, like the decode guard, because whoever clears the cache
 * has to be able to [forget] them.
 */
object InFlightFetches {
  /** [outcome] completes once the result is stored, or the request has failed. */
  class Fetch {
    val outcome = CompletableDeferred<Unit>()
  }

  /** [isOwn] tells whether the caller has to send the request, or only wait for it. */
  data class Turn(
    val fetch: Fetch,
    val isOwn: Boolean,
  )

  private val latest = mutableMapOf<String, Fetch>()

  /** The last request of [queryKey] that is already over. Read it before judging staleness. */
  @Synchronized
  fun settled(queryKey: String): Fetch? = latest[queryKey]?.takeIf { it.outcome.isCompleted }

  /**
   * For a collector that found [queryKey] stale. It joins any request that was not over when it
   * looked ([settledBefore]), unless it insists on [ownRequest].
   */
  @Synchronized
  fun take(
    queryKey: String,
    settledBefore: Fetch?,
    ownRequest: Boolean,
  ): Turn {
    val current = latest[queryKey]
    if (!ownRequest && current != null && current !== settledBefore) {
      return Turn(current, isOwn = false)
    }
    return Turn(Fetch().also { latest[queryKey] = it }, isOwn = true)
  }

  /** False once a newer request or a [forget] has replaced [fetch]. */
  @Synchronized
  fun isCurrent(
    queryKey: String,
    fetch: Fetch,
  ): Boolean = latest[queryKey] === fetch

  /** What is cached under [queryKey] is out of date. Call this before clearing its metadata. */
  @Synchronized
  fun forget(queryKey: String) {
    latest.remove(queryKey)
  }

  @Synchronized
  fun forgetAll() = latest.clear()
}

/** What is cached under [queryKey] is out of date: the next reader fetches it again. */
suspend fun CacheMetadataDao.invalidate(queryKey: String) {
  InFlightFetches.forget(queryKey)
  clearCacheMetadata(queryKey)
}
