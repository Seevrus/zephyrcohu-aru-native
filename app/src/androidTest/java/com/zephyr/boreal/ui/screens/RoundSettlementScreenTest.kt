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
import org.junit.Rule
import org.junit.Test

class RoundSettlementScreenTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  private val loaded =
    SettlementUiState(
      isLoading = false,
      isPrintEnabled = true,
      textToPrint = "lista",
      suggestedFileName = "lista.txt",
      roundCount = 1,
      receiptCount = 4,
      isOnRound = true,
    )

  private var chosenScope: SettlementScope? = null

  private fun show(uiState: SettlementUiState) {
    composeTestRule.setContent {
      BorealTheme {
        RoundSettlementScreenContent(
          uiState = uiState,
          onScopeSelected = { chosenScope = it },
          printSection = { text, _ -> Text("print: $text") },
        )
      }
    }
  }

  private fun text(id: Int) = composeTestRule.onNodeWithText(context.getString(id))

  @Test
  fun offersTheRoundSoFarAndTheDaySoFar() {
    show(loaded)

    text(R.string.screen_round_settlement_title).assertIsDisplayed()
    text(R.string.settlement_scope_round_so_far).assertIsDisplayed()
    text(R.string.settlement_scope_day_so_far).assertIsDisplayed()
    composeTestRule.onNodeWithText("print: lista").assertIsDisplayed()
  }

  @Test
  fun afterTheRoundTheChoicesAreTheLastRoundAndTheWholeDay() {
    show(loaded.copy(isOnRound = false))

    text(R.string.settlement_scope_last_round).assertIsDisplayed()
    text(R.string.settlement_scope_whole_day).performClick()

    assertEquals(SettlementScope.DAY, chosenScope)
  }

  @Test
  fun choosingTheDayReportsTheChoice() {
    show(loaded)

    text(R.string.settlement_scope_day_so_far).performClick()

    assertEquals(SettlementScope.DAY, chosenScope)
  }

  @Test
  fun saysWhatTheListHolds() {
    show(loaded.copy(roundCount = 3, receiptCount = 9))

    composeTestRule.onNodeWithText(context.getString(R.string.settlement_summary, 3, 9)).assertIsDisplayed()
  }

  @Test
  fun warnsWhenEarlierRoundsAreNotAvailableOffline() {
    show(loaded.copy(scope = SettlementScope.DAY, isEarlierRoundsMissing = true))

    text(R.string.settlement_earlier_rounds_missing).assertIsDisplayed()
  }

  @Test
  fun offersNoPrintingWhenNoReceiptWasIssued() {
    show(loaded.copy(receiptCount = 0))

    text(R.string.settlement_nothing_to_print).assertIsDisplayed()
  }
}
