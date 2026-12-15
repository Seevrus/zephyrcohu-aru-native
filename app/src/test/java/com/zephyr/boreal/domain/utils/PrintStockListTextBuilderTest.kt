package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.StockListRow
import com.zephyr.boreal.domain.model.StockListView
import com.zephyr.boreal.domain.model.User
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

class PrintStockListTextBuilderTest {
  private val user: User =
    mock {
      on { userName } doReturn "ABC"
      on { name } doReturn "Kiss Béla"
    }

  private val rows =
    listOf(
      StockListRow(
        "AB123",
        "Meggyes süti",
        "karton",
        "202706",
        opening = 20,
        incoming = 10,
        sold = 8,
        storno = 1,
        current = 23,
      ),
      StockListRow(
        "CD4",
        "Túrós táska",
        "db",
        "202712",
        opening = 0,
        incoming = -2,
        sold = 0,
        storno = 0,
        current = -2,
      ),
    )

  private fun build(
    view: StockListView,
    isRoundInProgress: Boolean,
    isFullList: Boolean = true,
  ) = PrintStockListTextBuilder.build(
    storeCode = "R1",
    storeName = "Teherautó",
    user = user,
    view = view,
    printedOn = "2026.12.14.",
    asOf = "2026.12.14. 14:32",
    isRoundInProgress = isRoundInProgress,
    isFullList = isFullList,
    rows = rows,
  )

  @Test
  fun `prints the opening, the net sales and the current stock of each row, and their totals`() {
    val expected =
      """
      |
      |{b}KÉSZLETLISTA | 2026.12.14.{/b}
      |------------------------
      |Raktár : R1 Teherautó
      |Felhasználó: ABC Kiss Béla
      |Nézet  : nap, állapot: 2026.12.14. 14:32
      |Lista  : teljes
      |folyamatban lévő kör
      |
      |SSz. Cikk   Lejárat Megnevezés
      |     egység      Induló          Ki     Jelenlegi
      |-------------------------------------------------------------------
      |001. AB123  2027-06 Meggyes süti
      |     karton          20           7            23
      |-------------------------------------------------------------------
      |002. CD4    2027-12 Túrós táska
      |     db               0           0            -2
      |-------------------------------------------------------------------
      |Összesen             20           7            21
      |===================================================================
      |
      |
      |
      """.trimMargin()

    assertEquals(expected, build(StockListView.DAY, isRoundInProgress = true))
  }

  @Test
  fun `names the round view and the list kind, and leaves out the note when no round is running`() {
    val text = build(StockListView.ROUND, isRoundInProgress = false, isFullList = false)

    assertEquals(true, text.contains("Nézet  : kör, állapot"))
    assertEquals(true, text.contains("Lista  : csak változott"))
    assertEquals(false, text.contains("folyamatban"))
  }
}
