package com.zephyr.boreal.store.user

data class UserState(
  val storedToken: StoredToken? = null,
  val device: DeviceRecord = DeviceRecord(),
)
