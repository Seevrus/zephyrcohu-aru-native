package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.StockListRow
import com.zephyr.boreal.domain.model.StockListView
import com.zephyr.boreal.domain.model.User

/** The printed stock list, on the 67 columns of the other printouts. */
object PrintStockListTextBuilder {
  private const val LINE_WIDTH = 67
  private const val HEADER_SEPARATOR_WIDTH = 24
  private const val INDEX_WIDTH = 3
  private const val ARTICLE_NUMBER_WIDTH = 6
  private const val EXPIRES_AT_WIDTH = 7
  private const val NAME_WIDTH = 47
  private const val INDENT = "     "
  private const val UNIT_NAME_WIDTH = 6
  private const val QUANTITY_WIDTH = 12
  private const val CURRENT_WIDTH = 14

  private val separator = "-".repeat(LINE_WIDTH)

  @Suppress("LongParameterList")
  fun build(
    storeCode: String,
    storeName: String,
    user: User,
    view: StockListView,
    printedOn: String,
    asOf: String,
    isRoundInProgress: Boolean,
    isFullList: Boolean,
    rows: List<StockListRow>,
  ): String {
    val header =
      buildList {
        add("{b}KÉSZLETLISTA | $printedOn{/b}")
        add("-".repeat(HEADER_SEPARATOR_WIDTH))
        add("Raktár : $storeCode $storeName")
        add("Felhasználó: ${user.userName} ${user.name}")
        add("Nézet  : ${if (view == StockListView.DAY) "nap" else "kör"}, állapot: $asOf")
        add("Lista  : ${if (isFullList) "teljes" else "csak változott"}")
        if (isRoundInProgress) add("folyamatban lévő kör")
      }

    val columnTitles =
      "SSz. Cikk   Lejárat Megnevezés\n" +
        INDENT + TextPadding.padRightSide("egység", UNIT_NAME_WIDTH) +
        quantities("Induló", "Ki", "Jelenlegi")

    val body = rows.mapIndexed { index, row -> item(index + 1, row) }

    return "\n" +
      header.joinToString("\n") + "\n\n" +
      "$columnTitles\n" +
      "$separator\n" +
      body.joinToString("") +
      "${totals(rows)}\n" +
      "=".repeat(LINE_WIDTH) + "\n\n\n"
  }

  private fun item(
    number: Int,
    row: StockListRow,
  ): String =
    "${number.toString().padStart(INDEX_WIDTH, '0')}. " +
      "${TextPadding.padRightSide(row.articleNumber, ARTICLE_NUMBER_WIDTH)} " +
      "${TextPadding.padRightSide(displayExpiry(row.expiresAt), EXPIRES_AT_WIDTH)} " +
      "${TextPadding.padRightSide(row.name, NAME_WIDTH).trimEnd()}\n" +
      INDENT + TextPadding.padRightSide(row.unitName, UNIT_NAME_WIDTH) +
      quantities("${row.opening}", "${row.netSold}", "${row.current}") + "\n" +
      "$separator\n"

  private fun totals(rows: List<StockListRow>): String =
    TextPadding.padRightSide("Összesen", INDENT.length + UNIT_NAME_WIDTH) +
      quantities("${rows.sumOf { it.opening }}", "${rows.sumOf { it.netSold }}", "${rows.sumOf { it.current }}")

  private fun quantities(
    opening: String,
    sold: String,
    current: String,
  ): String =
    TextPadding.padLeftSide(opening, QUANTITY_WIDTH) +
      TextPadding.padLeftSide(sold, QUANTITY_WIDTH) +
      TextPadding.padLeftSide(current, CURRENT_WIDTH)
}
