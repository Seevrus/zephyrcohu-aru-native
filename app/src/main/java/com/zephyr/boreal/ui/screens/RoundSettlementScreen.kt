package com.zephyr.boreal.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.ui.components.BorealTopAppBar
import com.zephyr.boreal.ui.components.LoadingIndicator
import com.zephyr.boreal.ui.components.PrinterConnector
import com.zephyr.boreal.ui.theme.BorealColors

/** The settlement list ("Körelszámoló lista") of the running round or of the day so far. */
@Composable
fun RoundSettlementScreen(
  onNavigateBack: (() -> Unit)? = null,
  viewModel: RoundSettlementViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  RoundSettlementScreenContent(
    uiState = uiState,
    onScopeSelected = viewModel::onScopeSelected,
    onNavigateBack = onNavigateBack,
    printSection = { text, fileName ->
      PrinterConnector(textToPrint = text, suggestedFileName = fileName, onPrintSuccess = {})
    },
  )
}

@Composable
internal fun RoundSettlementScreenContent(
  uiState: SettlementUiState,
  onScopeSelected: (SettlementScope) -> Unit,
  onNavigateBack: (() -> Unit)? = null,
  printSection: @Composable (String, String) -> Unit = { _, _ -> },
) {
  Scaffold(
    topBar = {
      BorealTopAppBar(title = stringResource(R.string.screen_round_settlement_title), onNavigateBack = onNavigateBack)
    },
    containerColor = BorealColors.Background,
  ) { paddingValues ->
    if (uiState.isLoading) {
      Box(
        modifier = Modifier.fillMaxSize().padding(paddingValues),
        contentAlignment = Alignment.Center,
      ) {
        LoadingIndicator()
      }
      return@Scaffold
    }

    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(paddingValues)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
      SettlementPrintSection(
        uiState = uiState,
        roundLabel =
          if (uiState.isOnRound) R.string.settlement_scope_round_so_far else R.string.settlement_scope_last_round,
        dayLabel =
          if (uiState.isOnRound) R.string.settlement_scope_day_so_far else R.string.settlement_scope_whole_day,
        onScopeSelected = onScopeSelected,
        onPrintSuccess = {},
        printSection = printSection,
      )
    }
  }
}
