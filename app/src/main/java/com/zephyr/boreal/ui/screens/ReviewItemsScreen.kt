package com.zephyr.boreal.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.Discount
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
import com.zephyr.boreal.ui.components.SuccessCard
import com.zephyr.boreal.ui.components.WarningCard
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private const val ANIMATION_DURATION_MS = 300

@Composable
fun ReviewItemsScreen(
  viewModel: ReviewItemsViewModel,
  onNavigateHome: () -> Unit,
  onNavigateToOtherItems: () -> Unit,
  onNavigateToDiscounts: (Int, Int) -> Unit,
  onNavigateToSummary: (Int) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  BackHandler(enabled = uiState.isSentWithErrors || uiState.isSentSuccessfully) {
    if (uiState.isSentWithErrors) {
      viewModel.showCancelDialog()
    }
  }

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
) {
  val currencyFormat = remember { NumberFormat.getCurrencyInstance(Locale.forLanguageTag("hu-HU")) }
  val isNotSent = !uiState.isSent

  Scaffold(
    topBar = {
      BorealTopAppBar(title = stringResource(R.string.review_items_title))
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
      enabled = !uiState.isSentSuccessfully,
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

@Suppress("MagicNumber")
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ReviewItemAccordion(
  item: DraftReceiptItem,
  canEdit: Boolean,
  isExpanded: Boolean,
  currencyFormat: NumberFormat,
  onHeaderClick: () -> Unit,
  onRemoveClick: () -> Unit,
  onOpenDiscounts: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val headerColor = if (isExpanded) BorealColors.Ok else BorealColors.Neutral
  val bringIntoViewRequester = remember { BringIntoViewRequester() }
  val quantityStr =
    if (item.quantity % 1 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()

  LaunchedEffect(isExpanded) {
    if (isExpanded) {
      delay(ANIMATION_DURATION_MS.toLong() / 2)
      bringIntoViewRequester.bringIntoView()
    }
  }

  Column(
    modifier =
      modifier
        .bringIntoViewRequester(bringIntoViewRequester)
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(BorealColors.Neutral),
  ) {
    ReviewItemAccordionHeader(
      name = item.name,
      expiresAt = item.expiresAt,
      headerColor = headerColor,
      onHeaderClick = onHeaderClick,
    )

    HorizontalDivider(color = Color.White, thickness = 1.dp)

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
      ReviewItemRow(stringResource(R.string.review_items_quantity_label), "$quantityStr ${item.unitName}")
      ReviewItemRow(stringResource(R.string.review_items_gross_label), currencyFormat.format(item.grossAmount))
    }

    AnimatedVisibility(
      visible = isExpanded,
      enter = expandVertically(animationSpec = tween(ANIMATION_DURATION_MS)),
      exit = shrinkVertically(animationSpec = tween(ANIMATION_DURATION_MS)),
    ) {
      ReviewItemAccordionExpandedContent(
        canEdit = canEdit,
        articleNumber = item.articleNumber,
        availableDiscounts = item.availableDiscounts,
        selectedDiscounts = item.selectedDiscounts,
        unitName = item.unitName,
        onRemoveClick = onRemoveClick,
        onOpenDiscounts = onOpenDiscounts,
      )
    }
  }
}

@Suppress("MagicNumber")
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ReviewOtherItemAccordion(
  item: ReceiptOtherItem,
  canEdit: Boolean,
  isExpanded: Boolean,
  currencyFormat: NumberFormat,
  onHeaderClick: () -> Unit,
  onRemoveClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val headerColor = if (isExpanded) BorealColors.Ok else BorealColors.Neutral
  val bringIntoViewRequester = remember { BringIntoViewRequester() }
  val quantityStr =
    if (item.quantity % 1 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()

  LaunchedEffect(isExpanded) {
    if (isExpanded) {
      delay(ANIMATION_DURATION_MS.toLong() / 2)
      bringIntoViewRequester.bringIntoView()
    }
  }

  Column(
    modifier =
      modifier
        .bringIntoViewRequester(bringIntoViewRequester)
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(BorealColors.Neutral),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(headerColor)
          .clickable(onClick = onHeaderClick)
          .padding(16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = item.name,
        style = MaterialTheme.typography.titleLarge,
        color = BorealColors.White,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f),
      )
    }

    HorizontalDivider(color = Color.White, thickness = 1.dp)

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
      ReviewItemRow(stringResource(R.string.review_items_quantity_label), "$quantityStr ${item.unitName}")
      ReviewItemRow(stringResource(R.string.review_items_gross_label), currencyFormat.format(item.grossAmount))
    }

    AnimatedVisibility(
      visible = isExpanded,
      enter = expandVertically(animationSpec = tween(ANIMATION_DURATION_MS)),
      exit = shrinkVertically(animationSpec = tween(ANIMATION_DURATION_MS)),
    ) {
      ReviewOtherItemAccordionExpandedContent(
        canEdit = canEdit,
        articleNumber = item.articleNumber,
        comment = item.comment,
        onRemoveClick = onRemoveClick,
      )
    }
  }
}

@Composable
private fun ReviewOtherItemAccordionExpandedContent(
  canEdit: Boolean,
  articleNumber: String,
  comment: String?,
  onRemoveClick: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
  ) {
    ReviewItemRow(
      label = stringResource(R.string.review_items_article_number_label),
      value = articleNumber,
    )
    if (!comment.isNullOrBlank()) {
      ReviewItemRow(
        label = stringResource(R.string.review_items_other_comment_label),
        value = comment,
      )
    }
    if (canEdit) {
      BorealButton(
        text = stringResource(R.string.review_items_delete),
        variant = ButtonVariant.WARNING,
        onClick = onRemoveClick,
        modifier = Modifier.padding(top = 12.dp),
      )
    }
  }
}

@Composable
private fun ReviewItemAccordionHeader(
  name: String,
  expiresAt: String,
  headerColor: androidx.compose.ui.graphics.Color,
  onHeaderClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(headerColor)
        .clickable(onClick = onHeaderClick)
        .padding(16.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = name,
      style = MaterialTheme.typography.titleLarge,
      color = BorealColors.White,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.weight(1f),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = expiresAt,
      style = MaterialTheme.typography.titleLarge,
      color = BorealColors.White,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
private fun ReviewItemAccordionExpandedContent(
  canEdit: Boolean,
  articleNumber: String,
  availableDiscounts: List<Discount>,
  selectedDiscounts: List<SelectedDiscount>,
  unitName: String,
  onRemoveClick: () -> Unit,
  onOpenDiscounts: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
    ReviewItemRow(
      label = stringResource(R.string.review_items_article_number_label),
      value = articleNumber,
    )
    if (selectedDiscounts.isNotEmpty()) {
      SelectedDiscountsSummary(selectedDiscounts = selectedDiscounts, unitName = unitName)
    }
    if (canEdit) {
      Row(
        modifier = Modifier.padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        BorealButton(
          text = stringResource(R.string.review_items_delete),
          variant = ButtonVariant.WARNING,
          onClick = onRemoveClick,
        )
        if (availableDiscounts.isNotEmpty()) {
          BorealButton(
            text = stringResource(R.string.review_items_discounts_button),
            variant = ButtonVariant.OK,
            onClick = onOpenDiscounts,
          )
        }
      }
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
      ReviewItemRow(stringResource(R.string.discounts_type_label), stringResource(discountTypeLabel(discount.type)))
      ReviewItemRow(stringResource(R.string.discounts_name_label), discount.name)
      ReviewItemRow(stringResource(R.string.review_items_quantity_label), discount.quantity.toInt().toString())
      ReviewItemRow(stringResource(R.string.discounts_rate_label), discountRateText(discount, unitName))
    }
  }
}

@Composable
private fun ReviewItemRow(
  label: String,
  value: String,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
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
      fontSize = BorealFontSizes.Input,
    )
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
