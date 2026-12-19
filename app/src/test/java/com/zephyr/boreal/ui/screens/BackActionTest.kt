package com.zephyr.boreal.ui.screens

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BackActionTest {
  @Test
  fun `loading review goes back while nothing is being sent`() {
    assertEquals(BackAction.NAVIGATE_BACK, reviewStorageChangesBack(isSaving = false, isOutcomeUnknown = false))
  }

  @Test
  fun `loading review does nothing while the counts are being sent`() {
    assertEquals(BackAction.NONE, reviewStorageChangesBack(isSaving = true, isOutcomeUnknown = false))
    assertEquals(BackAction.NONE, reviewStorageChangesBack(isSaving = true, isOutcomeUnknown = true))
  }

  @Test
  fun `loading review leaves for the main menu when the outcome is unknown`() {
    assertEquals(BackAction.NAVIGATE_HOME, reviewStorageChangesBack(isSaving = false, isOutcomeUnknown = true))
  }

  @Test
  fun `sell review goes back before the sale is sent`() {
    assertEquals(BackAction.NAVIGATE_BACK, reviewItemsBack(isSentWithErrors = false, isSentSuccessfully = false))
  }

  @Test
  fun `sell review asks to cancel when the sale was sent with errors`() {
    assertEquals(BackAction.SHOW_CANCEL_DIALOG, reviewItemsBack(isSentWithErrors = true, isSentSuccessfully = false))
  }

  @Test
  fun `sell review has no way back once the sale succeeded`() {
    assertEquals(BackAction.NONE, reviewItemsBack(isSentWithErrors = false, isSentSuccessfully = true))
  }
}
