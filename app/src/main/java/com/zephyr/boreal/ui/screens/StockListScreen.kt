package com.zephyr.boreal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.StockListFilter
import com.zephyr.boreal.domain.model.StockListRow
import com.zephyr.boreal.domain.model.StockListView
import com.zephyr.boreal.domain.utils.displayExpiry
import com.zephyr.boreal.ui.components.BorealTopAppBar
import com.zephyr.boreal.ui.components.LoadingIndicator
import com.zephyr.boreal.ui.components.PrinterConnector
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily

private const val EXPIRY_WEIGHT = 1.2f
private const val OPENING_WEIGHT = 1f
private const val SOLD_WEIGHT = 0.8f
private const val CURRENT_WEIGHT = 1f

@Composable
fun StockListScreen(
  modifier: Modifier = Modifier,
  viewModel: StockListViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  StockListScreenContent(
    uiState = uiState,
    onViewChange = viewModel::onViewChange,
    onFilterChange = viewModel::onFilterChange,
    modifier = modifier,
    printSection = { text ->
      PrinterConnector(
        textToPrint = text,
        suggestedFileName = uiState.suggestedFileName,
        onPrintSuccess = {},
      )
    },
  )
}

@Composable
internal fun StockListScreenContent(
  uiState: StockListUiState,
  onViewChange: (StockListView) -> Unit,
  onFilterChange: (StockListFilter) -> Unit,
  modifier: Modifier = Modifier,
  printSection: @Composable (String) -> Unit = {},
) {
  Scaffold(
    modifier = modifier,
    topBar = { BorealTopAppBar(title = stringResource(R.string.screen_stock_list_title)) },
    containerColor = BorealColors.Background,
  ) { innerPadding ->
    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier =
        Modifier
          .padding(innerPadding)
          .fillMaxSize(),
    ) {
      item(key = "view") {
        Toggle(
          options =
            listOf(
              Option(StockListView.DAY, stringResource(R.string.stock_list_view_day), true),
              Option(StockListView.ROUND, stringResource(R.string.stock_list_view_round), uiState.isOnRound),
            ),
          selected = uiState.view,
          onSelect = onViewChange,
        )
      }

      if (uiState.hasSnapshot) {
        listing(uiState, onFilterChange, printSection)
      } else {
        item(key = "no_data") { NoData(uiState.isLoading) }
      }
    }
  }
}

private fun LazyListScope.listing(
  uiState: StockListUiState,
  onFilterChange: (StockListFilter) -> Unit,
  printSection: @Composable (String) -> Unit,
) {
  item(key = "header") {
    Column {
      Message(uiState.storeLabel)
      Message(stringResource(R.string.stock_list_as_of, uiState.asOf))
    }
  }

  uiState.textToPrint?.let { text ->
    item(key = "print") {
      if (uiState.hasPrinter) {
        printSection(text)
      } else {
        Message(stringResource(R.string.stock_list_print_no_printer))
      }
    }
  }

  item(key = "filter") {
    Toggle(
      options =
        listOf(
          Option(StockListFilter.ALL, stringResource(R.string.stock_list_filter_all), true),
          Option(StockListFilter.CHANGED, stringResource(R.string.stock_list_filter_changed), true),
        ),
      selected = uiState.filter,
      onSelect = onFilterChange,
    )
  }

  if (uiState.rows.isEmpty()) {
    item(key = "empty") { Message(stringResource(R.string.stock_list_empty)) }
  }

  items(
    uiState.rows
      .groupBy { it.articleNumber }
      .values
      .toList(),
    key = { it.first().articleNumber },
  ) {
    ArticleCard(it)
  }
}

@Composable
private fun NoData(isLoading: Boolean) {
  if (isLoading) {
    LoadingIndicator()
  } else {
    Message(stringResource(R.string.stock_list_no_data))
  }
}

@Composable
private fun Message(text: String) {
  Text(
    text = text,
    color = BorealColors.White,
    fontFamily = NunitoSansFamily,
    fontSize = BorealFontSizes.Input,
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth(),
  )
}

private data class Option<T>(
  val value: T,
  val label: String,
  val isEnabled: Boolean,
)

/** Two or more choices side by side; a disabled one is greyed out and does nothing. */
@Composable
private fun <T> Toggle(
  options: List<Option<T>>,
  selected: T,
  onSelect: (T) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    options.forEach { option ->
      val color =
        when {
          !option.isEnabled -> BorealColors.Disabled
          option.value == selected -> BorealColors.Ok
          else -> BorealColors.Neutral
        }
      Surface(
        onClick = { onSelect(option.value) },
        enabled = option.isEnabled,
        shape = RoundedCornerShape(8.dp),
        color = color,
        modifier = Modifier.weight(1f),
      ) {
        Box(modifier = Modifier.height(44.dp), contentAlignment = Alignment.Center) {
          Text(
            text = option.label,
            color = BorealColors.White,
            fontFamily = NunitoSansFamily,
            fontSize = BorealFontSizes.Input,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

/** One article: its name on top, as on the review screen, and a line per expiry underneath. */
@Composable
private fun ArticleCard(rows: List<StockListRow>) {
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(BorealColors.Neutral),
  ) {
    Text(
      text = rows.first().name,
      color = BorealColors.White,
      fontFamily = NunitoSansFamily,
      fontSize = BorealFontSizes.Subtitle,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(16.dp),
    )

    HorizontalDivider(color = Color.White, thickness = 1.dp)

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
      FigureRow(
        expiry = stringResource(R.string.stock_list_column_expiry),
        opening = stringResource(R.string.stock_list_column_opening),
        sold = stringResource(R.string.stock_list_column_sold),
        current = stringResource(R.string.stock_list_column_current),
        isTitle = true,
      )
      rows.forEach {
        FigureRow(displayExpiry(it.expiresAt), "${it.opening}", "${it.netSold}", "${it.current}", isTitle = false)
      }
    }
  }
}

@Composable
private fun FigureRow(
  expiry: String,
  opening: String,
  sold: String,
  current: String,
  isTitle: Boolean,
) {
  Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
    Figure(expiry, EXPIRY_WEIGHT, isTitle, TextAlign.Start)
    Figure(opening, OPENING_WEIGHT, isTitle, TextAlign.End)
    Figure(sold, SOLD_WEIGHT, isTitle, TextAlign.End)
    Figure(current, CURRENT_WEIGHT, isTitle, TextAlign.End)
  }
}

@Composable
private fun RowScope.Figure(
  text: String,
  weight: Float,
  isTitle: Boolean,
  align: TextAlign,
) {
  Text(
    text = text,
    color = if (isTitle) BorealColors.Gray200 else BorealColors.White,
    fontFamily = NunitoSansFamily,
    fontSize = if (isTitle) BorealFontSizes.SmallText else BorealFontSizes.Body,
    fontWeight = if (isTitle) FontWeight.Bold else FontWeight.Normal,
    textAlign = align,
    maxLines = 1,
    modifier = Modifier.weight(weight),
  )
}
