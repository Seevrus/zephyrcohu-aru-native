package com.zephyr.boreal.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PinPadTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private var pin by mutableStateOf("")

  private fun show() {
    composeTestRule.setContent {
      BorealTheme {
        PinPad(
          pin = pin,
          onDigit = { pin = PinEntryLogic.append(pin, it) },
          onBackspace = { pin = PinEntryLogic.backspace(pin) },
        )
      }
    }
  }

  @Test
  fun theDigitsTypedAreTheDigitsReported() {
    show()

    "246810".forEach { composeTestRule.onNodeWithTag("pin_key_$it").performClick() }

    assertEquals("246810", pin)
  }

  @Test
  fun backspaceRemovesTheLastDigit() {
    show()
    "123".forEach { composeTestRule.onNodeWithTag("pin_key_$it").performClick() }

    composeTestRule.onNodeWithTag("pin_backspace").performClick()

    assertEquals("12", pin)
  }

  @Test
  fun theDigitsThemselvesAreNeverShownOnlyDots() {
    show()
    "1".forEach { composeTestRule.onNodeWithTag("pin_key_$it").performClick() }

    // The digit appears once, on its key, and nowhere in the entry.
    composeTestRule.onAllNodesWithText("1").assertCountEquals(1)
  }

  @Test
  fun aPinStopsAtTwelveDigits() {
    show()

    repeat(15) { composeTestRule.onNodeWithTag("pin_key_7").performClick() }

    assertEquals(12, pin.length)
  }
}
