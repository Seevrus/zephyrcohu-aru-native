package com.zephyr.boreal.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.screens.PrintSectionUiState
import com.zephyr.boreal.ui.screens.PrintSectionViewModel

@Composable
fun PrintSection(
  isCancel: Boolean,
  receiptSerialNumber: Int,
  modifier: Modifier = Modifier,
  viewModel: PrintSectionViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(isCancel, receiptSerialNumber) {
    viewModel.initialize(isCancel, receiptSerialNumber)
  }

  PrintSectionContent(
    uiState = uiState,
    modifier = modifier,
  )
}

@Composable
internal fun PrintSectionContent(
  uiState: PrintSectionUiState,
  modifier: Modifier = Modifier,
  printerConnector: @Composable (String, String) -> Unit = { text, fileName ->
    PrinterConnector(textToPrint = text, suggestedFileName = fileName, onPrintSuccess = {})
  },
) {
  if (uiState.isLoading) {
    LoadingIndicator(modifier = modifier)
    return
  }

  Column(modifier = modifier) {
    if (uiState.receiptToPrint != null) {
      Text(text = stringResource(R.string.print_section_description))
      Spacer(modifier = Modifier.height(8.dp))
      printerConnector(uiState.receiptToPrint, uiState.suggestedFileName)
    } else {
      Text(text = stringResource(R.string.print_section_missing_data))
    }
  }
}
