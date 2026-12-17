package com.zephyr.boreal.store.store

import com.zephyr.boreal.domain.model.StoreDetails
import kotlinx.serialization.Serializable

@Serializable
data class DraftStoreSessionState(
  val selectedStoreInitialState: StoreDetails? = null,
  val selectedStoreCurrentState: StoreDetails? = null,
)
