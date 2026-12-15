package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.StockDayRound
import com.zephyr.boreal.domain.model.StockListRow
import com.zephyr.boreal.domain.model.StockListView
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StockListComposerTest {
  private fun List<StockListRow>.figures() = map { listOf(it.opening, it.incoming, it.sold, it.storno, it.current) }

  private fun compose(
    view: StockListView,
    vararg rows: com.zephyr.boreal.domain.model.StockDayRow,
    currentRoundId: Int? = CURRENT_ROUND,
    receipts: List<com.zephyr.boreal.domain.model.Receipt> = emptyList(),
  ) = composeStockList(stockDay(*rows), view, currentRoundId, receipts)

  /** 20 at dawn, 10 loaded, 4 sold by an earlier round: the current round opened with 26. */
  private val atRoundStart =
    stockDayRow(opening = 20, current = 26, load = 10, sale = -4, rounds = listOf(StockDayRound(7, -4, 0)))

  private val receipts = listOf(receiptOf(soldItem(5.0)), receiptOf(soldItem(2.0), canceled = true))

  @Test
  fun `the round view starts from the stock the round opened with`() {
    val rows = compose(StockListView.ROUND, atRoundStart, receipts = receipts)

    assertEquals(listOf(listOf(26, 0, 7, 2, 21)), rows.figures())
  }

  @Test
  fun `the day view adds the round's receipts to the earlier movements`() {
    val rows = compose(StockListView.DAY, atRoundStart, receipts = receipts)

    assertEquals(listOf(listOf(20, 10, 11, 2, 21)), rows.figures())
  }

  @Test
  fun `a snapshot that already has the round's sales does not count them twice`() {
    val later =
      stockDayRow(
        opening = 20,
        current = 21,
        load = 10,
        sale = -11,
        storno = 2,
        rounds = listOf(StockDayRound(7, -4, 0), StockDayRound(CURRENT_ROUND, -7, 2)),
      )

    assertEquals(listOf(listOf(20, 10, 11, 2, 21)), compose(StockListView.DAY, later, receipts = receipts).figures())
    assertEquals(listOf(listOf(26, 0, 7, 2, 21)), compose(StockListView.ROUND, later, receipts = receipts).figures())
  }

  @Test
  fun `outside a round the snapshot is shown as it is, whatever receipts are still on the phone`() {
    val row = stockDayRow(opening = 20, current = 14, load = 1, integraUpdate = -3, sale = -5, storno = 1)

    val rows = compose(StockListView.DAY, row, currentRoundId = null, receipts = receipts)

    assertEquals(listOf(listOf(20, -2, 5, 1, 14)), rows.figures())
  }

  @Test
  fun `a sale of something the snapshot does not list gets its own row`() {
    val rows =
      compose(StockListView.ROUND, receipts = listOf(receiptOf(soldItem(3.0, articleNumber = "ZZ9"))))

    assertEquals("ZZ9", rows.single().articleNumber)
    assertEquals(listOf(listOf(0, 0, 3, 0, -3)), rows.figures())
  }

  @Test
  fun `rows with nothing but zeros are hidden`() {
    val rows = compose(StockListView.ROUND, stockDayRow(opening = 5, current = 0, sale = -5))

    assertTrue(rows.isEmpty())
  }

  @Test
  fun `rows are ordered by name in Hungarian, then by article and expiry`() {
    val rows =
      compose(
        StockListView.DAY,
        stockDayRow(articleNumber = "3", name = "Zab", current = 1),
        stockDayRow(articleNumber = "2", name = "Áfonya", current = 1, expiresAt = "202801"),
        stockDayRow(articleNumber = "2", name = "Áfonya", current = 1, expiresAt = "202701"),
      )

    assertEquals(
      listOf("2" to "202701", "2" to "202801", "3" to "202706"),
      rows.map { it.articleNumber to it.expiresAt },
    )
  }

  @Test
  fun `a sale that was taken back is not counted as sold`() {
    val row = compose(StockListView.ROUND, atRoundStart, receipts = receipts).single()

    assertEquals(5, row.netSold)
  }

  @Test
  fun `a row is changed when anything moved in it`() {
    val rows =
      compose(
        StockListView.DAY,
        stockDayRow(articleNumber = "1", name = "A", opening = 5, current = 5),
        stockDayRow(articleNumber = "2", name = "B", opening = 5, current = 7, load = 2),
      )

    assertEquals(listOf(false, true), rows.map { it.isChanged })
  }
}
