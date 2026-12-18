package com.zephyr.boreal.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.ui.components.BorealToggle
import com.zephyr.boreal.ui.components.ErrorCard
import com.zephyr.boreal.ui.components.PrinterConnector
import com.zephyr.boreal.ui.components.ToggleOption

/**
 * The part both settlement screens share: which rounds the list covers, what it holds, and the
 * print button. [printSection] gets the text and a suggested file name, so a test can replace the
 * printer connector.
 */
@Composable
internal fun SettlementPrintSection(
  uiState: SettlementUiState,
  @StringRes roundLabel: Int,
  @StringRes dayLabel: Int,
  onScopeSelected: (SettlementScope) -> Unit,
  onPrintSuccess: () -> Unit,
  modifier: Modifier = Modifier,
  printSection: @Composable (String, String) -> Unit = { text, fileName ->
    PrinterConnector(textToPrint = text, suggestedFileName = fileName, onPrintSuccess = onPrintSuccess)
  },
) {
  val text = uiState.textToPrint

  if (text == null) {
    ErrorCard(message = stringResource(R.string.print_end_errand_missing_data), modifier = modifier)
    return
  }

  Column(modifier = modifier) {
    BorealToggle(
      options =
        listOf(
          ToggleOption(SettlementScope.ROUND, stringResource(roundLabel), true),
          ToggleOption(SettlementScope.DAY, stringResource(dayLabel), true),
        ),
      selected = uiState.scope,
      onSelect = onScopeSelected,
    )

    Spacer(modifier = Modifier.height(12.dp))
    Text(text = stringResource(R.string.settlement_summary, uiState.roundCount, uiState.receiptCount))

    if (uiState.isEarlierRoundsMissing) {
      Spacer(modifier = Modifier.height(8.dp))
      Text(text = stringResource(R.string.settlement_earlier_rounds_missing))
    }

    uiState.settlement?.let {
      Spacer(modifier = Modifier.height(16.dp))
      SettlementListView(it)
    }

    Spacer(modifier = Modifier.height(16.dp))
    if (uiState.receiptCount > 0) {
      Text(text = stringResource(R.string.settlement_print_intro))
      Spacer(modifier = Modifier.height(8.dp))
      printSection(text, uiState.suggestedFileName)
    } else {
      Text(text = stringResource(R.string.settlement_nothing_to_print))
    }
  }
}
