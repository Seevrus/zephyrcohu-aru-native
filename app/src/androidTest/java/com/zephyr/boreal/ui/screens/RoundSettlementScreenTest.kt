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
