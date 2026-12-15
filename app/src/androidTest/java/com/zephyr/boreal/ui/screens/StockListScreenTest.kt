package com.zephyr.boreal.ui.screens

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.StockListFilter
import com.zephyr.boreal.domain.model.StockListRow
import com.zephyr.boreal.domain.model.StockListView
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StockListScreenTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  private val row =
    StockListRow(
      articleNumber = "AB123",
      name = "Meggyes süti",
      unitName = "karton",
      expiresAt = "202706",
      opening = 20,
      incoming = 10,
      sold = 8,
      storno = 1,
      current = 23,
    )

  private val loaded =
    StockListUiState(
      isLoading = false,
      hasSnapshot = true,
      rows = listOf(row),
      storeLabel = "R1 Teherautó",
      asOf = "2026.12.14. 14:32",
      hasPrinter = true,
      textToPrint = "lista",
    )

  private var chosenView: StockListView? = null
  private var chosenFilter: StockListFilter? = null

  private fun show(uiState: StockListUiState) {
    composeTestRule.setContent {
      BorealTheme {
        StockListScreenContent(
          uiState = uiState,
          onViewChange = { chosenView = it },
          onFilterChange = { chosenFilter = it },
          printSection = { Text("print: $it") },
        )
      }
    }
  }

  private fun text(id: Int) = composeTestRule.onNodeWithText(context.getString(id))

  @Test
  fun showsTheNameOnceAndTheFiguresOfEachExpiry() {
    show(
      loaded.copy(
        rows = listOf(row, row.copy(expiresAt = "202708", opening = 4, sold = 0, storno = 0, current = 4)),
      ),
    )

    composeTestRule.onNodeWithText("Meggyes süti").assertIsDisplayed()
    composeTestRule.onNodeWithText("2027-06").assertIsDisplayed()
    composeTestRule.onNodeWithText("2027-08").assertIsDisplayed()
    listOf("20", "7", "23", "4").forEach {
      composeTestRule.onAllNodesWithText(it).onFirst().assertIsDisplayed()
    }
    composeTestRule.onNodeWithText("R1 Teherautó").assertIsDisplayed()
    composeTestRule.onNodeWithText("print: lista").assertIsDisplayed()
  }

  @Test
  fun switchesBetweenDayAndRoundDuringARound() {
    show(loaded.copy(isOnRound = true))

    text(R.string.stock_list_view_round).performClick()
    assertEquals(StockListView.ROUND, chosenView)

    text(R.string.stock_list_view_day).performClick()
    assertEquals(StockListView.DAY, chosenView)
  }

  @Test
  fun greysOutTheRoundViewOutsideARound() {
    show(loaded)

    text(R.string.stock_list_view_round).assertIsNotEnabled()
    text(R.string.stock_list_view_day).assertIsEnabled()
  }

  @Test
  fun reportsTheChosenFilter() {
    show(loaded)

    text(R.string.stock_list_filter_changed).performClick()

    assertEquals(StockListFilter.CHANGED, chosenFilter)
  }

  @Test
  fun saysSoWhenNothingWasFetchedYet() {
    show(StockListUiState(isLoading = false))

    text(R.string.stock_list_no_data).assertIsDisplayed()
  }

  @Test
  fun asksForAPrinterInsteadOfOfferingToPrint() {
    show(loaded.copy(hasPrinter = false))

    text(R.string.stock_list_print_no_printer).assertIsDisplayed()
    composeTestRule.onNodeWithText("print: lista").assertDoesNotExist()
  }
}
