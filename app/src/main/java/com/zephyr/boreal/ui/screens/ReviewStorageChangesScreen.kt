package com.zephyr.boreal.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.StorageListItem
import com.zephyr.boreal.domain.utils.toggle
import com.zephyr.boreal.ui.components.BorealAlert
import com.zephyr.boreal.ui.components.BorealTopAppBar
import com.zephyr.boreal.ui.components.ButtonVariant
import com.zephyr.boreal.ui.components.ErrorCard
import com.zephyr.boreal.ui.components.InfoCard
import com.zephyr.boreal.ui.components.ReviewAccordionCard
import com.zephyr.boreal.ui.components.ReviewRow
import com.zephyr.boreal.ui.theme.BorealColors

@Composable
fun ReviewStorageChangesScreen(
  viewModel: ReviewStorageChangesViewModel,
  onSaved: () -> Unit,
  onConflict: () -> Unit,
  onNavigateHome: () -> Unit,
  onNavigateBack: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  // Item selection must not be reachable while the counts are sent or their outcome is unknown
  val backAction = reviewStorageChangesBack(uiState.isSaving, uiState.isOutcomeUnknown)
  val onBack: (() -> Unit)? =
    when (backAction) {
      BackAction.NAVIGATE_BACK -> onNavigateBack
      BackAction.NAVIGATE_HOME -> onNavigateHome
      else -> null
    }
  BackHandler(enabled = backAction != BackAction.NAVIGATE_BACK) { onBack?.invoke() }

  ReviewStorageChangesScreenContent(
    uiState = uiState,
    onForward = viewModel::requestConfirm,
    onConfirm = { viewModel.confirmSend(onSaved, onConflict) },
    onCancelConfirm = viewModel::dismissConfirm,
    onNavigateBack = onBack,
  )
}

@Composable
internal fun ReviewStorageChangesScreenContent(
  uiState: ReviewStorageChangesUiState,
  onForward: () -> Unit,
  onConfirm: () -> Unit,
  onCancelConfirm: () -> Unit,
  onNavigateBack: (() -> Unit)? = null,
) {
  if (uiState.showConfirmAlert) {
    BorealAlert(
      title = stringResource(R.string.review_storage_changes_confirm_title),
      message = stringResource(R.string.review_storage_changes_confirm_message),
      confirmButtonText = stringResource(R.string.review_storage_changes_confirm_button),
      confirmButtonVariant = ButtonVariant.WARNING,
      cancelButtonText = stringResource(R.string.dialog_cancel),
      onConfirmClick = onConfirm,
      onCancelClick = onCancelConfirm,
      onDismissRequest = onCancelConfirm,
    )
  }

  Scaffold(
    topBar = {
      ReviewStorageChangesTopBar(
        canConfirm = uiState.canConfirm,
        onForward = onForward,
        onNavigateBack = onNavigateBack,
      )
    },
    bottomBar = { ReviewStorageChangesFooter(uiState) },
    containerColor = BorealColors.Background,
  ) { paddingValues ->
    var expandedExpirationIds by rememberSaveable { mutableStateOf(emptySet<Int>()) }

    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(paddingValues),
    ) {
      ReviewStorageChangesBanners(uiState)

      LazyColumn(modifier = Modifier.weight(1f)) {
        items(items = uiState.changedItems, key = { it.expirationId }) { item ->
          ReviewExpirationItemCard(
            item = item,
            isExpanded = item.expirationId in expandedExpirationIds,
            onHeaderClick = { expandedExpirationIds = expandedExpirationIds.toggle(item.expirationId) },
          )
        }
      }
    }
  }
}

@Composable
private fun ReviewStorageChangesTopBar(
  canConfirm: Boolean,
  onForward: () -> Unit,
  onNavigateBack: (() -> Unit)?,
) {
  BorealTopAppBar(
    title = stringResource(R.string.screen_review_storage_changes_title),
    onNavigateBack = onNavigateBack,
    actions = {
      if (canConfirm) {
        IconButton(onClick = onForward) {
          Icon(
            painter = painterResource(id = R.drawable.arrow_forward),
            contentDescription = stringResource(R.string.review_storage_changes_confirm_button),
            tint = BorealColors.White,
            modifier = Modifier.size(32.dp),
          )
        }
      }
    },
  )
}

@Composable
private fun ReviewStorageChangesFooter(uiState: ReviewStorageChangesUiState) {
  Column {
    HorizontalDivider(color = Color.White, thickness = 1.dp)
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(BorealColors.Neutral)
          .padding(16.dp),
      horizontalArrangement = Arrangement.End,
    ) {
      Text(
        text =
          stringResource(
            R.string.review_storage_changes_total,
            uiState.changedItems.size,
            uiState.up,
            uiState.down,
          ),
        color = BorealColors.White,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun ReviewStorageChangesBanners(uiState: ReviewStorageChangesUiState) {
  val bannerModifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
  if (!uiState.isInternetReachable) {
    InfoCard(message = stringResource(R.string.review_storage_changes_offline_notice), modifier = bannerModifier)
  }
  if (uiState.reallyUnexpectedBlocker) {
    ErrorCard(message = stringResource(R.string.review_storage_changes_no_primary_store), modifier = bannerModifier)
  }
  if (uiState.isError) {
    ErrorCard(message = stringResource(R.string.review_storage_changes_save_error), modifier = bannerModifier)
  }
  if (uiState.isOutcomeUnknown) {
    ErrorCard(message = stringResource(R.string.review_storage_changes_outcome_unknown), modifier = bannerModifier)
  }
}

@Composable
private fun ReviewExpirationItemCard(
  item: StorageListItem,
  isExpanded: Boolean,
  onHeaderClick: () -> Unit,
) {
  ReviewAccordionCard(
    title = item.name,
    trailingTitle = item.expiresAt,
    isExpanded = isExpanded,
    onHeaderClick = onHeaderClick,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    summary = {
      ReviewRow(
        label = stringResource(R.string.review_storage_changes_quantity_change_label),
        value = "${item.quantityChange ?: 0}",
      )
      ReviewRow(
        label = stringResource(R.string.review_storage_changes_final_quantity_label),
        value = "${(item.originalQuantity ?: 0.0).toInt() + (item.quantityChange ?: 0)}",
      )
    },
    expandedContent = {
      ReviewRow(label = stringResource(R.string.review_items_article_number_label), value = item.articleNumber)
      if (item.itemBarcode.isNotBlank()) {
        ReviewRow(label = stringResource(R.string.review_storage_changes_item_barcode_label), value = item.itemBarcode)
      }
      if (item.expirationBarcode.isNotBlank()) {
        ReviewRow(
          label = stringResource(R.string.review_storage_changes_expiration_barcode_label),
          value = item.expirationBarcode,
        )
      }
    },
  )
}
