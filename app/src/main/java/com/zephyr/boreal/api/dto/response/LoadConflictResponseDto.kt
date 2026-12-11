package com.zephyr.boreal.api.dto.response

import kotlinx.serialization.Serializable

@Serializable
data class LoadConflictLineDto(
  val expirationId: Int,
  val store: String,
  val available: Int,
  val requested: Int,
)

/** Body of the `409` answer of `storage/load`. */
@Serializable
data class LoadConflictResponseDto(
  val lines: List<LoadConflictLineDto>,
  val primaryStore: StoreDetailsDataDto,
  val driverStore: StoreDetailsDataDto,
)
