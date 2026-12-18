package com.zephyr.boreal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.Settlement
import com.zephyr.boreal.domain.model.SettlementReceipt
import com.zephyr.boreal.domain.model.SettlementRound
import com.zephyr.boreal.domain.model.SettlementTotals
import com.zephyr.boreal.domain.model.dayTotals
import com.zephyr.boreal.domain.model.sortedReceipts
import com.zephyr.boreal.domain.model.sortedRounds
import com.zephyr.boreal.domain.model.totals
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily
import java.text.NumberFormat
import java.util.Locale

private const val CREDIT_MARK = "Á"
private const val CASH_MARK = "K"

/**
 * The settlement list on screen: a card per round with a card per invoice and the round's
 * totals, and, for a list of several rounds, the day's totals. It shows what the paper shows.
 */
@Composable
internal fun SettlementListView(
  settlement: Settlement,
  modifier: Modifier = Modifier,
) {
  val currencyFormat = remember { NumberFormat.getCurrencyInstance(Locale.forLanguageTag("hu-HU")) }

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    settlement.sortedRounds.forEach { RoundCard(it, currencyFormat) }

    if (settlement.rounds.size > 1) {
      DayTotals(settlement.dayTotals, currencyFormat)
    }
  }
}

@Composable
private fun RoundCard(
  round: SettlementRound,
  currencyFormat: NumberFormat,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text = stringResource(R.string.settlement_round_heading, round.round.id, round.round.store.name),
        color = BorealColors.White,
        fontFamily = NunitoSansFamily,
        fontSize = BorealFontSizes.Subtitle,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f),
      )
      Text(
        text =
          stringResource(
            if (round.isInProgress) R.string.settlement_round_in_progress else R.string.settlement_round_closed,
          ),
        color = BorealColors.Gray200,
        fontFamily = NunitoSansFamily,
        fontSize = BorealFontSizes.SmallText,
      )
    }

    if (round.receipts.isEmpty()) {
      Figure(stringResource(R.string.settlement_round_empty), null)
    }

    round.sortedReceipts.forEach { ReceiptCard(it, currencyFormat) }

    if (round.receipts.isNotEmpty()) {
      Totals(round.totals, currencyFormat, R.string.settlement_total_receipts, R.string.settlement_total_cash)
    }
  }
}

@Composable
private fun ReceiptCard(
  receipt: SettlementReceipt,
  currencyFormat: NumberFormat,
) {
  val mark = if (receipt.paymentDays > 0) CREDIT_MARK else CASH_MARK

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(if (receipt.isCanceled) BorealColors.Magenta700 else BorealColors.Neutral, RoundedCornerShape(8.dp))
        .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = receipt.buyerName,
      color = BorealColors.White,
      fontFamily = NunitoSansFamily,
      fontSize = BorealFontSizes.Body,
    )
    Figure(
      stringResource(R.string.settlement_receipt_serial, receipt.serialNumber, receipt.yearCode, mark),
      currencyFormat.format(receipt.roundedAmount),
    )
    if (receipt.isCanceled) {
      Figure(
        stringResource(
          R.string.settlement_receipt_cancel_serial,
          requireNotNull(receipt.cancelSerialNumber),
          requireNotNull(receipt.cancelYearCode),
        ),
        stringResource(R.string.receipt_list_item_canceled_label),
      )
    }
  }
}

@Composable
private fun DayTotals(
  totals: SettlementTotals,
  currencyFormat: NumberFormat,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Totals(totals, currencyFormat, R.string.settlement_day_total_receipts, R.string.settlement_day_total_cash)
    Figure(stringResource(R.string.settlement_day_quantity, formatQuantity(totals.quantity)), null)
  }
}

@Composable
private fun Totals(
  totals: SettlementTotals,
  currencyFormat: NumberFormat,
  receiptsLabel: Int,
  cashLabel: Int,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Figure(stringResource(receiptsLabel, totals.numberOfReceipts), currencyFormat.format(totals.amount), isBold = true)
    Figure(stringResource(cashLabel), currencyFormat.format(totals.cashAmount), isBold = true)
  }
}

@Composable
private fun Figure(
  label: String,
  value: String?,
  isBold: Boolean = false,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(
      text = label,
      color = BorealColors.White,
      fontFamily = NunitoSansFamily,
      fontSize = BorealFontSizes.Body,
      fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
      modifier = Modifier.weight(1f),
    )
    value?.let {
      Text(
        text = it,
        color = BorealColors.White,
        fontFamily = NunitoSansFamily,
        fontSize = BorealFontSizes.Body,
        fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
      )
    }
  }
}

private fun formatQuantity(quantity: Double): String =
  if (quantity == quantity.toLong().toDouble()) quantity.toLong().toString() else "%.2f".format(Locale.US, quantity)
