package com.zephyr.boreal.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.ui.components.BorealButton
import com.zephyr.boreal.ui.components.BorealTopAppBar
import com.zephyr.boreal.ui.components.ButtonVariant
import com.zephyr.boreal.ui.components.LoadingIndicator
import com.zephyr.boreal.ui.components.PrinterConnector
import com.zephyr.boreal.ui.components.SuccessCard
import com.zephyr.boreal.ui.theme.BorealColors

@Composable
fun PrintEndErrandScreen(
  viewModel: PrintEndErrandViewModel,
  onNavigateHome: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  BackHandler(enabled = true) {
    viewModel.onBackPress(onNavigateHome)
  }

  PrintEndErrandScreenContent(
    uiState = uiState,
    onScopeSelected = viewModel::onScopeSelected,
    onPrintSuccess = viewModel::onPrintSuccess,
    onReturnClick = { viewModel.onReturnClick(onNavigateHome) },
  )
}

@Composable
internal fun PrintEndErrandScreenContent(
  uiState: SettlementUiState,
  onScopeSelected: (SettlementScope) -> Unit,
  onPrintSuccess: () -> Unit,
  onReturnClick: () -> Unit,
  printSection: @Composable (String, String) -> Unit = { text, fileName ->
    PrinterConnector(textToPrint = text, suggestedFileName = fileName, onPrintSuccess = onPrintSuccess)
  },
) {
  Scaffold(
    topBar = {
      BorealTopAppBar(title = stringResource(R.string.screen_print_end_errand_title))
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
      SuccessCard(message = stringResource(R.string.print_end_errand_success_header))

      Spacer(modifier = Modifier.height(16.dp))
      SettlementPrintSection(
        uiState = uiState,
        roundLabel = R.string.settlement_scope_close_round,
        dayLabel = R.string.settlement_scope_close_day,
        onScopeSelected = onScopeSelected,
        onPrintSuccess = onPrintSuccess,
        printSection = printSection,
      )

      Spacer(modifier = Modifier.height(16.dp))
      Text(text = stringResource(R.string.print_end_errand_printing_is_optional))

      Spacer(modifier = Modifier.height(30.dp))

      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp),
      ) {
        BorealButton(
          text = stringResource(R.string.print_end_errand_return_button),
          variant = ButtonVariant.OK,
          onClick = onReturnClick,
          modifier = Modifier.align(Alignment.Center),
        )
      }
    }
  }
}
