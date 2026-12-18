package com.zephyr.boreal.ui.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.domain.model.RoundPartnerList
import com.zephyr.boreal.domain.model.RoundStore
import com.zephyr.boreal.domain.model.RoundUser
import com.zephyr.boreal.domain.model.Settlement
import com.zephyr.boreal.domain.model.SettlementReceipt
import com.zephyr.boreal.domain.model.SettlementRound
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Rule
import org.junit.Test
import java.text.NumberFormat
import java.util.Locale

class SettlementListViewTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val currency = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("hu-HU"))

  private fun round(
    id: Int,
    storeName: String,
  ) = Round(
    id = id,
    user = RoundUser(id = 1, userName = "user1", name = "Kovács Béla"),
    store = RoundStore(id = 2, code = "K1", name = storeName),
    partnerList = RoundPartnerList(id = 3, name = "Északi kör"),
    yearCode = 2026,
    roundStarted = "2026-12-10",
    roundFinished = null,
    lastSerialNumber = 50,
  )

  private fun receipt(
    serialNumber: Int,
    buyerName: String,
    amount: Double,
    paymentDays: Int = 0,
    cancelSerialNumber: Int? = null,
  ) = SettlementReceipt(
    serialNumber = serialNumber,
    yearCode = 26,
    cancelSerialNumber = cancelSerialNumber,
    cancelYearCode = cancelSerialNumber?.let { 26 },
    buyerName = buyerName,
    buyerVatNumber = null,
    roundedAmount = amount,
    quantity = 1.0,
    paymentDays = paymentDays,
    isCanceled = cancelSerialNumber != null,
  )

  private fun show(vararg rounds: SettlementRound) {
    composeTestRule.setContent {
      BorealTheme { SettlementListView(Settlement("user1", "Kovács Béla", rounds.toList())) }
    }
  }

  private fun text(value: String) = composeTestRule.onNodeWithText(value)

  private fun text(id: Int) = text(context.getString(id))

  @Test
  fun aRoundShowsItsIdItsStoreAndItsInvoicesWithoutPrinting() {
    show(
      SettlementRound(
        round(17, "Kamion 1"),
        listOf(receipt(5, "Alfa Bolt", 1500.0), receipt(6, "Béta Bolt", 700.0, paymentDays = 8)),
        isInProgress = true,
      ),
    )

    text(context.getString(R.string.settlement_round_heading, 17, "Kamion 1")).assertIsDisplayed()
    text(R.string.settlement_round_in_progress).assertIsDisplayed()
    text("Alfa Bolt").assertIsDisplayed()
    text("5/26 · K").assertIsDisplayed()
    // The invoice and the cash total (the only cash invoice) show the same amount.
    composeTestRule.onAllNodesWithText(currency.format(1500.0)).assertCountEquals(2)
    text("Béta Bolt").assertIsDisplayed()
    text("6/26 · Á").assertIsDisplayed()
    text(context.getString(R.string.settlement_total_receipts, 2)).assertIsDisplayed()
    text(currency.format(2200.0)).assertIsDisplayed()
    text(R.string.settlement_total_cash).assertIsDisplayed()
  }

  @Test
  fun aCancelledInvoiceShowsItsCancelNumber() {
    show(
      SettlementRound(
        round(17, "Kamion 1"),
        listOf(receipt(5, "Alfa Bolt", 1500.0, cancelSerialNumber = 8)),
        isInProgress = false,
      ),
    )

    text(R.string.settlement_round_closed).assertIsDisplayed()
    text("8/26").assertIsDisplayed()
    text(R.string.receipt_list_item_canceled_label).assertIsDisplayed()
    text(context.getString(R.string.settlement_total_receipts, 2)).assertIsDisplayed()
  }

  @Test
  fun aRoundWithoutInvoicesSaysSo() {
    show(SettlementRound(round(17, "Kamion 1"), emptyList(), isInProgress = true))

    text(R.string.settlement_round_empty).assertIsDisplayed()
  }

  @Test
  fun severalRoundsEndInTheDayTotals() {
    show(
      SettlementRound(round(16, "Kamion 1"), listOf(receipt(1, "Alfa Bolt", 400.0)), isInProgress = false),
      SettlementRound(round(17, "Kamion 1"), listOf(receipt(2, "Béta Bolt", 600.0)), isInProgress = true),
    )

    text(context.getString(R.string.settlement_day_total_receipts, 2)).assertIsDisplayed()
    text(context.getString(R.string.settlement_day_quantity, "2")).assertIsDisplayed()
    text(R.string.settlement_day_total_cash).assertIsDisplayed()
  }

  @Test
  fun aSingleRoundHasNoDayTotals() {
    show(SettlementRound(round(17, "Kamion 1"), listOf(receipt(2, "Béta Bolt", 600.0)), isInProgress = true))

    composeTestRule
      .onNodeWithText(context.getString(R.string.settlement_day_total_receipts, 1))
      .assertDoesNotExist()
  }
}
