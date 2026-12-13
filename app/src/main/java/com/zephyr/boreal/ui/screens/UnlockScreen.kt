package com.zephyr.boreal.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.ui.components.BorealAlert
import com.zephyr.boreal.ui.components.BorealButton
import com.zephyr.boreal.ui.components.BorealTopAppBar
import com.zephyr.boreal.ui.components.ButtonVariant
import com.zephyr.boreal.ui.components.ErrorCard
import com.zephyr.boreal.ui.components.InfoCard
import com.zephyr.boreal.ui.components.LoadingIndicator
import com.zephyr.boreal.ui.components.PatternLock
import com.zephyr.boreal.ui.components.PinEntryLogic
import com.zephyr.boreal.ui.components.PinPad
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily

private const val BUTTON_WIDTH_FRACTION = 0.6f
private const val PATTERN_WIDTH_FRACTION = 0.8f
private const val DISABLED_ALPHA = 0.4f
private const val SECONDS_PER_MINUTE = 60
private val MESSAGE_PADDING = 4.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnlockScreen(
  modifier: Modifier = Modifier,
  viewModel: UnlockViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsState()

  Scaffold(
    modifier = modifier,
    topBar = { BorealTopAppBar(title = stringResource(R.string.unlock_title)) },
    containerColor = BorealColors.Background,
  ) { padding ->
    UnlockContent(
      uiState = uiState,
      actions =
        UnlockActions(
          onDigit = viewModel::onDigit,
          onBackspace = viewModel::onBackspace,
          onPatternChange = viewModel::onPatternChange,
          onPatternFinished = viewModel::onPatternFinished,
          onSubmit = viewModel::onSubmit,
          onRetryLockedDevice = viewModel::onRetryLockedDevice,
          onForgotSecret = viewModel::onForgotSecret,
        ),
      modifier = Modifier.padding(padding),
    )
  }

  if (uiState.showsForgotDialog) {
    BorealAlert(
      title = stringResource(R.string.unlock_forgot_title),
      message = stringResource(R.string.unlock_forgot_message),
      confirmButtonText = stringResource(R.string.unlock_forgot_confirm),
      confirmButtonVariant = ButtonVariant.WARNING,
      cancelButtonText = stringResource(R.string.unlock_forgot_cancel),
      onConfirmClick = viewModel::onForgotConfirmed,
      onCancelClick = viewModel::onForgotDismissed,
      onDismissRequest = viewModel::onForgotDismissed,
    )
  }
}

data class UnlockActions(
  val onDigit: (Char) -> Unit = {},
  val onBackspace: () -> Unit = {},
  val onPatternChange: (List<Int>) -> Unit = {},
  val onPatternFinished: () -> Unit = {},
  val onSubmit: () -> Unit = {},
  val onRetryLockedDevice: () -> Unit = {},
  val onForgotSecret: () -> Unit = {},
)

@Composable
fun UnlockContent(
  uiState: UnlockUiState,
  actions: UnlockActions,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxSize()
        .padding(horizontal = 24.dp)
        .verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (uiState.isDeviceLocked) {
      LockedDevice(actions.onRetryLockedDevice)
    } else {
      UnlockEntry(uiState, actions)
    }
    Spacer(modifier = Modifier.height(16.dp))
    ForgotLink(uiState, actions.onForgotSecret)
    ConnectionNotice(uiState)
    Spacer(modifier = Modifier.height(32.dp))
  }
}

@Composable
private fun LockedDevice(onRetry: () -> Unit) {
  ErrorCard(
    message = stringResource(R.string.device_locked_message),
    modifier = Modifier.fillMaxWidth().testTag("unlock_device_locked"),
  )
  Spacer(modifier = Modifier.height(16.dp))
  BorealButton(
    text = stringResource(R.string.device_locked_retry),
    onClick = onRetry,
    modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("unlock_retry"),
  )
}

@Composable
private fun UnlockEntry(
  uiState: UnlockUiState,
  actions: UnlockActions,
) {
  val isPin = uiState.kind == SecretKind.PIN
  val prompt = if (isPin) R.string.unlock_prompt_pin else R.string.unlock_prompt_pattern

  InfoCard(message = stringResource(prompt, uiState.userName), modifier = Modifier.fillMaxWidth())
  Spacer(modifier = Modifier.height(16.dp))

  if (uiState.isBusy) {
    LoadingIndicator()
    return
  }

  if (isPin) {
    PinPad(pin = uiState.pin, onDigit = actions.onDigit, onBackspace = actions.onBackspace, enabled = uiState.canEnter)
    Spacer(modifier = Modifier.height(24.dp))
    val canSubmit = uiState.canEnter && PinEntryLogic.isLongEnough(uiState.pin)
    BorealButton(
      text = stringResource(R.string.unlock_submit),
      variant = if (canSubmit) ButtonVariant.OK else ButtonVariant.DISABLED,
      onClick = actions.onSubmit,
      modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("unlock_submit"),
    )
  } else {
    PatternLock(
      pattern = uiState.pattern,
      onPatternChange = actions.onPatternChange,
      onPatternFinished = actions.onPatternFinished,
      enabled = uiState.canEnter,
      modifier = Modifier.fillMaxWidth(PATTERN_WIDTH_FRACTION),
    )
  }
  EntryMessages(uiState)
}

/** Below the entry, so that their appearing and going does not move the pad or the pattern. */
@Composable
private fun EntryMessages(uiState: UnlockUiState) {
  if (uiState.message != null || uiState.waitSeconds > 0) {
    Spacer(modifier = Modifier.height(16.dp))
  }
  uiState.message?.let {
    ErrorCard(
      message = it.asString(),
      modifier = Modifier.fillMaxWidth().testTag("unlock_message"),
      verticalPadding = MESSAGE_PADDING,
    )
  }
  if (uiState.waitSeconds > 0) {
    ErrorCard(
      message =
        stringResource(
          R.string.unlock_wait,
          uiState.waitSeconds / SECONDS_PER_MINUTE,
          uiState.waitSeconds % SECONDS_PER_MINUTE,
        ),
      modifier = Modifier.fillMaxWidth().testTag("unlock_wait"),
      verticalPadding = MESSAGE_PADDING,
    )
  }
}

/** Last on the screen, so that the network coming and going moves nothing that is being tapped. */
@Composable
private fun ConnectionNotice(uiState: UnlockUiState) {
  // A refused entry may already say that a connection is needed.
  if (uiState.isOnline || uiState.message?.resId == R.string.unlock_needs_internet) return

  val modifier = Modifier.fillMaxWidth().testTag("unlock_offline")
  if (uiState.needsInternet) {
    ErrorCard(message = stringResource(R.string.unlock_needs_internet), modifier = modifier)
  } else {
    InfoCard(message = stringResource(R.string.offline_warning), modifier = modifier)
  }
}

/** Deliberately a small link, away from the keys: it is not another way to unlock. */
@Composable
private fun ForgotLink(
  uiState: UnlockUiState,
  onForgotSecret: () -> Unit,
) {
  val label = if (uiState.kind == SecretKind.PIN) R.string.unlock_forgot_pin else R.string.unlock_forgot_pattern

  TextButton(
    onClick = onForgotSecret,
    // Activating again needs the server, so offline this would only lock the user out.
    enabled = uiState.isOnline,
    modifier = Modifier.testTag("unlock_forgot"),
  ) {
    Text(
      text = stringResource(label),
      color = if (uiState.isOnline) BorealColors.White else BorealColors.White.copy(alpha = DISABLED_ALPHA),
      fontFamily = NunitoSansFamily,
      fontSize = BorealFontSizes.Body,
      fontWeight = FontWeight.Bold,
      textDecoration = TextDecoration.Underline,
      textAlign = TextAlign.Center,
    )
  }
}
