package com.zephyr.boreal.ui.screens

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.domain.model.RoundPartnerList
import com.zephyr.boreal.domain.model.RoundStore
import com.zephyr.boreal.domain.model.RoundUser
import com.zephyr.boreal.domain.model.Settlement
import com.zephyr.boreal.domain.model.SettlementRound
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PrintEndErrandScreenContentTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  private val loaded =
    SettlementUiState(
      isLoading = false,
      isPrintEnabled = true,
      textToPrint = "lista",
      roundCount = 1,
      receiptCount = 2,
    )

  private val round =
    Round(
      id = 17,
      user = RoundUser(id = 1, userName = "user1", name = "Kovács Béla"),
      store = RoundStore(id = 2, code = "K1", name = "Kamion 1"),
      partnerList = RoundPartnerList(id = 3, name = "Északi kör"),
      yearCode = 2026,
      roundStarted = "2026-12-10",
      roundFinished = null,
      lastSerialNumber = 50,
    )

  private var chosenScope: SettlementScope? = null
  private var returned = false

  private fun show(uiState: SettlementUiState) {
    composeTestRule.setContent {
      BorealTheme {
        PrintEndErrandScreenContent(
          uiState = uiState,
          onScopeSelected = { chosenScope = it },
          onPrintSuccess = {},
          onReturnClick = { returned = true },
          printSection = { text, _ -> Text("print: $text") },
        )
      }
    }
  }

  private fun text(id: Int) = composeTestRule.onNodeWithText(context.getString(id))

  @Test
  fun offersTheClosingRoundAndTheDayWithTheEarlierRounds() {
    show(loaded)

    text(R.string.print_end_errand_success_header).assertIsDisplayed()
    text(R.string.settlement_scope_close_round).assertIsDisplayed()
    text(R.string.settlement_scope_close_day).performClick()
    assertEquals(SettlementScope.DAY, chosenScope)
  }

  @Test
  fun printingIsOptionalSoTheReturnButtonLeavesAtOnce() {
    show(loaded)

    text(R.string.print_end_errand_printing_is_optional).assertIsDisplayed()
    text(R.string.print_end_errand_return_button).performClick()

    assertTrue(returned)
  }

  @Test
  fun aRoundWithoutReceiptsHasNothingToPrintButCanBeLeft() {
    show(loaded.copy(receiptCount = 0))

    text(R.string.settlement_nothing_to_print).assertIsDisplayed()
    text(R.string.print_end_errand_return_button).performClick()

    assertTrue(returned)
  }

  @Test
  fun showsTheListBeforeAnyPrinting() {
    show(
      loaded.copy(
        settlement =
          Settlement(
            "user1",
            "Kovács Béla",
            listOf(SettlementRound(round, emptyList(), isInProgress = true)),
          ),
      ),
    )

    composeTestRule
      .onNodeWithText(
        context.getString(R.string.settlement_round_heading, 17, "Kamion 1"),
      ).assertIsDisplayed()
  }
}
