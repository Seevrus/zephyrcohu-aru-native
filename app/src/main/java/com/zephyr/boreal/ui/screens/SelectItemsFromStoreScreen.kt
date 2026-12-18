package com.zephyr.boreal.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.LoadConflictNotice
import com.zephyr.boreal.domain.model.LoadStoreRole
import com.zephyr.boreal.domain.model.StorageListItem
import com.zephyr.boreal.ui.components.BarcodeScanner
import com.zephyr.boreal.ui.components.BorealAlert
import com.zephyr.boreal.ui.components.BorealButton
import com.zephyr.boreal.ui.components.BorealSearchField
import com.zephyr.boreal.ui.components.BorealTopAppBar
import com.zephyr.boreal.ui.components.ButtonVariant
import com.zephyr.boreal.ui.components.ErrorCard
import com.zephyr.boreal.ui.components.ExpandableItemTile
import com.zephyr.boreal.ui.components.LoadingIndicator
import com.zephyr.boreal.ui.components.StepperRow
import com.zephyr.boreal.ui.theme.BorealColors

@Suppress("LongMethod")
@Composable
fun SelectItemsFromStoreScreen(
  viewModel: SelectItemsFromStoreViewModel,
  onNavigateHome: () -> Unit,
  onNavigateNext: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var isScanning by remember { mutableStateOf(false) }
  var scannedBarcode by remember { mutableStateOf<String?>(null) }

  BackHandler {
    if (isScanning) {
      isScanning = false
    } else {
      viewModel.requestAbandon(onAbandoned = onNavigateHome)
    }
  }

  if (uiState.showAbandonConfirm) {
    BorealAlert(
      title = stringResource(R.string.select_items_from_store_abandon_title),
      message = stringResource(R.string.select_items_from_store_abandon_message),
      confirmButtonText = stringResource(R.string.dialog_yes),
      cancelButtonText = stringResource(R.string.dialog_cancel),
      onConfirmClick = { viewModel.confirmAbandon(onAbandoned = onNavigateHome) },
      onCancelClick = viewModel::dismissAbandonConfirm,
      onDismissRequest = viewModel::dismissAbandonConfirm,
    )
  }

  if (isScanning) {
    Scaffold(
      topBar = { BorealTopAppBar(title = stringResource(R.string.scanner_title)) },
      containerColor = BorealColors.Background,
    ) { paddingValues ->
      Column(
        modifier = Modifier.fillMaxSize().padding(paddingValues),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(350.dp)
              .padding(horizontal = 24.dp, vertical = 30.dp)
              .clip(RoundedCornerShape(8.dp)),
        ) {
          BarcodeScanner(
            onBarcodeScanned = { barcode -> scannedBarcode = barcode },
            modifier = Modifier.fillMaxSize(),
          )
        }

        if (scannedBarcode != null) {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = stringResource(R.string.scanner_scanned_code),
              color = Color.White,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = scannedBarcode!!,
              color = Color.White,
              style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(modifier = Modifier.height(20.dp))
            BorealButton(
              text = stringResource(R.string.scanner_accept_and_back),
              variant = ButtonVariant.WARNING,
              onClick = {
                viewModel.onBarcodeScanned(scannedBarcode!!)
                isScanning = false
              },
            )
          }
        }
        BorealButton(
          text = stringResource(R.string.dialog_cancel),
          variant = ButtonVariant.NEUTRAL,
          modifier = Modifier.padding(horizontal = 32.dp),
          onClick = { isScanning = false },
        )
      }
    }
    return
  }

  SelectItemsFromStoreScreenContent(
    uiState = uiState,
    onSearchQueryChanged = viewModel::onSearchQueryChanged,
    onBarcodeIconClick = {
      scannedBarcode = null
      isScanning = true
    },
    onToggleExpanded = viewModel::onToggleExpanded,
    onQuantityChanged = viewModel::onQuantityChanged,
    onForward = onNavigateNext,
    onAbandonClick = { viewModel.requestAbandon(onAbandoned = onNavigateHome) },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod")
@Composable
fun SelectItemsFromStoreScreenContent(
  uiState: SelectItemsFromStoreUiState,
  onSearchQueryChanged: (String) -> Unit,
  onBarcodeIconClick: () -> Unit,
  onToggleExpanded: (Int) -> Unit,
  onQuantityChanged: (Int, Int, Int?) -> Unit,
  onForward: () -> Unit,
  onAbandonClick: () -> Unit,
) {
  Scaffold(
    topBar = {
      BorealTopAppBar(
        title = stringResource(R.string.screen_select_items_from_store_title),
        actions = {
          if (uiState.isAnyItemChanged) {
            IconButton(onClick = onForward) {
              Icon(
                painter = painterResource(id = R.drawable.arrow_forward),
                contentDescription = "Tovább",
                tint = BorealColors.White,
                modifier = Modifier.size(32.dp),
              )
            }
          }
        },
      )
    },
    bottomBar = {
      Column {
        HorizontalDivider(color = Color.White, thickness = 1.dp)
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(BorealColors.Neutral)
              .padding(16.dp),
          horizontalArrangement = Arrangement.Center,
        ) {
          BorealButton(
            text = stringResource(R.string.select_items_from_store_abandon_button),
            variant = ButtonVariant.WARNING,
            onClick = onAbandonClick,
          )
        }
      }
    },
    containerColor = BorealColors.Background,
  ) { paddingValues ->
    if (uiState.isLoading) {
      Box(
        modifier = Modifier.fillMaxSize().padding(paddingValues),
        contentAlignment = Alignment.Center,
      ) {
        LoadingIndicator(message = stringResource(R.string.select_items_from_store_loading_message))
      }
    } else {
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(paddingValues),
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          BorealSearchField(
            query = uiState.searchQuery,
            onQueryChange = onSearchQueryChanged,
            modifier = Modifier.weight(1f),
            placeholderText = stringResource(R.string.select_items_search_placeholder),
          )
          Spacer(modifier = Modifier.width(8.dp))
          IconButton(onClick = onBarcodeIconClick) {
            Icon(
              painter = painterResource(id = R.drawable.barcode_scanne),
              contentDescription = stringResource(R.string.select_items_barcode),
              tint = Color.White,
              modifier = Modifier.size(32.dp),
            )
          }
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
          if (uiState.conflicts.isNotEmpty()) {
            item(key = "conflicts") { LoadConflictCard(uiState.conflicts) }
          }
          items(
            items = uiState.articles,
            key = { it.itemId },
          ) { article ->
            StorageArticleTile(
              article = article,
              isExpanded = article.itemId in uiState.expandedItemIds,
              onToggleExpanded = { onToggleExpanded(article.itemId) },
              onQuantityChanged = { expirationId, qty -> onQuantityChanged(article.itemId, expirationId, qty) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LoadConflictCard(conflicts: List<LoadConflictNotice>) {
  val lines =
    conflicts.map {
      val storeName =
        when (it.store) {
          LoadStoreRole.PRIMARY -> R.string.load_conflict_primary_store
          LoadStoreRole.DRIVER -> R.string.load_conflict_driver_store
        }
      stringResource(
        R.string.load_conflict_line,
        it.name,
        it.expiresAt,
        stringResource(storeName),
        it.available,
        it.requested,
      )
    }
  ErrorCard(
    message = (listOf(stringResource(R.string.load_conflict_title)) + lines).joinToString("\n"),
    modifier = Modifier.padding(horizontal = 16.dp),
  )
}

private fun storageColor(
  isChanged: Boolean,
  hasOwnStock: Boolean,
): Color =
  when {
    isChanged -> BorealColors.Blue400
    hasOwnStock -> BorealColors.Neutral
    else -> BorealColors.Warning
  }

private fun StorageListItem.hasOwnStock(): Boolean = (originalQuantity ?: 0.0) != 0.0

@Composable
private fun StorageArticleTile(
  article: StorageArticle,
  isExpanded: Boolean,
  onToggleExpanded: () -> Unit,
  onQuantityChanged: (expirationId: Int, quantityChange: Int?) -> Unit,
) {
  ExpandableItemTile(
    isExpanded = isExpanded,
    headerColor = storageColor(article.netChange != null, article.expirations.any { it.hasOwnStock() }),
    onToggleExpanded = onToggleExpanded,
    header = { StorageArticleHeader(article) },
  ) {
    article.expirations.forEach { item ->
      key(item.expirationId) {
        StorageExpirationRow(
          item = item,
          onQuantityChanged = { onQuantityChanged(item.expirationId, it) },
        )
      }
    }
  }
}

@Composable
private fun StorageArticleHeader(article: StorageArticle) {
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(
      text = article.name,
      style = MaterialTheme.typography.titleLarge,
      color = BorealColors.White,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.weight(1f),
    )
    article.netChange?.let {
      Text(
        text = if (it > 0) "+$it" else "$it",
        style = MaterialTheme.typography.titleMedium,
        color = BorealColors.Neutral,
        fontWeight = FontWeight.Bold,
        modifier =
          Modifier
            .padding(start = 8.dp)
            .background(BorealColors.White, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 2.dp),
      )
    }
  }
  Text(
    text = article.articleNumber,
    color = BorealColors.White,
    style = MaterialTheme.typography.bodyMedium,
  )
  StorageQuantityLine(
    label = stringResource(R.string.select_items_from_store_own_stock_label),
    value = article.ownQuantity.toString(),
  )
}

@Composable
private fun StorageQuantityLine(
  label: String,
  value: String,
) {
  Row(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = label,
      color = BorealColors.White,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
    Text(text = value, color = BorealColors.White, style = MaterialTheme.typography.bodyMedium)
  }
}

@Composable
private fun StorageExpirationRow(
  item: StorageListItem,
  onQuantityChanged: (Int?) -> Unit,
) {
  var shownText by remember(item.itemId, item.expirationId) {
    mutableStateOf(item.quantityChange?.toString() ?: "")
  }

  fun commit(rawText: String) {
    if (rawText == "-") {
      shownText = "-"
      return
    }
    val resolved = resolveQuantityChange(rawText, item.originalQuantity, item.primaryStoreQuantity)
    shownText = resolved?.toString() ?: ""
    onQuantityChanged(resolved)
  }

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp)
        .background(
          storageColor(item.quantityChange != null, item.hasOwnStock()),
          RoundedCornerShape(8.dp),
        ).padding(12.dp),
  ) {
    Text(
      text = item.expiresAt,
      color = BorealColors.White,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    val barcodes = listOf(item.itemBarcode, item.expirationBarcode).filter { it.isNotBlank() }
    if (barcodes.isNotEmpty()) {
      Text(
        text = "${stringResource(R.string.select_items_barcode)}:",
        color = BorealColors.White,
        fontWeight = FontWeight.Bold,
      )
      barcodes.forEach { Text(text = it, color = BorealColors.White) }
    }
    StorageQuantityLine(
      label = stringResource(R.string.select_items_from_store_own_stock_label),
      value = (item.originalQuantity ?: 0.0).toInt().toString(),
    )
    StorageQuantityLine(
      label = stringResource(R.string.select_items_from_store_primary_stock_label),
      value = item.primaryStoreQuantity?.toInt()?.toString() ?: "-",
    )
    Text(
      text = stringResource(R.string.select_items_from_store_load_label),
      color = BorealColors.White,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
    )
    StepperRow(
      text = shownText,
      onTextChange = ::commit,
      onDecrease = { commit(((item.quantityChange ?: 0) - 1).toString()) },
      onIncrease = { commit(((item.quantityChange ?: 0) + 1).toString()) },
    )
  }
}
