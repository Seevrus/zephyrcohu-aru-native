package com.zephyr.boreal.ui.screens

/** What the back gesture and the back arrow do on a screen whose back depends on its state. */
enum class BackAction {
  NAVIGATE_BACK,
  NAVIGATE_HOME,
  SHOW_CANCEL_DIALOG,
  NONE,
}

fun reviewStorageChangesBack(
  isSaving: Boolean,
  isOutcomeUnknown: Boolean,
): BackAction =
  when {
    isSaving -> BackAction.NONE
    isOutcomeUnknown -> BackAction.NAVIGATE_HOME
    else -> BackAction.NAVIGATE_BACK
  }

fun reviewItemsBack(
  isSentWithErrors: Boolean,
  isSentSuccessfully: Boolean,
): BackAction =
  when {
    isSentWithErrors -> BackAction.SHOW_CANCEL_DIALOG
    isSentSuccessfully -> BackAction.NONE
    else -> BackAction.NAVIGATE_BACK
  }
