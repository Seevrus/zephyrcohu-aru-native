package com.zephyr.boreal.ui.components

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class BorealTopAppBarTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun backArrow_isShownAndCallsTheAction() {
    val onBack: () -> Unit = mock()
    composeTestRule.setContent {
      BorealTheme { BorealTopAppBar(title = "Cím", onNavigateBack = onBack) }
    }

    composeTestRule.onNodeWithContentDescription("Vissza").assertIsDisplayed().assertHasClickAction()
    composeTestRule.onNodeWithContentDescription("Vissza").performClick()

    verify(onBack).invoke()
  }

  @Test
  fun backArrow_isMissingWithoutAnAction() {
    composeTestRule.setContent {
      BorealTheme { BorealTopAppBar(title = "Cím") }
    }

    composeTestRule.onNodeWithContentDescription("Vissza").assertDoesNotExist()
  }
}
