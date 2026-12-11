package com.zephyr.boreal.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.StorageListItem
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class SelectItemsFromStoreScreenTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private fun storageListItem(
    itemId: Int,
    expirationId: Int,
    name: String,
    quantityChange: Int? = null,
    expiresAt: String = "260101",
    own: Double? = 5.0,
    primary: Double? = 10.0,
  ): StorageListItem =
    StorageListItem(
      itemId = itemId,
      expirationId = expirationId,
      articleNumber = "ART$itemId",
      name = name,
      expiresAt = expiresAt,
      itemBarcode = "ITEMBC$itemId",
      expirationBarcode = "EXPBC$expirationId",
      unitName = "db",
      primaryStoreQuantity = primary,
      originalQuantity = own,
      quantityChange = quantityChange,
    )

  /** The screen with the view model's part played by local state: expansion and quantity changes. */
  private fun setStatefulContent(initial: List<StorageListItem>) {
    composeTestRule.setContent {
      BorealTheme {
        var items by remember { mutableStateOf(initial) }
        var expandedItemIds by remember { mutableStateOf(emptySet<Int>()) }
        SelectItemsFromStoreScreenContent(
          uiState =
            SelectItemsFromStoreUiState(items = items, isLoading = false, expandedItemIds = expandedItemIds),
          onSearchQueryChanged = {},
          onBarcodeIconClick = {},
          onToggleExpanded = { expandedItemIds = expandedItemIds + it },
          onQuantityChanged = { _, expirationId, change ->
            items = items.map { if (it.expirationId == expirationId) it.copy(quantityChange = change) else it }
          },
          onForward = {},
          onAbandonClick = {},
        )
      }
    }
  }

  @Test
  fun selectItemsFromStoreScreen_showsOneTilePerArticle() {
    setStatefulContent(listOf(storageListItem(1, 11, "Alpha"), storageListItem(1, 12, "Alpha")))

    composeTestRule.onNodeWithText("Alpha").assertIsDisplayed()
    composeTestRule.onNodeWithText("ART1").assertIsDisplayed()
    composeTestRule.onNodeWithText("10").assertIsDisplayed()
  }

  @Test
  fun selectItemsFromStoreScreen_expandedTileShowsEveryExpirationIncludingZeros() {
    setStatefulContent(
      listOf(
        storageListItem(1, 11, "Alpha"),
        storageListItem(1, 12, "Alpha", expiresAt = "260202", own = 0.0, primary = 0.0),
      ),
    )

    composeTestRule.onNodeWithText("Alpha").performClick()

    composeTestRule.onNodeWithText("260101").assertExists()
    composeTestRule.onNodeWithText("260202").assertExists()
  }

  @Test
  fun selectItemsFromStoreScreen_stepperStaysWithinTheLoadingRule() {
    setStatefulContent(listOf(storageListItem(1, 11, "Alpha", own = 7.0, primary = 2.0)))
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    composeTestRule.onNodeWithText("Alpha").performClick()
    // The search field comes first, the stepper's field second
    val field = composeTestRule.onAllNodes(hasSetTextAction())[1]

    val increase = composeTestRule.onNodeWithContentDescription(context.getString(R.string.select_items_increase))
    repeat(3) { increase.performScrollTo().performClick() }

    field.assertTextEquals("2")
    composeTestRule.onNodeWithText("+2").assertExists()

    field.performTextReplacement("-100")

    field.assertTextEquals("-7")
  }

  @Test
  fun selectItemsFromStoreScreen_articleWithoutStockStaysHidden() {
    setStatefulContent(
      listOf(storageListItem(1, 11, "Alpha"), storageListItem(2, 21, "Beta", own = 0.0, primary = null)),
    )

    composeTestRule.onNodeWithText("Alpha").assertIsDisplayed()
    composeTestRule.onNodeWithText("Beta").assertDoesNotExist()
  }

  @Test
  fun selectItemsFromStoreScreen_forwardIconAbsentUntilAnyItemChanged() {
    val items = listOf(storageListItem(1, 11, "Alpha"), storageListItem(2, 12, "Beta"))

    composeTestRule.setContent {
      BorealTheme {
        SelectItemsFromStoreScreenContent(
          uiState = SelectItemsFromStoreUiState(items = items, isLoading = false),
          onSearchQueryChanged = {},
          onBarcodeIconClick = {},
          onToggleExpanded = {},
          onQuantityChanged = { _, _, _ -> },
          onForward = {},
          onAbandonClick = {},
        )
      }
    }

    composeTestRule.onNodeWithContentDescription("Tovább").assertDoesNotExist()
  }

  @Test
  fun selectItemsFromStoreScreen_forwardIconShownWhenAnyItemChanged() {
    val onForward: () -> Unit = mock()
    val items = listOf(storageListItem(1, 11, "Alpha", quantityChange = 3))

    composeTestRule.setContent {
      BorealTheme {
        SelectItemsFromStoreScreenContent(
          uiState = SelectItemsFromStoreUiState(items = items, isLoading = false),
          onSearchQueryChanged = {},
          onBarcodeIconClick = {},
          onToggleExpanded = {},
          onQuantityChanged = { _, _, _ -> },
          onForward = onForward,
          onAbandonClick = {},
        )
      }
    }

    composeTestRule.onNodeWithContentDescription("Tovább").performClick()
    verify(onForward).invoke()
  }

  @Test
  fun selectItemsFromStoreScreen_searchNarrowsVisibleRows() {
    val items = listOf(storageListItem(1, 11, "Alpha"), storageListItem(2, 12, "Beta"))

    composeTestRule.setContent {
      BorealTheme {
        var searchQuery by remember { mutableStateOf("") }
        SelectItemsFromStoreScreenContent(
          uiState = SelectItemsFromStoreUiState(items = items, isLoading = false, searchQuery = searchQuery),
          onSearchQueryChanged = { searchQuery = it },
          onBarcodeIconClick = {},
          onToggleExpanded = {},
          onQuantityChanged = { _, _, _ -> },
          onForward = {},
          onAbandonClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Alpha").assertIsDisplayed()
    composeTestRule.onNodeWithText("Beta").assertIsDisplayed()

    composeTestRule.onNodeWithText("Keresés…").performTextInput("Alpha")

    composeTestRule.onNodeWithText("Beta").assertDoesNotExist()
  }

  @Test
  fun selectItemsFromStoreScreen_collapsedTileHidesStepperAndClickTogglesExpansion() {
    val onToggleExpanded: (Int) -> Unit = mock()
    val items = listOf(storageListItem(1, 11, "Alpha"))

    composeTestRule.setContent {
      BorealTheme {
        SelectItemsFromStoreScreenContent(
          uiState = SelectItemsFromStoreUiState(items = items, isLoading = false),
          onSearchQueryChanged = {},
          onBarcodeIconClick = {},
          onToggleExpanded = onToggleExpanded,
          onQuantityChanged = { _, _, _ -> },
          onForward = {},
          onAbandonClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Rakodás:").assertDoesNotExist()

    composeTestRule.onNodeWithText("Alpha").performClick()
    verify(onToggleExpanded).invoke(1)
  }

  @Test
  fun selectItemsFromStoreScreen_abandonWithoutChangesNavigatesWithoutDialog() {
    val onAbandonClick: () -> Unit = mock()

    composeTestRule.setContent {
      BorealTheme {
        SelectItemsFromStoreScreenContent(
          uiState = SelectItemsFromStoreUiState(items = emptyList(), isLoading = false),
          onSearchQueryChanged = {},
          onBarcodeIconClick = {},
          onToggleExpanded = {},
          onQuantityChanged = { _, _, _ -> },
          onForward = {},
          onAbandonClick = onAbandonClick,
        )
      }
    }

    composeTestRule.onNodeWithText("Rakodás elvetése").performClick()
    verify(onAbandonClick).invoke()
  }
}
