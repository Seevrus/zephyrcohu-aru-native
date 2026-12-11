package com.zephyr.boreal.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Rule
import org.junit.Test

class SelectItemsScreenContentTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private val item =
    SellItem(
      id = 1,
      name = "Alpha",
      articleNumber = "ART1",
      unitName = "db",
      barcodes = emptyList(),
      netPrice = 100.0,
      vatRate = "27%",
      cnCode = "",
      expirations = listOf(SellExpiration(itemId = 1, expirationId = 11, expiresAt = "202701", quantity = 4.0)),
    )

  @Test
  fun selectItemsScreen_tappingATileShowsItsExpirations() {
    composeTestRule.setContent {
      BorealTheme {
        var expandedItemIds by remember { mutableStateOf(emptySet<Int>()) }
        SelectItemsScreenContent(
          uiState = SelectItemsUiState(isLoading = false, items = listOf(item), expandedItemIds = expandedItemIds),
          onSearchQueryChanged = {},
          onBarcodeIconClick = {},
          onClearBarcodeClick = {},
          onToggleItemExpanded = { expandedItemIds = expandedItemIds + it },
          onUpsertSelectedItem = { _, _, _ -> },
          onUpsertOrderItem = { _, _ -> },
          onConfirmItems = {},
        )
      }
    }

    composeTestRule.onNodeWithText("202701 (4)").assertDoesNotExist()

    composeTestRule.onNodeWithText("Alpha").performClick()

    composeTestRule.onNodeWithText("202701 (4)").assertIsDisplayed()
  }
}
