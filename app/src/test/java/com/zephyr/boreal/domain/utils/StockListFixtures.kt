package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.ReceiptItem
import com.zephyr.boreal.domain.model.StockDay
import com.zephyr.boreal.domain.model.StockDayMovements
import com.zephyr.boreal.domain.model.StockDayRound
import com.zephyr.boreal.domain.model.StockDayRow
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

const val CURRENT_ROUND = 9

fun stockDayRow(
  articleNumber: String = "AB1",
  name: String = "Meggyes süti",
  expiresAt: String = "202706",
  opening: Int = 0,
  current: Int = 0,
  load: Int = 0,
  integraUpdate: Int = 0,
  sale: Int = 0,
  storno: Int = 0,
  rounds: List<StockDayRound> = emptyList(),
) = StockDayRow(
  itemId = 1,
  articleNumber = articleNumber,
  name = name,
  unitName = "karton",
  expirationId = 11,
  expiresAt = expiresAt,
  opening = opening,
  current = current,
  movements = StockDayMovements(load = load, integraUpdate = integraUpdate, sale = sale, storno = storno),
  rounds = rounds,
)

fun stockDay(vararg rows: StockDayRow) =
  StockDay(
    storeId = 3,
    storeCode = "R1",
    storeName = "Teherautó",
    date = "2026-12-14",
    asOf = "2026-12-14T14:32:00+01:00",
    rows = rows.toList(),
  )

fun soldItem(
  quantity: Double,
  articleNumber: String = "AB1",
  expiresAt: String = "202706",
  name: String = "Meggyes süti",
) = ReceiptItem(
  id = 1,
  articleNumber = articleNumber,
  name = name,
  quantity = quantity,
  unitName = "karton",
  netPrice = 100.0,
  netAmount = 100.0,
  vatRate = "27",
  vatAmount = 27.0,
  grossAmount = 127.0,
  discountName = null,
  cnCode = "1905",
  expiresAt = expiresAt,
)

fun receiptOf(
  vararg items: ReceiptItem,
  canceled: Boolean = false,
): Receipt =
  mock {
    on { this.items } doReturn items.toList()
    on { isCanceled } doReturn canceled
  }
