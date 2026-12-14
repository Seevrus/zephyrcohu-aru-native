package com.zephyr.boreal.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.ui.screens.ActivationMessage
import com.zephyr.boreal.ui.screens.StepUpUiState
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StepUpDialogTest {
  @get:Rule
  val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private fun string(id: Int) = composeTestRule.activity.getString(id)

  private fun show(
    state: StepUpUiState,
    actions: StepUpActions = StepUpActions(),
  ) {
    composeTestRule.setContent {
      BorealTheme {
        StepUpDialog(state = state, busyMessage = "Folyamatban…", actions = actions)
      }
    }
  }

  @Test
  fun aWrongEntryShowsItsMessageAndTheDialogCanBeCancelled() {
    var isDismissed = false
    show(
      StepUpUiState(SecretKind.PIN, message = ActivationMessage(R.string.unlock_wrong_pin_online)),
      StepUpActions(onDismiss = { isDismissed = true }),
    )

    composeTestRule.onNodeWithText(string(R.string.unlock_wrong_pin_online)).assertIsDisplayed()
    composeTestRule.onNodeWithTag("step_up_cancel").performClick()

    assertTrue(isDismissed)
  }

  @Test
  fun aPatternNeedsNoConfirmButton() {
    show(StepUpUiState(SecretKind.PATTERN))

    composeTestRule.onNodeWithTag("pattern_lock").assertIsDisplayed()
    composeTestRule.onNodeWithTag("step_up_confirm").assertDoesNotExist()
  }

  @Test
  fun whileBusyOnlyTheProgressShows() {
    show(StepUpUiState(SecretKind.PIN, isBusy = true))

    composeTestRule.onNodeWithText("Folyamatban…").assertIsDisplayed()
    composeTestRule.onNodeWithTag("step_up_cancel").assertDoesNotExist()
  }
}
