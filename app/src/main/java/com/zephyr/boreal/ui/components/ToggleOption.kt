package com.zephyr.boreal.ui.components

/** One choice of a [BorealToggle]; a disabled one is greyed out and does nothing. */
data class ToggleOption<T>(
  val value: T,
  val label: String,
  val isEnabled: Boolean,
)
