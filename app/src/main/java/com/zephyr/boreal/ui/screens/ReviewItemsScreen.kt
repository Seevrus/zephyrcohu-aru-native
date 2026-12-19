package com.zephyr.boreal.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.DiscountType
import com.zephyr.boreal.domain.model.DraftReceiptItem
import com.zephyr.boreal.domain.model.ReceiptOtherItem
import com.zephyr.boreal.domain.model.SelectedDiscount
import com.zephyr.boreal.ui.components.BorealAlert
import com.zephyr.boreal.ui.components.BorealButton
import com.zephyr.boreal.ui.components.BorealTextInput
import com.zephyr.boreal.ui.components.BorealTopAppBar
import com.zephyr.boreal.ui.components.ButtonVariant
import com.zephyr.boreal.ui.components.ErrorCard
import com.zephyr.boreal.ui.components.LoadingIndicator
import com.zephyr.boreal.ui.components.ReviewAccordionCard
import com.zephyr.boreal.ui.components.ReviewRow
import com.zephyr.boreal.ui.components.SuccessCard
import com.zephyr.boreal.ui.components.WarningCard
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ReviewItemsScreen(
  viewModel: ReviewItemsViewModel,
  onNavigateHome: () -> Unit,
  onNavigateToOtherItems: () -> Unit,
  onNavigateToDiscounts: (Int, Int) -> Unit,
  onNavigateToSummary: (Int) -> Unit,
  onNavigateBack: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val backAction = reviewItemsBack(uiState.isSentWithErrors, uiState.isSentSuccessfully)
  val onBack: (() -> Unit)? =
    when (backAction) {
      BackAction.NAVIGATE_BACK -> onNavigateBack
      BackAction.SHOW_CANCEL_DIALOG -> viewModel::showCancelDialog
      else -> null
    }
  BackHandler(enabled = backAction != BackAction.NAVIGATE_BACK) { onBack?.invoke() }

  if (uiState.showCancelConfirmation) {
    BorealAlert(
      title = stringResource(R.string.review_items_cancel_title),
      message = stringResource(R.string.review_items_cancel_message),
      confirmButtonText = stringResource(R.string.review_items_cancel_confirm),
      confirmButtonVariant = ButtonVariant.WARNING,
      cancelButtonText = stringResource(R.string.review_items_cancel_dismiss),
      onConfirmClick = { viewModel.cancelReceipt(onNavigateHome) },
      onCancelClick = { viewModel.dismissCancelDialog() },
      onDismissRequest = { viewModel.dismissCancelDialog() },
    )
  }

  if (uiState.showFinalizeConfirmation) {
    BorealAlert(
      title = stringResource(R.string.review_items_finalize_title),
      message = stringResource(R.string.review_items_finalize_message),
      confirmButtonText = stringResource(R.string.review_items_finalize_confirm),
      confirmButtonVariant = ButtonVariant.WARNING,
      cancelButtonText = stringResource(R.string.review_items_finalize_dismiss),
      onConfirmClick = { viewModel.confirmFinalize() },
      onCancelClick = { viewModel.dismissFinalizeDialog() },
      onDismissRequest = { viewModel.dismissFinalizeDialog() },
    )
  }

  ReviewItemsScreenContent(
    uiState = uiState,
    onToggleExpanded = viewModel::onToggleExpanded,
    onToggleOtherItemExpanded = viewModel::onToggleOtherItemExpanded,
    onRemoveItem = { id, expirationId -> viewModel.removeItem(id, expirationId, onNavigateHome) },
    onRemoveOtherItem = viewModel::removeOtherItem,
    onCancelClick = viewModel::showCancelDialog,
    onFinalizeClick = viewModel::showFinalizeDialog,
    onRetryClick = viewModel::retryReceipt,
    onContinueClick = {
      uiState.createdReceiptSerialNumber?.let(onNavigateToSummary)
    },
    onNavigateToOtherItems = onNavigateToOtherItems,
    onNavigateToDiscounts = onNavigateToDiscounts,
    onEmailChange = viewModel::onEmailChange,
    onNavigateBack = onBack,
  )
}

@Composable
internal fun ReviewItemsScreenContent(
  uiState: ReviewItemsUiState,
  onToggleExpanded: (String) -> Unit,
  onToggleOtherItemExpanded: (Int) -> Unit,
  onRemoveItem: (Int, Int) -> Unit,
  onRemoveOtherItem: (Int) -> Unit,
  onCancelClick: () -> Unit,
  onFinalizeClick: () -> Unit,
  onRetryClick: () -> Unit,
  onContinueClick: () -> Unit,
  onNavigateToOtherItems: () -> Unit,
  onNavigateToDiscounts: (Int, Int) -> Unit,
  onEmailChange: (String) -> Unit,
  onNavigateBack: (() -> Unit)? = null,
) {
  val currencyFormat = remember { NumberFormat.getCurrencyInstance(Locale.forLanguageTag("hu-HU")) }
  val isNotSent = !uiState.isSent

  Scaffold(
    topBar = {
      BorealTopAppBar(title = stringResource(R.string.review_items_title), onNavigateBack = onNavigateBack)
    },
    bottomBar = {
      if (!uiState.isLoading) {
        ReviewItemsBottomBar(
          uiState = uiState,
          currencyFormat = currencyFormat,
          isNotSent = isNotSent,
          onCancelClick = onCancelClick,
          onFinalizeClick = onFinalizeClick,
          onRetryClick = onRetryClick,
          onContinueClick = onContinueClick,
        )
      }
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
          .padding(paddingValues),
    ) {
      ReviewItemsStatusCards(uiState = uiState)

      if (isNotSent) {
        ReviewItemsExtraItemsButton(onNavigateToOtherItems = onNavigateToOtherItems)
      }

      ReviewItemsList(
        uiState = uiState,
        currencyFormat = currencyFormat,
        onToggleExpanded = onToggleExpanded,
        onToggleOtherItemExpanded = onToggleOtherItemExpanded,
        onRemoveItem = onRemoveItem,
        onRemoveOtherItem = onRemoveOtherItem,
        onNavigateToDiscounts = onNavigateToDiscounts,
        onEmailChange = onEmailChange,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun ReviewItemsBottomBar(
  uiState: ReviewItemsUiState,
  currencyFormat: NumberFormat,
  isNotSent: Boolean,
  onCancelClick: () -> Unit,
  onFinalizeClick: () -> Unit,
  onRetryClick: () -> Unit,
  onContinueClick: () -> Unit,
) {
  Column {
    HorizontalDivider(color = Color.White, thickness = 1.dp)
    ReviewItemsFooter(
      grossTotal = uiState.grossTotal,
      currencyFormat = currencyFormat,
      isNotSent = isNotSent,
      canFinalize = uiState.canFinalize,
      isSentWithErrors = uiState.isSentWithErrors,
      isSentSuccessfully = uiState.isSentSuccessfully,
      onCancelClick = onCancelClick,
      onFinalizeClick = onFinalizeClick,
      onRetryClick = onRetryClick,
      onContinueClick = onContinueClick,
    )
  }
}

@Composable
private fun ReviewItemsStatusCards(uiState: ReviewItemsUiState) {
  uiState.errorMessage?.let {
    ErrorCard(message = it, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
  }
  if (uiState.isFrozen) {
    WarningCard(
      message = stringResource(R.string.review_items_frozen_notice),
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
  }
  uiState.successMessage?.let {
    SuccessCard(message = it, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
  }
  if (!uiState.isInternetReachable) {
    ErrorCard(
      message = stringResource(R.string.review_items_no_internet),
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
  }
}

@Composable
private fun ReviewItemsExtraItemsButton(onNavigateToOtherItems: () -> Unit) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.End,
  ) {
    BorealButton(
      text = stringResource(R.string.review_items_extra_items),
      variant = ButtonVariant.OK,
      onClick = onNavigateToOtherItems,
    )
  }
}

@Composable
private fun ReviewItemsList(
  uiState: ReviewItemsUiState,
  currencyFormat: NumberFormat,
  onToggleExpanded: (String) -> Unit,
  onToggleOtherItemExpanded: (Int) -> Unit,
  onRemoveItem: (Int, Int) -> Unit,
  onRemoveOtherItem: (Int) -> Unit,
  onNavigateToDiscounts: (Int, Int) -> Unit,
  onEmailChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier,
  ) {
    item(key = "email") {
      ReviewItemsEmailField(uiState = uiState, onEmailChange = onEmailChange)
    }

    items(
      items = uiState.items,
      key = { "${it.id}_${it.expirationId}" },
    ) { item ->
      val key = "${item.id}_${item.expirationId}"
      val isExpanded = uiState.expandedItemKeys.contains(key)

      ReviewItemAccordion(
        item = item,
        canEdit = !uiState.isFrozen,
        isExpanded = isExpanded,
        currencyFormat = currencyFormat,
        onHeaderClick = { onToggleExpanded(key) },
        onRemoveClick = { onRemoveItem(item.id, item.expirationId) },
        onOpenDiscounts = { onNavigateToDiscounts(item.id, item.expirationId) },
      )
    }

    items(
      items = uiState.otherItems,
      key = { "other_${it.id}" },
    ) { item ->
      val isExpanded = uiState.expandedOtherItemIds.contains(item.id)

      ReviewOtherItemAccordion(
        item = item,
        canEdit = !uiState.isFrozen,
        isExpanded = isExpanded,
        currencyFormat = currencyFormat,
        onHeaderClick = { onToggleOtherItemExpanded(item.id) },
        onRemoveClick = { onRemoveOtherItem(item.id) },
      )
    }
  }
}

@Composable
private fun ReviewItemsEmailField(
  uiState: ReviewItemsUiState,
  onEmailChange: (String) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
    BorealTextInput(
      label = stringResource(R.string.review_items_email_label),
      value = uiState.email,
      onValueChange = onEmailChange,
      isError = uiState.isEmailInvalid,
      enabled = !uiState.isSentSuccessfully && !uiState.isFrozen,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
    )
    val hint =
      when {
        uiState.isEmailInvalid -> R.string.review_items_email_invalid
        !uiState.isSentSuccessfully -> R.string.review_items_email_hint
        uiState.email.isBlank() -> R.string.receipt_email_not_sent
        else -> null
      }
    hint?.let {
      Text(
        text = stringResource(it),
        color = if (uiState.isEmailInvalid) BorealColors.Error else BorealColors.White,
        fontFamily = NunitoSansFamily,
        fontSize = BorealFontSizes.Input,
        modifier = Modifier.padding(top = 4.dp),
      )
    }
  }
}

@Composable
private fun ReviewItemAccordion(
  item: DraftReceiptItem,
  canEdit: Boolean,
  isExpanded: Boolean,
  currencyFormat: NumberFormat,
  onHeaderClick: () -> Unit,
  onRemoveClick: () -> Unit,
  onOpenDiscounts: () -> Unit,
) {
  ReviewAccordionCard(
    title = item.name,
    trailingTitle = item.expiresAt,
    isExpanded = isExpanded,
    onHeaderClick = onHeaderClick,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    summary = {
      ReviewRow(stringResource(R.string.review_items_quantity_label), "${quantityText(item.quantity)} ${item.unitName}")
      ReviewRow(stringResource(R.string.review_items_gross_label), currencyFormat.format(item.grossAmount))
    },
    expandedContent = {
      ReviewRow(label = stringResource(R.string.review_items_article_number_label), value = item.articleNumber)
      if (item.selectedDiscounts.isNotEmpty()) {
        SelectedDiscountsSummary(selectedDiscounts = item.selectedDiscounts, unitName = item.unitName)
      }
      if (canEdit) {
        ReviewItemActions(
          hasDiscounts = item.availableDiscounts.isNotEmpty(),
          onRemoveClick = onRemoveClick,
          onOpenDiscounts = onOpenDiscounts,
        )
      }
    },
  )
}

@Composable
private fun ReviewOtherItemAccordion(
  item: ReceiptOtherItem,
  canEdit: Boolean,
  isExpanded: Boolean,
  currencyFormat: NumberFormat,
  onHeaderClick: () -> Unit,
  onRemoveClick: () -> Unit,
) {
  ReviewAccordionCard(
    title = item.name,
    isExpanded = isExpanded,
    onHeaderClick = onHeaderClick,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    summary = {
      ReviewRow(stringResource(R.string.review_items_quantity_label), "${quantityText(item.quantity)} ${item.unitName}")
      ReviewRow(stringResource(R.string.review_items_gross_label), currencyFormat.format(item.grossAmount))
    },
    expandedContent = {
      ReviewRow(label = stringResource(R.string.review_items_article_number_label), value = item.articleNumber)
      if (!item.comment.isNullOrBlank()) {
        ReviewRow(label = stringResource(R.string.review_items_other_comment_label), value = item.comment)
      }
      if (canEdit) {
        BorealButton(
          text = stringResource(R.string.review_items_delete),
          variant = ButtonVariant.WARNING,
          onClick = onRemoveClick,
          modifier = Modifier.padding(top = 12.dp),
        )
      }
    },
  )
}

private fun quantityText(quantity: Double): String =
  if (quantity % 1 == 0.0) quantity.toInt().toString() else quantity.toString()

@Composable
private fun ReviewItemActions(
  hasDiscounts: Boolean,
  onRemoveClick: () -> Unit,
  onOpenDiscounts: () -> Unit,
) {
  Row(
    modifier = Modifier.padding(top = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    BorealButton(
      text = stringResource(R.string.review_items_delete),
      variant = ButtonVariant.WARNING,
      onClick = onRemoveClick,
    )
    if (hasDiscounts) {
      BorealButton(
        text = stringResource(R.string.review_items_discounts_button),
        variant = ButtonVariant.OK,
        onClick = onOpenDiscounts,
      )
    }
  }
}

@StringRes
private fun discountTypeLabel(type: DiscountType): Int =
  when (type) {
    DiscountType.ABSOLUTE -> R.string.discounts_type_absolute
    DiscountType.PERCENTAGE -> R.string.discounts_type_percentage
    DiscountType.FREE_FORM -> R.string.discounts_type_free_form
  }

private fun discountRateText(
  discount: SelectedDiscount,
  unitName: String,
): String =
  when (discount.type) {
    DiscountType.PERCENTAGE -> "${discount.amount?.toInt()}% / $unitName"
    DiscountType.ABSOLUTE -> "${discount.amount?.toInt()} Ft / $unitName"
    DiscountType.FREE_FORM -> "${discount.price?.toInt()} Ft / $unitName"
  }

@Composable
private fun SelectedDiscountsSummary(
  selectedDiscounts: List<SelectedDiscount>,
  unitName: String,
) {
  Column(modifier = Modifier.padding(top = 8.dp)) {
    Text(
      text = stringResource(R.string.discounts_summary_label),
      color = BorealColors.White,
      fontFamily = NunitoSansFamily,
      fontSize = BorealFontSizes.Input,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(bottom = 4.dp),
    )
    selectedDiscounts.forEach { discount ->
      ReviewRow(stringResource(R.string.discounts_type_label), stringResource(discountTypeLabel(discount.type)))
      ReviewRow(stringResource(R.string.discounts_name_label), discount.name)
      ReviewRow(stringResource(R.string.review_items_quantity_label), discount.quantity.toInt().toString())
      ReviewRow(stringResource(R.string.discounts_rate_label), discountRateText(discount, unitName))
    }
  }
}

@Composable
private fun ReviewItemsFooter(
  grossTotal: Double,
  currencyFormat: NumberFormat,
  isNotSent: Boolean,
  canFinalize: Boolean,
  isSentWithErrors: Boolean,
  isSentSuccessfully: Boolean,
  onCancelClick: () -> Unit,
  onFinalizeClick: () -> Unit,
  onRetryClick: () -> Unit,
  onContinueClick: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(BorealColors.Neutral)
        .padding(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = "${stringResource(R.string.review_items_total_label)} ${currencyFormat.format(grossTotal)}",
      color = BorealColors.White,
      fontFamily = NunitoSansFamily,
      fontSize = BorealFontSizes.Input,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(bottom = 12.dp),
    )
    Row(
      horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
      when {
        isNotSent -> {
          BorealButton(
            text = stringResource(R.string.review_items_cancel),
            variant = ButtonVariant.WARNING,
            onClick = onCancelClick,
          )
          BorealButton(
            text = stringResource(R.string.review_items_finalize),
            variant = if (canFinalize) ButtonVariant.OK else ButtonVariant.DISABLED,
            onClick = onFinalizeClick,
          )
        }
        isSentWithErrors -> {
          BorealButton(
            text = stringResource(R.string.review_items_retry),
            variant = if (canFinalize) ButtonVariant.OK else ButtonVariant.DISABLED,
            onClick = onRetryClick,
          )
        }
        isSentSuccessfully -> {
          BorealButton(
            text = stringResource(R.string.review_items_continue),
            variant = ButtonVariant.OK,
            onClick = onContinueClick,
          )
        }
      }
    }
  }
}
