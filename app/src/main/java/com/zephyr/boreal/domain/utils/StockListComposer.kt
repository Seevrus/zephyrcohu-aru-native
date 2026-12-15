package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.ReceiptItem
import com.zephyr.boreal.domain.model.StockDay
import com.zephyr.boreal.domain.model.StockDayRow
import com.zephyr.boreal.domain.model.StockListRow
import com.zephyr.boreal.domain.model.StockListView
import kotlin.math.roundToInt

private data class StockKey(
  val articleNumber: String,
  val expiresAt: String,
)

private data class Sales(
  val sold: Int = 0,
  val storno: Int = 0,
)

/**
 * The stock list of [stockDay]. While a round is running ([currentRoundId]), its sales come from
 * the phone's own [receipts] and are taken out of the snapshot, so it makes no difference how many
 * of them the server had seen when the snapshot was fetched.
 */
fun composeStockList(
  stockDay: StockDay,
  view: StockListView,
  currentRoundId: Int?,
  receipts: List<Receipt>,
): List<StockListRow> {
  val roundReceipts = if (currentRoundId != null) receipts else emptyList()
  val sales = salesByStock(roundReceipts)

  val listed =
    stockDay.rows.map { row ->
      row.toListRow(view, currentRoundId, sales[StockKey(row.articleNumber, row.expiresAt)] ?: Sales())
    }

  val listedKeys = listed.mapTo(mutableSetOf()) { StockKey(it.articleNumber, it.expiresAt) }
  val unlisted =
    roundReceipts
      .flatMap { it.items }
      .filter { StockKey(it.articleNumber, it.expiresAt) !in listedKeys }
      .distinctBy { StockKey(it.articleNumber, it.expiresAt) }
      .map { it.toListRow(sales.getValue(StockKey(it.articleNumber, it.expiresAt))) }

  return (listed + unlisted)
    .filterNot { it.isAllZero }
    .sortedBy { it.expiresAt }
    .sortedBy { it.articleNumber }
    .sortedInHungarian { it.name }
}

private val StockListRow.isAllZero: Boolean
  get() = listOf(opening, incoming, sold, storno, current).all { it == 0 }

private fun salesByStock(receipts: List<Receipt>): Map<StockKey, Sales> {
  val sales = mutableMapOf<StockKey, Sales>()
  receipts.forEach { receipt ->
    receipt.items.forEach { item ->
      val key = StockKey(item.articleNumber, item.expiresAt)
      val soFar = sales[key] ?: Sales()
      val quantity = item.quantity.roundToInt()
      // A canceled receipt was sold and then taken back, so it shows in both columns.
      sales[key] =
        Sales(
          sold = soFar.sold + quantity,
          storno = soFar.storno + if (receipt.isCanceled) quantity else 0,
        )
    }
  }
  return sales
}

private fun StockDayRow.toListRow(
  view: StockListView,
  currentRoundId: Int?,
  local: Sales,
): StockListRow {
  val serverRound = rounds.firstOrNull { it.roundId == currentRoundId }
  val serverRoundSale = serverRound?.sale ?: 0
  val serverRoundStorno = serverRound?.storno ?: 0

  val roundOpening = current - serverRoundSale - serverRoundStorno
  val now = roundOpening - local.sold + local.storno

  return when (view) {
    StockListView.ROUND ->
      listRow(opening = roundOpening, incoming = 0, sold = local.sold, storno = local.storno, current = now)
    StockListView.DAY ->
      listRow(
        opening = opening,
        incoming = movements.load + movements.integraUpdate,
        sold = -(movements.sale - serverRoundSale) + local.sold,
        storno = movements.storno - serverRoundStorno + local.storno,
        current = now,
      )
  }
}

private fun StockDayRow.listRow(
  opening: Int,
  incoming: Int,
  sold: Int,
  storno: Int,
  current: Int,
) = StockListRow(articleNumber, name, unitName, expiresAt, opening, incoming, sold, storno, current)

/** Sold from a stock the snapshot does not list, so nothing but the sale is known about it. */
private fun ReceiptItem.toListRow(local: Sales) =
  StockListRow(
    articleNumber = articleNumber,
    name = name,
    unitName = unitName,
    expiresAt = expiresAt,
    opening = 0,
    incoming = 0,
    sold = local.sold,
    storno = local.storno,
    current = local.storno - local.sold,
  )
