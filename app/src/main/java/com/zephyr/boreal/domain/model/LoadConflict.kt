package com.zephyr.boreal.domain.model

import kotlinx.serialization.Serializable

/** The store whose quantity a rejected load would have taken below the allowed level. */
@Serializable
enum class LoadStoreRole { PRIMARY, DRIVER }

/** [requested] is the number of units that would have left [store]. */
data class LoadConflictLine(
  val expirationId: Int,
  val store: LoadStoreRole,
  val available: Int,
  val requested: Int,
)

/** The `409` answer of `storage/load`: the failing lines and the current state of both stores. */
data class LoadConflict(
  val lines: List<LoadConflictLine>,
  val primaryStore: StoreDetails,
  val driverStore: StoreDetails,
)

/** A [LoadConflictLine] in the words shown to the user. */
@Serializable
data class LoadConflictNotice(
  val name: String,
  val expiresAt: String,
  val store: LoadStoreRole,
  val available: Int,
  val requested: Int,
)
