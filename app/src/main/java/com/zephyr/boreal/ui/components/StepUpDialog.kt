package com.zephyr.boreal.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.ui.screens.StepUpUiState
import com.zephyr.boreal.ui.screens.asString
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily
import com.zephyr.boreal.ui.theme.RobotoFamily

private const val PATTERN_WIDTH_FRACTION = 0.9f
private const val SECONDS_PER_MINUTE = 60

data class StepUpActions(
  val onDigit: (Char) -> Unit = {},
  val onBackspace: () -> Unit = {},
  val onPatternChange: (List<Int>) -> Unit = {},
  val onSubmit: () -> Unit = {},
  val onDismiss: () -> Unit = {},
)

/**
 * The PIN or pattern once more, before a sensitive operation. While that runs, [busyMessage] is
 * shown instead of the entry.
 */
@Composable
fun StepUpDialog(
  state: StepUpUiState,
  busyMessage: String,
  actions: StepUpActions,
  modifier: Modifier = Modifier,
) {
  Dialog(onDismissRequest = actions.onDismiss) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = BorealColors.Background,
      contentColor = BorealColors.White,
      modifier = modifier.fillMaxWidth().testTag("step_up_dialog"),
    ) {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(
          text = stringResource(R.string.step_up_title),
          fontFamily = RobotoFamily,
          fontSize = BorealFontSizes.Body,
          fontWeight = FontWeight.Bold,
        )
        if (state.isBusy) {
          LoadingIndicator(message = busyMessage)
        } else {
          StepUpEntry(state, actions)
          StepUpMessages(state)
          StepUpButtons(state, actions)
        }
      }
    }
  }
}

@Composable
private fun StepUpEntry(
  state: StepUpUiState,
  actions: StepUpActions,
) {
  val isPin = state.kind == SecretKind.PIN
  StepUpText(stringResource(if (isPin) R.string.step_up_prompt_pin else R.string.step_up_prompt_pattern))

  if (isPin) {
    PinPad(pin = state.pin, onDigit = actions.onDigit, onBackspace = actions.onBackspace, enabled = state.canEnter)
  } else {
    PatternLock(
      pattern = state.pattern,
      onPatternChange = actions.onPatternChange,
      onPatternFinished = actions.onSubmit,
      enabled = state.canEnter,
      modifier = Modifier.fillMaxWidth(PATTERN_WIDTH_FRACTION),
    )
  }
}

@Composable
private fun StepUpMessages(state: StepUpUiState) {
  state.message?.let { StepUpText(it.asString(), Modifier.testTag("step_up_message")) }
  if (state.waitSeconds > 0) {
    StepUpText(
      stringResource(
        R.string.unlock_wait,
        state.waitSeconds / SECONDS_PER_MINUTE,
        state.waitSeconds % SECONDS_PER_MINUTE,
      ),
      Modifier.testTag("step_up_wait"),
    )
  }
}

@Composable
private fun StepUpButtons(
  state: StepUpUiState,
  actions: StepUpActions,
) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    BorealButton(
      text = stringResource(R.string.step_up_cancel),
      variant = ButtonVariant.NEUTRAL,
      onClick = actions.onDismiss,
      modifier = Modifier.testTag("step_up_cancel"),
    )
    // A drawn pattern is its own confirmation.
    if (state.kind == SecretKind.PIN) {
      BorealButton(
        text = stringResource(R.string.step_up_confirm),
        variant = if (state.canSubmit) ButtonVariant.OK else ButtonVariant.DISABLED,
        onClick = actions.onSubmit,
        modifier = Modifier.testTag("step_up_confirm"),
      )
    }
  }
}

@Composable
private fun StepUpText(
  text: String,
  modifier: Modifier = Modifier,
) {
  Text(
    text = text,
    fontFamily = NunitoSansFamily,
    fontSize = BorealFontSizes.Input,
    textAlign = TextAlign.Center,
    modifier = modifier,
  )
}
