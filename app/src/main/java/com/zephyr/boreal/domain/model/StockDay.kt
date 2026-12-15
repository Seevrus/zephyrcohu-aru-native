package com.zephyr.boreal.domain.model

import kotlinx.serialization.Serializable

/**
 * What the server's stock ledger says about one store's day, as of [asOf]. It is also the wire
 * format of `stores/{id}/stock-day` and the cached form.
 */
@Serializable
data class StockDay(
  val storeId: Int,
  val storeCode: String,
  val storeName: String,
  val date: String,
  val asOf: String,
  val rows: List<StockDayRow>,
)

/** Quantity changes are signed: a sale is negative. */
@Serializable
data class StockDayRow(
  val itemId: Int,
  val articleNumber: String,
  val name: String,
  val unitName: String,
  val expirationId: Int,
  val expiresAt: String,
  val opening: Int,
  val current: Int,
  val movements: StockDayMovements,
  val rounds: List<StockDayRound> = emptyList(),
)

@Serializable
data class StockDayMovements(
  val load: Int,
  val integraUpdate: Int,
  val sale: Int,
  val storno: Int,
)

@Serializable
data class StockDayRound(
  val roundId: Int,
  val sale: Int,
  val storno: Int,
)

enum class StockListView {
  DAY,
  ROUND,
}

enum class StockListFilter {
  ALL,
  CHANGED,
}

/**
 * A line of the stock list: `opening + incoming - sold + storno = current`. The screen and the
 * print show [opening], [netSold] and [current]; [incoming] and [storno] are kept for later.
 */
data class StockListRow(
  val articleNumber: String,
  val name: String,
  val unitName: String,
  val expiresAt: String,
  val opening: Int,
  val incoming: Int,
  val sold: Int,
  val storno: Int,
  val current: Int,
) {
  /** What was sold and not taken back. */
  val netSold: Int
    get() = sold - storno

  val isChanged: Boolean
    get() = incoming != 0 || sold != 0 || storno != 0
}
