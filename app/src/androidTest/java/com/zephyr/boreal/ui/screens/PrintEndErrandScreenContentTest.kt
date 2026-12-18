package com.zephyr.boreal.ui.screens

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.R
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
}
