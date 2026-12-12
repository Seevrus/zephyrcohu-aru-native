package com.zephyr.boreal.data.repository

/** What the phone tells the server about itself when it asks to be activated. */
data class DeviceInfo(
  val model: String,
  val appVersion: String,
)
