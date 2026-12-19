package com.zephyr.boreal.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.components.BorealButton
import com.zephyr.boreal.ui.components.BorealTextInput
import com.zephyr.boreal.ui.components.BorealTopAppBar
import com.zephyr.boreal.ui.components.ButtonVariant
import com.zephyr.boreal.ui.components.CompanyDropdown
import com.zephyr.boreal.ui.components.ErrorCard
import com.zephyr.boreal.ui.components.InfoCard
import com.zephyr.boreal.ui.components.LoadingIndicator
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily

private const val CODE_LENGTH = 8
private const val USER_NAME_LENGTH = 3
private const val BUTTON_WIDTH_FRACTION = 0.6f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivationScreen(
  onActivated: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: ActivationViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsState()

  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        ActivationEvent.Activated -> onActivated()
      }
    }
  }

  Scaffold(
    modifier = modifier,
    topBar = { BorealTopAppBar(title = stringResource(R.string.activation_title)) },
    containerColor = BorealColors.Background,
  ) { padding ->
    ActivationContent(
      uiState = uiState,
      onUserNameChange = viewModel::onUserNameChange,
      onCompanyCodeChange = viewModel::onCompanyCodeChange,
      onSubmitUserCode = viewModel::submitUserCode,
      onCodeChange = viewModel::onCodeChange,
      onSubmitCode = viewModel::submitCode,
      onNewRequest = viewModel::newRequest,
      modifier = Modifier.padding(padding),
    )
  }
}

@Composable
fun ActivationContent(
  uiState: ActivationUiState,
  onUserNameChange: (String) -> Unit,
  onCompanyCodeChange: (String) -> Unit,
  onSubmitUserCode: () -> Unit,
  onCodeChange: (String) -> Unit,
  onSubmitCode: () -> Unit,
  onNewRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize()) {
    when {
      uiState.step == ActivationStep.LOADING || uiState.isBusy -> BusyView(uiState.isBusy)
      else ->
        Column(
          modifier =
            Modifier
              .fillMaxSize()
              .imePadding()
              .padding(horizontal = 24.dp)
              .verticalScroll(rememberScrollState()),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (uiState.step == ActivationStep.WAITING) {
            WaitingStep(uiState, onCodeChange, onSubmitCode, onNewRequest)
          } else {
            UserCodeStep(uiState, onUserNameChange, onCompanyCodeChange, onSubmitUserCode)
          }
        }
    }
  }
}

@Composable
private fun BusyView(isBusy: Boolean) {
  Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(modifier = Modifier.height(64.dp))
    LoadingIndicator()
    if (isBusy) {
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.activation_loading),
        color = BorealColors.White,
        fontFamily = NunitoSansFamily,
        fontSize = BorealFontSizes.Body,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun UserCodeStep(
  uiState: ActivationUiState,
  onUserNameChange: (String) -> Unit,
  onCompanyCodeChange: (String) -> Unit,
  onSubmitUserCode: () -> Unit,
) {
  InfoCard(message = stringResource(R.string.activation_intro), modifier = Modifier.fillMaxWidth())
  uiState.message?.let { ErrorCard(message = it.asString(), modifier = Modifier.fillMaxWidth()) }

  Spacer(modifier = Modifier.height(16.dp))
  CompanyDropdown(
    selectedKey = uiState.companyCode,
    onSelect = onCompanyCodeChange,
    modifier = Modifier.fillMaxWidth().testTag("activation_company"),
  )

  Spacer(modifier = Modifier.height(16.dp))
  BorealTextInput(
    label = stringResource(R.string.activation_user_name_label),
    value = uiState.userName,
    onValueChange = onUserNameChange,
    maxLength = USER_NAME_LENGTH,
    isError = uiState.message != null,
    keyboardOptions =
      KeyboardOptions(
        capitalization = KeyboardCapitalization.None,
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Ascii,
        imeAction = ImeAction.Done,
      ),
    modifier = Modifier.fillMaxWidth().testTag("activation_user_name"),
  )

  Spacer(modifier = Modifier.height(32.dp))
  BorealButton(
    text = stringResource(R.string.activation_request_button),
    variant = if (uiState.userName.isBlank()) ButtonVariant.DISABLED else ButtonVariant.NEUTRAL,
    onClick = onSubmitUserCode,
    modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("activation_request"),
  )
  Spacer(modifier = Modifier.height(32.dp))
}

@Composable
private fun LabelledValue(
  label: String,
  value: String,
  tag: String,
) {
  Text(
    text = label,
    color = BorealColors.White,
    fontFamily = NunitoSansFamily,
    fontSize = BorealFontSizes.Input,
    fontWeight = FontWeight.Bold,
  )
  Text(
    text = value,
    color = BorealColors.White,
    fontFamily = NunitoSansFamily,
    fontSize = BorealFontSizes.Title,
    fontWeight = FontWeight.ExtraBold,
    modifier = Modifier.padding(vertical = 8.dp).testTag(tag),
  )
}

/** The fingerprint's four groups: a narrow screen breaks the line between groups, never inside one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fingerprint(fingerprint: String) {
  val groups = fingerprint.split('-')
  FlowRow(
    horizontalArrangement = Arrangement.Center,
    modifier =
      Modifier
        .padding(vertical = 8.dp)
        .semantics(mergeDescendants = true) {}
        .testTag("activation_fingerprint"),
  ) {
    groups.forEachIndexed { index, group ->
      Text(
        text = if (index < groups.lastIndex) "$group-" else group,
        color = BorealColors.White,
        fontFamily = NunitoSansFamily,
        fontSize = BorealFontSizes.Title,
        fontWeight = FontWeight.ExtraBold,
      )
    }
  }
}

@Composable
private fun WaitingStep(
  uiState: ActivationUiState,
  onCodeChange: (String) -> Unit,
  onSubmitCode: () -> Unit,
  onNewRequest: () -> Unit,
) {
  InfoCard(message = stringResource(R.string.activation_waiting_intro), modifier = Modifier.fillMaxWidth())

  Spacer(modifier = Modifier.height(16.dp))
  LabelledValue(
    label = stringResource(R.string.activation_requested_user_label),
    value = uiState.userCode,
    tag = "activation_requested_user",
  )
  Spacer(modifier = Modifier.height(16.dp))
  Text(
    text = stringResource(R.string.activation_fingerprint_label),
    color = BorealColors.White,
    fontFamily = NunitoSansFamily,
    fontSize = BorealFontSizes.Input,
    fontWeight = FontWeight.Bold,
  )
  Fingerprint(uiState.fingerprint.orEmpty())

  InfoCard(message = stringResource(R.string.activation_waiting_code_hint), modifier = Modifier.fillMaxWidth())
  uiState.message?.let { ErrorCard(message = it.asString(), modifier = Modifier.fillMaxWidth()) }

  Spacer(modifier = Modifier.height(16.dp))
  BorealTextInput(
    label = stringResource(R.string.activation_code_label),
    value = uiState.code,
    onValueChange = onCodeChange,
    isError = uiState.message != null,
    maxLength = CODE_LENGTH,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
    modifier = Modifier.fillMaxWidth().testTag("activation_code"),
  )

  Spacer(modifier = Modifier.height(32.dp))
  Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    BorealButton(
      text = stringResource(R.string.activation_activate_button),
      variant = if (uiState.code.length == CODE_LENGTH) ButtonVariant.OK else ButtonVariant.DISABLED,
      onClick = onSubmitCode,
      modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("activation_activate"),
    )
    BorealButton(
      text = stringResource(R.string.activation_new_request_button),
      variant = ButtonVariant.NEUTRAL,
      onClick = onNewRequest,
      modifier = Modifier.fillMaxWidth(BUTTON_WIDTH_FRACTION).testTag("activation_new_request"),
    )
  }
  Spacer(modifier = Modifier.height(32.dp))
}
