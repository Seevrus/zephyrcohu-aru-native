package com.zephyr.boreal.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.SecretKind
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretSetupScreen(
  onDone: () -> Unit,
  onRestartActivation: () -> Unit,
  modifier: Modifier = Modifier,
  onNavigateBack: (() -> Unit)? = null,
  viewModel: SecretSetupViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsState()

  val canGoBack = uiState.step == SecretSetupStep.ENTER || uiState.step == SecretSetupStep.CONFIRM
  BackHandler(enabled = canGoBack && !uiState.isBusy) { viewModel.backToChoice() }
  val onBackArrowClick: (() -> Unit)? =
    if (uiState.isChange) {
      { if (canGoBack && !uiState.isBusy) viewModel.backToChoice() else onNavigateBack?.invoke() }
    } else {
      null
    }

  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        SecretSetupEvent.Done -> onDone()
        SecretSetupEvent.RestartActivation -> onRestartActivation()
      }
    }
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      val title = if (uiState.isChange) R.string.change_secret_title else R.string.secret_setup_title
      BorealTopAppBar(title = stringResource(title), onNavigateBack = onBackArrowClick)
    },
    containerColor = BorealColors.Background,
  ) { padding ->
    SecretSetupContent(
      uiState = uiState,
      actions =
        SecretSetupActions(
          onChooseKind = viewModel::chooseKind,
          onDigit = viewModel::onDigit,
          onBackspace = viewModel::onBackspace,
          onPatternChange = viewModel::onPatternChange,
          onPatternFinished = viewModel::onPatternFinished,
          onBack = viewModel::backToChoice,
          onSubmit = viewModel::onSubmit,
          onRestartActivation = viewModel::restartActivation,
        ),
      modifier = Modifier.padding(padding),
    )
  }
}

data class SecretSetupActions(
  val onChooseKind: (SecretKind) -> Unit = {},
  val onDigit: (Char) -> Unit = {},
  val onBackspace: () -> Unit = {},
  val onPatternChange: (List<Int>) -> Unit = {},
  val onPatternFinished: () -> Unit = {},
  val onBack: () -> Unit = {},
  val onSubmit: () -> Unit = {},
  val onRestartActivation: () -> Unit = {},
)

@Composable
fun SecretSetupContent(
  uiState: SecretSetupUiState,
  actions: SecretSetupActions,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize()) {
    if (uiState.isBusy) {
      Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(modifier = Modifier.height(64.dp))
        LoadingIndicator()
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = stringResource(R.string.secret_setup_saving),
          color = BorealColors.White,
          fontFamily = NunitoSansFamily,
          fontSize = BorealFontSizes.Body,
          fontWeight = FontWeight.Bold,
        )
      }
    } else {
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (uiState.step == SecretSetupStep.CHOOSE) {
          ChooseKind(actions.onChooseKind)
        } else {
          Entry(uiState, actions)
        }
      }
    }
  }
}

@Composable
private fun ChooseKind(onChooseKind: (SecretKind) -> Unit) {
  InfoCard(message = stringResource(R.string.secret_setup_choose_intro), modifier = Modifier.fillMaxWidth())
  Spacer(modifier = Modifier.height(16.dp))
  Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    BorealButton(
      text = stringResource(R.string.secret_setup_choose_pin),
      onClick = { onChooseKind(SecretKind.PIN) },
      modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("secret_choose_pin"),
    )
    BorealButton(
      text = stringResource(R.string.secret_setup_choose_pattern),
      onClick = { onChooseKind(SecretKind.PATTERN) },
      modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("secret_choose_pattern"),
    )
  }
}

@Composable
private fun SecretInput(
  uiState: SecretSetupUiState,
  actions: SecretSetupActions,
) {
  if (uiState.kind == SecretKind.PIN) {
    PinPad(pin = uiState.pin, onDigit = actions.onDigit, onBackspace = actions.onBackspace)
  } else {
    PatternLock(
      pattern = uiState.pattern,
      onPatternChange = actions.onPatternChange,
      onPatternFinished = actions.onPatternFinished,
      modifier = Modifier.fillMaxWidth(PATTERN_WIDTH_FRACTION),
    )
  }
}

private fun promptFor(uiState: SecretSetupUiState): Int {
  val isPin = uiState.kind == SecretKind.PIN
  return when (uiState.step) {
    SecretSetupStep.OLD -> if (isPin) R.string.change_secret_old_pin else R.string.change_secret_old_pattern
    SecretSetupStep.CONFIRM -> if (isPin) R.string.secret_setup_pin_confirm else R.string.secret_setup_pattern_confirm
    else -> if (isPin) R.string.secret_setup_pin_enter else R.string.secret_setup_pattern_enter
  }
}

@Composable
private fun Entry(
  uiState: SecretSetupUiState,
  actions: SecretSetupActions,
) {
  val isPin = uiState.kind == SecretKind.PIN
  val isOld = uiState.step == SecretSetupStep.OLD

  InfoCard(message = stringResource(promptFor(uiState)), modifier = Modifier.fillMaxWidth())
  Spacer(modifier = Modifier.height(16.dp))

  if (uiState.needsReactivation) {
    uiState.message?.let { ErrorCard(message = it.asString(), modifier = Modifier.fillMaxWidth()) }
    BorealButton(
      text = stringResource(R.string.secret_setup_reactivate_button),
      variant = ButtonVariant.WARNING,
      onClick = actions.onRestartActivation,
      modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("secret_reactivate"),
    )
    return
  }

  SecretInput(uiState, actions)

  Spacer(modifier = Modifier.height(24.dp))
  Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    // A drawn pattern is confirmed by lifting the finger, and replaced by drawing again.
    if (isPin) {
      val canSubmit = PinEntryLogic.isLongEnough(uiState.pin)
      BorealButton(
        text = stringResource(R.string.secret_setup_next),
        variant = if (canSubmit) ButtonVariant.OK else ButtonVariant.DISABLED,
        onClick = actions.onSubmit,
        modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("secret_next"),
      )
    }
    // Leaving the current secret's step is leaving the screen, which the system back does.
    if (!isOld) {
      BorealButton(
        text = stringResource(R.string.secret_setup_back),
        onClick = actions.onBack,
        modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("secret_back"),
      )
    }
  }
  // Below the entry, so that it appearing and going does not move the pad or the pattern.
  uiState.message?.let {
    Spacer(modifier = Modifier.height(16.dp))
    ErrorCard(message = it.asString(), modifier = Modifier.fillMaxWidth())
  }
  Spacer(modifier = Modifier.height(32.dp))
}
