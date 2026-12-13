package com.zephyr.boreal.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private var changes = 0

  private fun show(isInternetReachable: Boolean) {
    composeTestRule.setContent {
      BorealTheme {
        SettingsScreenContent(
          isInternetReachable = isInternetReachable,
          onNavigateToChangeSecret = { changes++ },
        )
      }
    }
  }

  @Test
  fun settingsScreen_offersTheSecretChangeAndThePrinter() {
    show(isInternetReachable = true)

    composeTestRule.onNodeWithText(context.getString(R.string.screen_settings_title)).assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.tile_print_settings)).assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.tile_change_secret)).performClick()
    assertEquals(1, changes)
  }

  @Test
  fun settingsScreen_doesNotOpenTheSecretChangeOffline() {
    show(isInternetReachable = false)

    composeTestRule.onNodeWithText(context.getString(R.string.tile_change_secret)).performClick()

    assertEquals(0, changes)
  }
}
